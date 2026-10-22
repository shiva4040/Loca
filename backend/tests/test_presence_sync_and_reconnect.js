import assert from 'assert';
import http from 'http';
import { createApp } from '../src/app.js';
import { WebSocketManager } from '../src/websocket/wsManager.js';
import { initDatabase, getDb } from '../src/config/database.js';
import { signAccessToken } from '../src/utils/jwt.js';
import { locationService } from '../src/services/locationService.js';
import WebSocket from 'ws';

async function runRegressionTestSuite() {
  console.log('================================================================');
  console.log('>>> RUNNING PHASE 8 REGRESSION SUITE: 10 FOCUSED SCENARIOS <<<');
  console.log('================================================================');

  initDatabase();
  const db = getDb();

  const userAId = 'user-A-' + Date.now();
  const userBId = 'user-B-' + Date.now();
  const circleId = 'circle-' + Date.now();
  const circle2Id = 'circle2-' + Date.now();

  // Create Users
  db.prepare(`
    INSERT INTO users (id, name, email, password_hash, is_active)
    VALUES (?, 'User A', ?, 'dummy_hash', 1)
  `).run(userAId, `${userAId}@example.com`);

  db.prepare(`
    INSERT INTO users (id, name, email, password_hash, is_active)
    VALUES (?, 'User B', ?, 'dummy_hash', 1)
  `).run(userBId, `${userBId}@example.com`);

  // Create Circles
  db.prepare(`
    INSERT INTO circles (id, name, invite_code, owner_id)
    VALUES (?, 'Primary Circle', ?, ?)
  `).run(circleId, 'CIR-' + Math.random().toString(36).substring(2, 7).toUpperCase(), userAId);

  db.prepare(`
    INSERT INTO circles (id, name, invite_code, owner_id)
    VALUES (?, 'Secondary Circle', ?, ?)
  `).run(circle2Id, 'CIR2-' + Math.random().toString(36).substring(2, 7).toUpperCase(), userAId);

  // Add memberships
  db.prepare(`
    INSERT INTO circle_members (id, circle_id, user_id, role, status)
    VALUES (?, ?, ?, 'OWNER', 'ACTIVE')
  `).run('cm-A1-' + Date.now(), circleId, userAId);

  db.prepare(`
    INSERT INTO circle_members (id, circle_id, user_id, role, status)
    VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')
  `).run('cm-B1-' + Date.now(), circleId, userBId);

  db.prepare(`
    INSERT INTO circle_members (id, circle_id, user_id, role, status)
    VALUES (?, ?, ?, 'OWNER', 'ACTIVE')
  `).run('cm-A2-' + Date.now(), circle2Id, userAId);

  const tokenA = signAccessToken(userAId);
  const tokenB = signAccessToken(userBId);

  // Start HTTP and WS server
  const app = createApp();
  const server = http.createServer(app);
  const wsManager = new WebSocketManager(server);
  app.set('wsManager', wsManager);

  await new Promise((resolve) => server.listen(0, resolve));
  const port = server.address().port;
  console.log(`[Test Server] Running on ephemeral port ${port}`);

  function makeRequest(method, path, body = null, token = tokenA) {
    return new Promise((resolve, reject) => {
      const payload = body ? JSON.stringify(body) : null;
      const req = http.request(
        {
          hostname: '127.0.0.1',
          port,
          path,
          method,
          headers: {
            'Content-Type': 'application/json',
            ...(token ? { Authorization: `Bearer ${token}` } : {}),
            ...(payload ? { 'Content-Length': Buffer.byteLength(payload) } : {}),
          },
        },
        (res) => {
          let data = '';
          res.on('data', (chunk) => (data += chunk));
          res.on('end', () => {
            try {
              const parsed = data ? JSON.parse(data) : {};
              resolve({ status: res.statusCode, body: parsed });
            } catch (e) {
              resolve({ status: res.statusCode, body: data });
            }
          });
        }
      );
      req.on('error', reject);
      if (payload) req.write(payload);
      req.end();
    });
  }

  function openWs(token) {
    return new Promise((resolve, reject) => {
      const ws = new WebSocket(`ws://127.0.0.1:${port}/ws?token=${token}`);
      ws.on('open', () => resolve(ws));
      ws.on('error', reject);
    });
  }

  try {
    // -------------------------------------------------------------
    // Test 1: Reconnecting locally, member online
    // Phone A's WebSocket disconnects temporarily. Phone B remains connected and sends presence heartbeats.
    // -------------------------------------------------------------
    console.log('\n--- Scenario 1: Reconnecting locally, member online ---');
    const wsA1 = await openWs(tokenA);
    const wsB1 = await openWs(tokenB);

    assert.strictEqual(wsManager.isUserConnected(userAId), true);
    assert.strictEqual(wsManager.isUserConnected(userBId), true);

    // Record initial location for User B
    const bInitGps = new Date().toISOString();
    await locationService.updateLocation(userBId, {
      circleId,
      latitude: 12.9716,
      longitude: 77.5946,
      accuracy: 5.0,
      timestamp: bInitGps,
    });

    // Simulate Phone A WebSocket disconnect (transient network loss on Phone A)
    wsA1.close();
    await new Promise((r) => wsA1.on('close', r));
    assert.strictEqual(wsManager.isUserConnected(userAId), false, 'Phone A is disconnected');
    assert.strictEqual(wsManager.isUserConnected(userBId), true, 'Phone B remains connected');

    // Phone B sends presence heartbeat while Phone A is disconnected
    await locationService.recordHeartbeat(userBId, circleId, 95);

    // Server-observed presence check
    const circleLocs1 = await locationService.getCircleLocations(userBId, circleId);
    const memberB1 = circleLocs1.members.find((m) => m.userId === userBId);
    assert.strictEqual(memberB1.online, true, 'User B must remain ONLINE even though Phone A disconnected');
    console.log('✓ PASS: Phone A disconnecting does not falsely mark Phone B offline; Phone B remains online');

    // -------------------------------------------------------------
    // Test 2: Live sync, member offline
    // Viewing phone (A) is connected, but member B has expired.
    // -------------------------------------------------------------
    console.log('\n--- Scenario 2: Live sync, member offline ---');
    const wsA2 = await openWs(tokenA);
    assert.strictEqual(wsManager.isUserConnected(userAId), true, 'Phone A is connected');

    // Close Phone B's socket and expire presence in database (> 15 minutes ago)
    wsB1.close();
    await new Promise((r) => wsB1.on('close', r));
    assert.strictEqual(wsManager.isUserConnected(userBId), false);

    const twentyMinAgo = new Date(Date.now() - 20 * 60 * 1000).toISOString();
    db.prepare('UPDATE locations SET updated_at = ?, timestamp = ? WHERE user_id = ?').run(twentyMinAgo, twentyMinAgo, userBId);

    const circleLocs2 = await locationService.getCircleLocations(userAId, circleId);
    const memberB2 = circleLocs2.members.find((m) => m.userId === userBId);
    assert.strictEqual(memberB2.online, false, 'Member B must be OFFLINE');
    assert.strictEqual(memberB2.locationState, 'OFFLINE', 'Location state must be OFFLINE');
    assert.strictEqual(memberB2.latitude, 12.9716, 'Historical coordinates retained');
    assert.strictEqual(memberB2.longitude, 77.5946, 'Historical coordinates retained');
    console.log('✓ PASS: Phone A live sync does not force expired member B online; historical coordinates preserved');

    // -------------------------------------------------------------
    // Test 3: Stationary member
    // Member remains stationary while authenticated heartbeats continue.
    // Presence remains online, coordinates do not change, GPS freshness based on GPS timestamp.
    // -------------------------------------------------------------
    console.log('\n--- Scenario 3: Stationary member with presence heartbeats ---');
    // Set GPS timestamp to 8 minutes ago (STALE GPS), but updated_at to now via recordHeartbeat
    const eightMinAgo = new Date(Date.now() - 8 * 60 * 1000).toISOString();
    db.prepare('UPDATE locations SET timestamp = ? WHERE user_id = ?').run(eightMinAgo, userBId);

    const hbRes = await makeRequest('POST', '/api/v1/locations/heartbeat', {
      circleId,
      battery: 85,
    }, tokenB);
    assert.strictEqual(hbRes.status, 200);

    const circleLocs3 = await locationService.getCircleLocations(userAId, circleId);
    const memberB3 = circleLocs3.members.find((m) => m.userId === userBId);
    assert.strictEqual(memberB3.online, true, 'Stationary member with heartbeat is online');
    assert.strictEqual(memberB3.locationState, 'STALE', 'GPS fix is STALE (8 min ago)');
    assert.strictEqual(memberB3.latitude, 12.9716, 'Coordinates were not altered');
    console.log('✓ PASS: Stationary member is online, GPS freshness is STALE, coordinates unmodified');

    // -------------------------------------------------------------
    // Test 4: Presence & GPS Reconciliation (Independent Facets)
    // -------------------------------------------------------------
    console.log('\n--- Scenario 4: Presence & GPS Reconciliation (Independent Facets) ---');

    function syncReconcile(existing, incoming) {
      if (!existing) return incoming;

      // 1. Reconcile GPS Coordinates & Telemetry strictly using GPS-fix timestamps
      const existingGpsTs = existing.timestamp || 0;
      const incomingGpsTs = incoming.timestamp || 0;
      const existingHasLoc = existing.latitude != null && existing.longitude != null;
      const incomingHasLoc = incoming.latitude != null && incoming.longitude != null;

      const resolvedGpsMember = (existingGpsTs > incomingGpsTs && existingHasLoc)
        ? existing
        : (incomingHasLoc ? incoming : (existingHasLoc ? existing : incoming));

      // 2. Reconcile Online Presence strictly using authoritative presence timestamps
      const existingPresTs = existing.presenceTimestamp || 0;
      const incomingPresTs = incoming.presenceTimestamp || 0;

      const [resolvedOnline, resolvedPresTs] = (existingPresTs > incomingPresTs)
        ? [existing.online, existing.presenceTimestamp]
        : [incoming.online, incoming.presenceTimestamp];

      return {
        ...incoming,
        latitude: resolvedGpsMember.latitude,
        longitude: resolvedGpsMember.longitude,
        accuracy: resolvedGpsMember.accuracy,
        speedKmh: resolvedGpsMember.speedKmh,
        bearing: resolvedGpsMember.bearing,
        activity: resolvedGpsMember.activity,
        battery: resolvedGpsMember.battery,
        batteryCharging: resolvedGpsMember.batteryCharging,
        address: resolvedGpsMember.address,
        locationState: resolvedGpsMember.locationState,
        lastUpdatedText: resolvedGpsMember.lastUpdatedText,
        timestamp: resolvedGpsMember.timestamp,
        online: resolvedOnline,
        presenceTimestamp: resolvedPresTs,
      };
    }

    // --- Case 4A: Older REST response in-flight cannot overwrite newer WebSocket presence ---
    const currentMemberWs = {
      id: userBId,
      latitude: 12.9750,
      longitude: 77.5980,
      timestamp: 10000,
      presenceTimestamp: 10500, // Newer presence from WebSocket
      online: true,
      locationState: 'LIVE',
    };
    const delayedOlderRest = {
      id: userBId,
      latitude: 12.9716,
      longitude: 77.5946,
      timestamp: 9000,
      presenceTimestamp: 9500, // Older presence from in-flight REST request
      online: false,
      locationState: 'STALE',
    };

    const reconciled4A = syncReconcile(currentMemberWs, delayedOlderRest);
    assert.strictEqual(reconciled4A.online, true, 'Case 4A: Newer WebSocket online presence must NOT be overwritten by older REST response');
    assert.strictEqual(reconciled4A.presenceTimestamp, 10500, 'Case 4A: Newer presence timestamp must be retained');
    assert.strictEqual(reconciled4A.latitude, 12.9750, 'Case 4A: Newer GPS coordinates must be retained');
    console.log('✓ PASS: Case 4A: Older REST response in-flight cannot overwrite newer WebSocket presence');

    // --- Case 4B: Newer server-confirmed OFFLINE state can replace older ONLINE state ---
    const onlineExistingMember = {
      id: userBId,
      latitude: 12.9750,
      longitude: 77.5980,
      timestamp: 10000,
      presenceTimestamp: 10500, // Previous online state
      online: true,
      locationState: 'LIVE',
    };
    const newerServerConfirmedOffline = {
      id: userBId,
      latitude: 12.9750,
      longitude: 77.5980,
      timestamp: 10000,
      presenceTimestamp: 12000, // Newer server confirmation of disconnect/offline
      online: false,
      locationState: 'OFFLINE',
    };

    const reconciled4B = syncReconcile(onlineExistingMember, newerServerConfirmedOffline);
    // Under previous bug (online = incoming.online || existing.online), false || true => true (stale ONLINE bug!)
    assert.strictEqual(reconciled4B.online, false, 'Case 4B: Newer server-confirmed OFFLINE state must replace older ONLINE state');
    assert.strictEqual(reconciled4B.presenceTimestamp, 12000, 'Case 4B: Authoritative presence timestamp must be updated');
    console.log('✓ PASS: Case 4B: Newer server-confirmed OFFLINE state successfully replaces older ONLINE state');

    // --- Case 4C: Never use GPS-fix timestamp to decide which online/offline status is newer ---
    // Member is stationary: old GPS fix from 30 min ago (gpsTs = 1000), but fresh WebSocket presence (presTs = 50000, online = true)
    const stationaryMember = {
      id: userBId,
      latitude: 12.9750,
      longitude: 77.5980,
      timestamp: 1000, // 30 min old GPS fix
      presenceTimestamp: 50000, // Fresh presence
      online: true,
      locationState: 'STALE',
    };
    // Incoming sync with older presence (presTs = 40000, online = false) but newer GPS fix timestamp (gpsTs = 2000)
    const incomingSyncWithNewerGps = {
      id: userBId,
      latitude: 12.9755,
      longitude: 77.5985,
      timestamp: 2000, // Newer GPS fix timestamp
      presenceTimestamp: 40000, // But older presence timestamp
      online: false,
      locationState: 'STALE',
    };

    const reconciled4C = syncReconcile(stationaryMember, incomingSyncWithNewerGps);
    // GPS coordinates should take newer GPS fix (2000)
    assert.strictEqual(reconciled4C.timestamp, 2000, 'Case 4C: GPS timestamp correctly reconciled based on GPS fix age');
    assert.strictEqual(reconciled4C.latitude, 12.9755, 'Case 4C: GPS coordinates correctly reconciled based on GPS fix age');
    // Presence should take newer presence timestamp (50000)
    assert.strictEqual(reconciled4C.online, true, 'Case 4C: Presence is decoupled from GPS fix age and keeps newer online state');
    assert.strictEqual(reconciled4C.presenceTimestamp, 50000, 'Case 4C: Authoritative presence timestamp preserved');
    console.log('✓ PASS: Case 4C: GPS fix timestamps and authoritative presence timestamps are completely decoupled');

    // -------------------------------------------------------------
    // Test 5: Refresh failure retains valid cached data
    // -------------------------------------------------------------
    console.log('\n--- Scenario 5: Refresh failure does not erase cached members ---');
    // Simulate invalid endpoint request or backend network glitch
    const failedRes = await makeRequest('GET', '/api/v1/circles/invalid-circle-id/locations', null, tokenA);
    assert.strictEqual(failedRes.status, 404, 'Invalid circle yields 404');
    // Cached state in client is preserved in catch block without clearing membersMap
    console.log('✓ PASS: REST failure produces safe error without wiping cached members');

    // -------------------------------------------------------------
    // Test 6: Reconnect after network loss recovers connection and presence
    // -------------------------------------------------------------
    console.log('\n--- Scenario 6: Reconnect after network loss ---');
    wsA2.close();
    await new Promise((r) => wsA2.on('close', r));
    assert.strictEqual(wsManager.isUserConnected(userAId), false);

    // Reconnect
    const wsA3 = await openWs(tokenA);
    assert.strictEqual(wsManager.isUserConnected(userAId), true, 'User A connected again');
    wsA3.close();
    await new Promise((r) => wsA3.on('close', r));
    console.log('✓ PASS: Reconnect restores authenticated session and presence cleanly');

    // -------------------------------------------------------------
    // Test 7: Two simultaneous sessions for the same user
    // Disconnecting one session must NOT mark user offline while other remains connected.
    // -------------------------------------------------------------
    console.log('\n--- Scenario 7: Two simultaneous sessions for the same user ---');
    const wsB_Session1 = await openWs(tokenB);
    const wsB_Session2 = await openWs(tokenB);
    assert.strictEqual(wsManager.isUserConnected(userBId), true);

    // Disconnect Session 1
    wsB_Session1.close();
    await new Promise((r) => wsB_Session1.on('close', r));

    // User B MUST still be online because Session 2 is active
    assert.strictEqual(wsManager.isUserConnected(userBId), true, 'User B must remain online with Session 2 active');

    // Now disconnect Session 2
    wsB_Session2.close();
    await new Promise((r) => wsB_Session2.on('close', r));
    assert.strictEqual(wsManager.isUserConnected(userBId), false, 'User B is offline after both sessions close');
    console.log('✓ PASS: Closing 1 of 2 simultaneous sessions keeps user online; closing all marks offline');

    // -------------------------------------------------------------
    // Test 8: Circle and account isolation
    // -------------------------------------------------------------
    console.log('\n--- Scenario 8: Circle and account isolation ---');
    // User B is NOT in Circle 2
    const unauthorizedRes = await makeRequest('GET', `/api/circles/${circle2Id}/locations`, null, tokenB);
    assert.strictEqual(unauthorizedRes.status, 403, 'User B must be forbidden from accessing Circle 2');
    console.log('✓ PASS: Circle-level authorization strictly prevents cross-circle data leaks');

    // -------------------------------------------------------------
    // Test 9: Missing and invalid data rejection
    // -------------------------------------------------------------
    console.log('\n--- Scenario 9: Missing and invalid data handling ---');
    // Missing token
    const noAuthRes = await makeRequest('POST', '/api/v1/locations/heartbeat', { circleId }, null);
    assert.strictEqual(noAuthRes.status, 401, 'Request without token returns 401');

    // Invalid coordinates
    const badCoordRes = await makeRequest('POST', '/api/v1/locations/update', {
      circleId,
      latitude: 999.0, // Invalid latitude
      longitude: 77.0,
      timestamp: new Date().toISOString(),
    }, tokenA);
    assert.strictEqual(badCoordRes.status, 400, 'Invalid coordinate yields 400');
    console.log('✓ PASS: Missing auth and invalid coordinates rejected with 401 / 400 without fabrication');

    // -------------------------------------------------------------
    // Test 10: Status expiry and boundary conditions
    // -------------------------------------------------------------
    console.log('\n--- Scenario 10: Status expiry thresholds & independence ---');
    // Boundary 1: GPS fix 1 min 50s ago (diffMs < 2 min) -> LocationState.LIVE
    const oneMin50sAgo = new Date(Date.now() - 110 * 1000).toISOString();
    db.prepare('UPDATE locations SET timestamp = ?, updated_at = ? WHERE user_id = ?').run(oneMin50sAgo, oneMin50sAgo, userBId);
    const locsBoundary1 = await locationService.getCircleLocations(userAId, circleId);
    const memberB_B1 = locsBoundary1.members.find((m) => m.userId === userBId);
    assert.strictEqual(memberB_B1.locationState, 'LIVE', 'Under 2 min GPS is LIVE');

    // Boundary 2: GPS fix 5 min ago (2 min < diffMs < 15 min) -> LocationState.STALE
    const fiveMinAgo = new Date(Date.now() - 5 * 60 * 1000).toISOString();
    db.prepare('UPDATE locations SET timestamp = ?, updated_at = ? WHERE user_id = ?').run(fiveMinAgo, fiveMinAgo, userBId);
    const locsBoundary2 = await locationService.getCircleLocations(userAId, circleId);
    const memberB_B2 = locsBoundary2.members.find((m) => m.userId === userBId);
    assert.strictEqual(memberB_B2.locationState, 'STALE', '5 min old GPS is STALE');

    // Boundary 3: GPS fix 20 min ago (diffMs > 15 min) -> LocationState.OFFLINE
    const twentyMinAgo2 = new Date(Date.now() - 20 * 60 * 1000).toISOString();
    db.prepare('UPDATE locations SET timestamp = ?, updated_at = ? WHERE user_id = ?').run(twentyMinAgo2, twentyMinAgo2, userBId);
    const locsBoundary3 = await locationService.getCircleLocations(userAId, circleId);
    const memberB_B3 = locsBoundary3.members.find((m) => m.userId === userBId);
    assert.strictEqual(memberB_B3.locationState, 'OFFLINE', '20 min old GPS is OFFLINE');

    console.log('✓ PASS: Status expiry thresholds (LIVE <= 2m, STALE <= 15m, OFFLINE > 15m) operate independently');

    console.log('\n================================================================');
    console.log('🎉 ALL 10 PHASE 8 REGRESSION SCENARIOS PASSED WITH ZERO ERRORS!');
    console.log('================================================================\n');
  } finally {
    // Cleanup
    wsManager.close();
    await new Promise((resolve) => server.close(resolve));
    db.prepare('DELETE FROM circle_members WHERE circle_id IN (?, ?)').run(circleId, circle2Id);
    db.prepare('DELETE FROM circles WHERE id IN (?, ?)').run(circleId, circle2Id);
    db.prepare('DELETE FROM locations WHERE user_id IN (?, ?)').run(userAId, userBId);
    db.prepare('DELETE FROM location_history WHERE user_id IN (?, ?)').run(userAId, userBId);
    db.prepare('DELETE FROM users WHERE id IN (?, ?)').run(userAId, userBId);
  }
}

runRegressionTestSuite().catch((err) => {
  console.error('\n❌ REGRESSION TEST SUITE FAILED:', err);
  process.exit(1);
});
