import assert from 'assert';
import http from 'http';
import { createApp } from '../src/app.js';
import { WebSocketManager } from '../src/websocket/wsManager.js';
import { initDatabase, getDb } from '../src/config/database.js';
import { signAccessToken } from '../src/utils/jwt.js';
import { locationService } from '../src/services/locationService.js';
import WebSocket from 'ws';

async function runFocusedVerification() {
  console.log('>>> STARTING FOCUSED VERIFICATION SUITE: LOCATION DEDUP & PRESENCE <<<');

  initDatabase();
  const db = getDb();

  // Create isolated test user & circle
  const testUserId = 'test-user-' + Date.now();
  const testCircleId = 'test-circle-' + Date.now();

  db.prepare(`
    INSERT INTO users (id, name, email, password_hash, is_active)
    VALUES (?, 'Test User', ?, 'dummy_hash', 1)
  `).run(testUserId, `${testUserId}@example.com`);

  db.prepare(`
    INSERT INTO circles (id, name, invite_code, owner_id)
    VALUES (?, 'Test Circle', ?, ?)
  `).run(testCircleId, 'LOC-' + Math.random().toString(36).substring(2, 7).toUpperCase(), testUserId);

  db.prepare(`
    INSERT INTO circle_members (id, circle_id, user_id, role, status)
    VALUES (?, ?, ?, 'OWNER', 'ACTIVE')
  `).run('cm-' + Date.now(), testCircleId, testUserId);

  const token = signAccessToken(testUserId);

  // Start temporary server
  const app = createApp();
  const server = http.createServer(app);
  const wsManager = new WebSocketManager(server);
  app.set('wsManager', wsManager);

  await new Promise((resolve) => server.listen(0, resolve));
  const port = server.address().port;
  console.log(`[Test Server] Running on port ${port}`);

  function makeRequest(method, path, body = null) {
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
            Authorization: `Bearer ${token}`,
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

  try {
    // TEST 1: Initial Location Update
    console.log('\n--- TEST 1: Initial Real Location Update ---');
    const nowTime = new Date().toISOString();
    const updatePayload1 = {
      circleId: testCircleId,
      latitude: 12.9716,
      longitude: 77.5946,
      accuracy: 5.0,
      speed: 0,
      timestamp: nowTime,
    };
    const res1 = await makeRequest('POST', '/api/v1/locations/update', updatePayload1);
    assert.strictEqual(res1.status, 200, 'Initial location update should succeed with 200');
    assert.strictEqual(res1.body.success, true);
    console.log('✓ Initial update returned 200 OK');

    // TEST 2: Duplicate update within 100ms (Safe Deduplication, No HTTP 429)
    console.log('\n--- TEST 2: Duplicate Location Update within 100ms (Safe Deduplication) ---');
    const res2 = await makeRequest('POST', '/api/v1/locations/update', updatePayload1);
    assert.strictEqual(res2.status, 200, 'Duplicate update must NOT return 429; should return 200 via safe deduplication');
    assert.strictEqual(res2.body.success, true);
    assert.strictEqual(res2.body.data.location.latitude, 12.9716);
    console.log('✓ Duplicate update safely returned 200 OK without triggering 429');

    // TEST 3: Distinct rapid updates within 100ms (Security check: 429 rate limit preserved for flood)
    console.log('\n--- TEST 3: Distinct Rapid Updates within 100ms (Rate Limit Preserved) ---');
    const floodPayload = {
      circleId: testCircleId,
      latitude: 13.0000, // Different coordinates
      longitude: 77.6000,
      accuracy: 5.0,
      timestamp: new Date().toISOString(),
    };
    const res3 = await makeRequest('POST', '/api/v1/locations/update', floodPayload);
    assert.strictEqual(res3.status, 429, 'Flooding distinct coordinates faster than 100ms must be rejected with 429');
    console.log('✓ Rapid non-duplicate burst correctly triggered HTTP 429 RATE_LIMITED');

    // TEST 4: Stationary Presence Heartbeat (REST)
    console.log('\n--- TEST 4: Stationary Presence Refresh via REST (/api/v1/locations/heartbeat) ---');
    const heartbeatRes = await makeRequest('POST', '/api/v1/locations/heartbeat', {
      circleId: testCircleId,
      battery: 88,
    });
    assert.strictEqual(heartbeatRes.status, 200);
    assert.strictEqual(heartbeatRes.body.success, true);

    // Verify in DB that coordinates were NOT changed or faked, but updated_at was refreshed
    const locRow = db.prepare('SELECT latitude, longitude, battery, updated_at FROM locations WHERE user_id = ?').get(testUserId);
    assert.strictEqual(locRow.latitude, 12.9716, 'Coordinates must remain untouched');
    assert.strictEqual(locRow.longitude, 77.5946, 'Coordinates must remain untouched');
    assert.strictEqual(locRow.battery, 88, 'Battery was updated');
    console.log('✓ REST Heartbeat refreshed presence without altering coordinates');

    // TEST 5: Separate Connection from Location Freshness
    console.log('\n--- TEST 5: Separation of Connection & Location Freshness ---');
    // Set GPS timestamp to 10 minutes ago (stale GPS fix)
    const tenMinAgo = new Date(Date.now() - 10 * 60 * 1000).toISOString();
    db.prepare('UPDATE locations SET timestamp = ? WHERE user_id = ?').run(tenMinAgo, testUserId);

    // Get circle locations: device has stale GPS, but recent heartbeat updated_at
    const circleLocations = await locationService.getCircleLocations(testUserId, testCircleId);
    const member = circleLocations.members.find((m) => m.userId === testUserId);
    assert(member, 'Member should be found');
    assert.strictEqual(member.locationState, 'STALE', 'Location state must be STALE due to 10-minute old GPS');
    assert.strictEqual(member.online, true, 'Member online status must be true due to recent contact/heartbeat');
    assert.strictEqual(member.onlineState, 'LIVE', 'Member onlineState must be LIVE despite stale GPS fix');
    console.log('✓ Member correctly has locationState=STALE and online=true (Connection separated from GPS age)');

    // TEST 6: WebSocket Connection, PING/HEARTBEAT and Reconnect Presence
    console.log('\n--- TEST 6: WebSocket Connection & Heartbeat ---');
    const wsUrl = `ws://127.0.0.1:${port}/ws?token=${token}`;
    const ws = new WebSocket(wsUrl);

    let authResolve;
    let pongResolve;
    const authPromise = new Promise((res) => (authResolve = res));
    const pongPromise = new Promise((res) => (pongResolve = res));

    ws.on('message', (msg) => {
      try {
        const parsed = JSON.parse(msg.toString());
        if (parsed.type === 'AUTH_SUCCESS') {
          authResolve();
        } else if (parsed.type === 'PONG') {
          pongResolve(parsed);
        }
      } catch (_) {}
    });

    await new Promise((resolve, reject) => {
      ws.on('open', resolve);
      ws.on('error', reject);
    });

    await authPromise;

    // Verify WebSocket is recognized as connected in wsManager
    assert.strictEqual(wsManager.isUserConnected(testUserId), true, 'User should be connected in wsManager');

    // Send WebSocket PING with circleId
    ws.send(JSON.stringify({ type: 'PING', circleId: testCircleId }));
    const pong = await pongPromise;
    assert.strictEqual(pong.type, 'PONG');
    console.log('✓ WebSocket connected, user tracked as online, PING returned PONG');

    // Test WebSocket Disconnect / Reconnect cleanup
    ws.close();
    await new Promise((resolve) => ws.on('close', resolve));
    assert.strictEqual(wsManager.isUserConnected(testUserId), false, 'User must not be connected after socket close');
    console.log('✓ WebSocket disconnect correctly cleaned up user connection state');

    console.log('\n======================================================');
    console.log('✅ ALL FOCUSED VERIFICATION TESTS PASSED SUCCESSFULLY!');
    console.log('======================================================');
  } finally {
    // Cleanup server & DB
    wsManager.close();
    await new Promise((resolve) => server.close(resolve));
    db.prepare('DELETE FROM circle_members WHERE user_id = ?').run(testUserId);
    db.prepare('DELETE FROM circles WHERE id = ?').run(testCircleId);
    db.prepare('DELETE FROM locations WHERE user_id = ?').run(testUserId);
    db.prepare('DELETE FROM location_history WHERE user_id = ?').run(testUserId);
    db.prepare('DELETE FROM users WHERE id = ?').run(testUserId);
  }
}

runFocusedVerification().catch((err) => {
  console.error('\n❌ VERIFICATION TEST FAILED:', err);
  process.exit(1);
});
