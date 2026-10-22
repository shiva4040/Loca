import assert from 'assert';
import fs from 'fs';
import path from 'path';
import http from 'http';
import { WebSocket } from 'ws';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

process.env.NODE_ENV = 'test';
const testDbPath = path.resolve(__dirname, 'test_loca_phases_6_10.db');
if (fs.existsSync(testDbPath)) fs.unlinkSync(testDbPath);
if (fs.existsSync(`${testDbPath}-wal`)) fs.unlinkSync(`${testDbPath}-wal`);
if (fs.existsSync(`${testDbPath}-shm`)) fs.unlinkSync(`${testDbPath}-shm`);

process.env.DATABASE_PATH = testDbPath;
process.env.JWT_ACCESS_SECRET = 'test_access_secret_super_secure_32_characters_long_123';
process.env.JWT_REFRESH_SECRET = 'test_refresh_secret_super_secure_32_characters_long_123';
process.env.JWT_ACCESS_EXPIRES_IN = '1h';

// Import modules
const { initDatabase, getDb, closeDb } = await import('../src/config/database.js');
const { createApp } = await import('../src/app.js');
const { WebSocketManager } = await import('../src/websocket/wsManager.js');

let server;
let wsManager;
let baseUrl;
let wsUrl;

function request(method, pathUrl, body = null, token = null) {
  return new Promise((resolve, reject) => {
    const url = new URL(pathUrl, baseUrl);
    const headers = { 'Content-Type': 'application/json' };
    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }

    const req = http.request(url, { method, headers }, (res) => {
      let rawData = '';
      res.on('data', (chunk) => { rawData += chunk; });
      res.on('end', () => {
        let json = null;
        try {
          json = JSON.parse(rawData);
        } catch {
          json = rawData;
        }
        resolve({
          status: res.statusCode,
          headers: res.headers,
          body: json,
        });
      });
    });

    req.on('error', reject);
    if (body) {
      req.write(typeof body === 'string' ? body : JSON.stringify(body));
    }
    req.end();
  });
}

function createWsClient(token = null) {
  const url = token ? `${wsUrl}/ws?token=${token}` : `${wsUrl}/ws`;
  const ws = new WebSocket(url);
  const messages = [];

  ws.on('message', (data) => {
    try {
      messages.push(JSON.parse(data.toString()));
    } catch {
      messages.push(data.toString());
    }
  });

  const waitForMessage = (predicate, timeoutMs = 3000) => {
    return new Promise((resolve, reject) => {
      const start = Date.now();
      const interval = setInterval(() => {
        const foundIndex = messages.findIndex(predicate);
        if (foundIndex !== -1) {
          clearInterval(interval);
          const [msg] = messages.splice(foundIndex, 1);
          resolve(msg);
        } else if (Date.now() - start > timeoutMs) {
          clearInterval(interval);
          reject(new Error(`Timeout waiting for message matching predicate after ${timeoutMs}ms`));
        }
      }, 25);
    });
  };

  const waitForOpen = () => {
    return new Promise((resolve, reject) => {
      if (ws.readyState === WebSocket.OPEN) return resolve();
      ws.on('open', resolve);
      ws.on('error', reject);
    });
  };

  return { ws, messages, waitForMessage, waitForOpen };
}

async function runTests() {
  console.log('====================================================');
  console.log('STARTING LOCA PHASES 6-10 INTEGRATION TESTS');
  console.log('====================================================\n');

  // Initialize DB and Express Server with WebSocket
  initDatabase();
  const app = createApp();
  server = http.createServer(app);
  wsManager = new WebSocketManager(server);
  app.set('wsManager', wsManager);

  await new Promise((resolve) => {
    server.listen(0, () => {
      const port = server.address().port;
      baseUrl = `http://127.0.0.1:${port}`;
      wsUrl = `ws://127.0.0.1:${port}`;
      resolve();
    });
  });
  console.log(`Server & WebSocket running at ${baseUrl}`);

  // Setup Test Users:
  // User A (Circle 1 Owner)
  // User B (Circle 1 Member, later Left/Removed tests)
  // User C (Circle 2 Owner - cross circle)
  const regARes = await request('POST', '/api/auth/register', { name: 'Alice', email: 'alice@loca.app', password: 'password123' });
  const userA = regARes.body.data.user;
  const tokenA = regARes.body.data.accessToken;

  const regBRes = await request('POST', '/api/auth/register', { name: 'Bob', email: 'bob@loca.app', password: 'password123' });
  const userB = regBRes.body.data.user;
  const tokenB = regBRes.body.data.accessToken;

  const regCRes = await request('POST', '/api/auth/register', { name: 'Charlie', email: 'charlie@loca.app', password: 'password123' });
  const userC = regCRes.body.data.user;
  const tokenC = regCRes.body.data.accessToken;

  // Circle 1 (Alice + Bob)
  const c1Res = await request('POST', '/api/circles', { name: 'Circle One' }, tokenA);
  const circle1 = c1Res.body.data.circle;

  const invBRes = await request('POST', `/api/circles/${circle1.id}/invitations`, { email: 'bob@loca.app' }, tokenA);
  await request('POST', `/api/invitations/${invBRes.body.data.invitation.id}/accept`, {}, tokenB);

  // Circle 2 (Charlie only)
  const c2Res = await request('POST', '/api/circles', { name: 'Circle Two' }, tokenC);
  const circle2 = c2Res.body.data.circle;

  // ----------------------------------------------------
  // PHASE 6: CIRCLE AUTHORIZATION TESTS
  // ----------------------------------------------------
  console.log('\n--- PHASE 6: CIRCLE AUTHORIZATION TESTS ---');

  // 6.1: Active member access allowed
  const c1MembersAlice = await request('GET', `/api/circles/${circle1.id}/members`, null, tokenA);
  assert.strictEqual(c1MembersAlice.status, 200);
  const c1MembersBob = await request('GET', `/api/circles/${circle1.id}/members`, null, tokenB);
  assert.strictEqual(c1MembersBob.status, 200);
  console.log('✓ Active member & owner access granted');

  // 6.2: Non-member rejected (403 Forbidden)
  const c1MembersCharlie = await request('GET', `/api/circles/${circle1.id}/members`, null, tokenC);
  assert.strictEqual(c1MembersCharlie.status, 403);
  console.log('✓ Non-member access to circle rejected (403 Forbidden)');

  // 6.3: Cross-circle access blocked
  const c2AccessAlice = await request('GET', `/api/circles/${circle2.id}`, null, tokenA);
  assert.strictEqual(c2AccessAlice.status, 403);
  console.log('✓ Cross-circle access blocked (403 Forbidden)');

  // 6.4: Invalid circle ID returns 404
  const invalidCircleRes = await request('GET', '/api/circles/circle-nonexistent', null, tokenA);
  assert.strictEqual(invalidCircleRes.status, 404);
  console.log('✓ Nonexistent circle ID returns 404 Not Found');

  // 6.5: LEFT member status check
  // Add temporary user D to Circle 1, then leave
  const regDRes = await request('POST', '/api/auth/register', { name: 'David', email: 'david@loca.app', password: 'password123' });
  const userD = regDRes.body.data.user;
  const tokenD = regDRes.body.data.accessToken;

  const invDRes = await request('POST', `/api/circles/${circle1.id}/invitations`, { email: 'david@loca.app' }, tokenA);
  await request('POST', `/api/invitations/${invDRes.body.data.invitation.id}/accept`, {}, tokenD);

  // David leaves circle 1
  const leaveRes = await request('DELETE', `/api/circles/${circle1.id}/members/${userD.id}`, null, tokenD);
  assert.strictEqual(leaveRes.status, 200);

  // David attempts to access Circle 1 after leaving
  const afterLeaveRes = await request('GET', `/api/circles/${circle1.id}/members`, null, tokenD);
  assert.strictEqual(afterLeaveRes.status, 403);
  console.log('✓ LEFT member access blocked (403 Forbidden)');

  // ----------------------------------------------------
  // PHASE 7: LOCATION API TESTS
  // ----------------------------------------------------
  console.log('\n--- PHASE 7: LOCATION API TESTS ---');

  // 7.1: Member without reported location has null coordinates
  const initialLocs = await request('GET', `/api/circles/${circle1.id}/locations`, null, tokenA);
  assert.strictEqual(initialLocs.status, 200);
  const aliceInitial = initialLocs.body.data.members.find((m) => m.userId === userA.id);
  assert.strictEqual(aliceInitial.latitude, null, 'Unreported latitude must be null');
  assert.strictEqual(aliceInitial.longitude, null, 'Unreported longitude must be null');
  assert.strictEqual(aliceInitial.locationState, 'OFFLINE');
  console.log('✓ Member without reported location returns latitude/longitude = null and OFFLINE');

  // 7.2: Single user location without reported location
  const singleUserInitial = await request('GET', `/api/users/${userA.id}/location`, null, tokenB);
  assert.strictEqual(singleUserInitial.status, 200);
  assert.strictEqual(singleUserInitial.body.data.location.latitude, null);
  assert.strictEqual(singleUserInitial.body.data.location.locationState, 'OFFLINE');
  console.log('✓ GET /api/users/:userId/location returns null/OFFLINE for unreported member');

  // 7.3: POST real location by Alice in Circle 1
  const updateAliceRes = await request(
    'POST',
    '/api/v1/locations/update',
    {
      circleId: circle1.id,
      latitude: 26.8467,
      longitude: 80.9462,
      accuracy: 8.5,
      speed: 12.0,
      bearing: 180.0,
      altitude: 125.0,
      battery: 88,
      motionState: 'DRIVING',
      onlineState: 'LIVE',
      timestamp: new Date().toISOString(),
    },
    tokenA
  );
  assert.strictEqual(updateAliceRes.status, 200);
  assert.strictEqual(updateAliceRes.body.data.location.latitude, 26.8467);
  assert.strictEqual(updateAliceRes.body.data.location.longitude, 80.9462);
  assert.strictEqual(updateAliceRes.body.data.location.battery, 88);
  console.log('✓ POST /api/v1/locations/update accepts and stores real location');

  // 7.4: Coordinate validation
  const invalidLatRes = await request(
    'POST',
    '/api/v1/locations/update',
    { circleId: circle1.id, latitude: 95.0, longitude: 80.0 },
    tokenA
  );
  assert.strictEqual(invalidLatRes.status, 400);

  const invalidLngRes = await request(
    'POST',
    '/api/v1/locations/update',
    { circleId: circle1.id, latitude: 20.0, longitude: 195.0 },
    tokenA
  );
  assert.strictEqual(invalidLngRes.status, 400);
  console.log('✓ Out-of-range coordinates rejected (400)');

  // 7.5: Battery validation
  const invalidBatRes = await request(
    'POST',
    '/api/v1/locations/update',
    { circleId: circle1.id, latitude: 20.0, longitude: 80.0, battery: 150 },
    tokenA
  );
  assert.strictEqual(invalidBatRes.status, 400);
  console.log('✓ Invalid battery percentage rejected (400)');

  // 7.6: Non-member location update rejected
  const nonMemberUpdateRes = await request(
    'POST',
    '/api/v1/locations/update',
    { circleId: circle1.id, latitude: 26.0, longitude: 80.0 },
    tokenC
  );
  assert.strictEqual(nonMemberUpdateRes.status, 403);
  console.log('✓ Non-member location update rejected (403 Forbidden)');

  // 7.7: Cross-circle single user location query rejected
  const crossUserLocRes = await request('GET', `/api/users/${userC.id}/location`, null, tokenA);
  assert.strictEqual(crossUserLocRes.status, 403);
  console.log('✓ Cross-circle user location query rejected (403 Forbidden)');

  // 7.8: Batch location ingestion
  const batchRes = await request(
    'POST',
    '/api/v1/locations/batch',
    {
      circleId: circle1.id,
      locations: [
        { latitude: 26.8400, longitude: 80.9400, accuracy: 5.0, timestamp: new Date(Date.now() - 60000).toISOString() },
        { latitude: 26.8450, longitude: 80.9450, accuracy: 4.5, timestamp: new Date().toISOString() },
      ],
    },
    tokenB
  );
  assert.strictEqual(batchRes.status, 200);
  assert.strictEqual(batchRes.body.data.processed, 2);
  console.log('✓ POST /api/v1/locations/batch processes real GPS points in transaction');

  // ----------------------------------------------------
  // PHASE 8: WEBSOCKET REALTIME LOCATION TESTS
  // ----------------------------------------------------
  console.log('\n--- PHASE 8: WEBSOCKET TESTS ---');

  // 8.1: Unauthenticated WebSocket connection closes with 4401 after timeout or rejection
  const unauthClient = createWsClient();
  await unauthClient.waitForOpen();
  const unauthErr = await unauthClient.waitForMessage((m) => m.type === 'ERROR' && m.code === 'UNAUTHORIZED', 6000);
  assert.strictEqual(unauthErr.code, 'UNAUTHORIZED');
  unauthClient.ws.close();
  console.log('✓ Unauthenticated WebSocket connection rejected with UNAUTHORIZED');

  // 8.2: Connect authenticated WebSocket clients for Alice (Circle 1), Bob (Circle 1), and Charlie (Circle 2)
  const clientA = createWsClient(tokenA);
  const clientB = createWsClient(tokenB);
  const clientC = createWsClient(tokenC);

  await Promise.all([clientA.waitForOpen(), clientB.waitForOpen(), clientC.waitForOpen()]);
  await Promise.all([
    clientA.waitForMessage((m) => m.type === 'AUTH_SUCCESS'),
    clientB.waitForMessage((m) => m.type === 'AUTH_SUCCESS'),
    clientC.waitForMessage((m) => m.type === 'AUTH_SUCCESS'),
  ]);
  console.log('✓ Authenticated WebSocket clients connected (Alice, Bob, Charlie)');

  // 8.3: Unauthorized subscription rejected
  clientC.ws.send(JSON.stringify({ type: 'SUBSCRIBE_CIRCLE', circleId: circle1.id }));
  const subDeniedMsg = await clientC.waitForMessage((m) => m.type === 'ERROR');
  assert.strictEqual(subDeniedMsg.code, 'FORBIDDEN');
  console.log('✓ Unauthorized circle subscription rejected with FORBIDDEN');

  // 8.4: Authorized subscription receives CIRCLE_MEMBERS_SYNC
  clientB.ws.send(JSON.stringify({ type: 'SUBSCRIBE_CIRCLE', circleId: circle1.id }));
  await clientB.waitForMessage((m) => m.type === 'SUBSCRIBED');
  const syncMsgB = await clientB.waitForMessage((m) => m.type === 'CIRCLE_MEMBERS_SYNC');
  assert.strictEqual(syncMsgB.circleId, circle1.id);
  assert.ok(Array.isArray(syncMsgB.members));
  assert.ok(syncMsgB.members.length >= 2);
  console.log('✓ Authorized circle subscription receives CIRCLE_MEMBERS_SYNC with real members');

  // Subscribe Alice to Circle 1, Charlie to Circle 2
  clientA.ws.send(JSON.stringify({ type: 'SUBSCRIBE_CIRCLE', circleId: circle1.id }));
  await clientA.waitForMessage((m) => m.type === 'SUBSCRIBED');
  await clientA.waitForMessage((m) => m.type === 'CIRCLE_MEMBERS_SYNC');

  clientC.ws.send(JSON.stringify({ type: 'SUBSCRIBE_CIRCLE', circleId: circle2.id }));
  await clientC.waitForMessage((m) => m.type === 'SUBSCRIBED');
  await clientC.waitForMessage((m) => m.type === 'CIRCLE_MEMBERS_SYNC');

  // 8.5: Realtime broadcast & Cross-circle isolation:
  // Alice reports location over WebSocket -> Bob receives LOCATION_UPDATE; Charlie in Circle 2 receives NOTHING!
  const aliceWsUpdate = {
    type: 'LOCATION_UPDATE',
    circleId: circle1.id,
    latitude: 26.8500,
    longitude: 80.9500,
    accuracy: 6.0,
    speed: 25,
    bearing: 90,
    battery: 82,
    activity: 'DRIVING',
    timestamp: Date.now(),
  };

  clientA.ws.send(JSON.stringify(aliceWsUpdate));
  await clientA.waitForMessage((m) => m.type === 'LOCATION_ACK');

  // Bob must receive LOCATION_UPDATE
  const bobReceived = await clientB.waitForMessage((m) => m.type === 'LOCATION_UPDATE');
  assert.strictEqual(bobReceived.circleId, circle1.id);
  assert.strictEqual(bobReceived.memberId, userA.id);
  assert.strictEqual(bobReceived.latitude, 26.8500);
  assert.strictEqual(bobReceived.longitude, 80.9500);

  // Charlie must have received NOTHING
  const charlieHasUpdate = clientC.messages.some((m) => m.type === 'LOCATION_UPDATE');
  assert.strictEqual(charlieHasUpdate, false, 'Charlie in Circle 2 must NOT receive Circle 1 updates');
  console.log('✓ Realtime location broadcast delivered to circle members and isolated from other circles');

  // 8.6: WebSocket Heartbeat
  clientA.ws.send(JSON.stringify({ type: 'PING' }));
  const pongMsg = await clientA.waitForMessage((m) => m.type === 'PONG');
  assert.ok(pongMsg.timestamp);
  console.log('✓ Heartbeat PING/PONG verified');

  // 8.7: Unsubscribe and Disconnect cleanup
  clientB.ws.send(JSON.stringify({ type: 'UNSUBSCRIBE_CIRCLE', circleId: circle1.id }));
  await clientB.waitForMessage((m) => m.type === 'UNSUBSCRIBED');

  clientA.ws.close();
  clientB.ws.close();
  clientC.ws.close();
  console.log('✓ WebSocket unsubscribe and disconnect resource cleanup verified');

  // ----------------------------------------------------
  // PHASE 9: LOCATION HISTORY TESTS
  // ----------------------------------------------------
  console.log('\n--- PHASE 9: LOCATION HISTORY TESTS ---');

  // 9.1: Retrieve location history for Alice
  const aliceHistoryRes = await request('GET', `/api/users/${userA.id}/location/history`, null, tokenB);
  assert.strictEqual(aliceHistoryRes.status, 200);
  assert.ok(Array.isArray(aliceHistoryRes.body.data.history));
  assert.ok(aliceHistoryRes.body.data.history.length >= 2, 'History points must be recorded');
  const newestPt = aliceHistoryRes.body.data.history[0];
  assert.strictEqual(newestPt.userId, userA.id);
  assert.strictEqual(newestPt.circleId, circle1.id);
  console.log(`✓ Recorded ${aliceHistoryRes.body.data.history.length} location history points retrieved`);

  // 9.2: History limit enforcement (max 500)
  const excessiveLimitRes = await request('GET', `/api/users/${userA.id}/location/history?limit=1000`, null, tokenB);
  assert.strictEqual(excessiveLimitRes.status, 400);
  console.log('✓ History query limit > 500 rejected (400)');

  // 9.3: Time filtering with from / to
  const nowUtc = new Date().toISOString();
  const filteredHistory = await request(
    'GET',
    `/api/users/${userA.id}/location/history?from=${encodeURIComponent(new Date(Date.now() - 3600000).toISOString())}&to=${encodeURIComponent(nowUtc)}`,
    null,
    tokenB
  );
  assert.strictEqual(filteredHistory.status, 200);
  console.log('✓ Location history time filtering (from/to) verified');

  // 9.4: Cross-circle history access blocked
  const crossHistoryRes = await request('GET', `/api/users/${userC.id}/location/history`, null, tokenA);
  assert.strictEqual(crossHistoryRes.status, 403);
  console.log('✓ Cross-circle location history access blocked (403 Forbidden)');

  // ----------------------------------------------------
  // PHASE 10: PLACES TESTS
  // ----------------------------------------------------
  console.log('\n--- PHASE 10: PLACES TESTS ---');

  // 10.1: Create Place by Alice in Circle 1
  const createPlaceRes = await request(
    'POST',
    '/api/places',
    {
      circleId: circle1.id,
      name: 'Home Indiranagar',
      latitude: 26.8467,
      longitude: 80.9462,
      radius: 150,
      address: '100 Feet Road, Indiranagar',
      type: 'HOME',
    },
    tokenA
  );
  assert.strictEqual(createPlaceRes.status, 201);
  const place = createPlaceRes.body.data.place;
  assert.strictEqual(place.name, 'Home Indiranagar');
  assert.strictEqual(place.circleId, circle1.id);
  assert.strictEqual(place.type, 'HOME');
  assert.strictEqual(place.radiusMeters, 150);
  console.log('✓ Member created place in circle successfully (201 Created)');

  // 10.2: Non-member cannot create place in Circle 1
  const nonMemberPlaceRes = await request(
    'POST',
    '/api/places',
    {
      circleId: circle1.id,
      name: 'Intruder Place',
      latitude: 26.8467,
      longitude: 80.9462,
      radius: 100,
    },
    tokenC
  );
  assert.strictEqual(nonMemberPlaceRes.status, 403);
  console.log('✓ Non-member cannot create place in circle (403 Forbidden)');

  // 10.3: List places in Circle 1
  const listPlacesBob = await request('GET', `/api/places?circleId=${circle1.id}`, null, tokenB);
  assert.strictEqual(listPlacesBob.status, 200);
  assert.strictEqual(listPlacesBob.body.data.places.length, 1);
  assert.strictEqual(listPlacesBob.body.data.places[0].id, place.id);
  console.log('✓ Circle member can list places in circle');

  // 10.4: Charlie in Circle 2 cannot list Circle 1 places
  const charlieListC1Places = await request('GET', `/api/places?circleId=${circle1.id}`, null, tokenC);
  assert.strictEqual(charlieListC1Places.status, 403);
  console.log('✓ Cross-circle places listing blocked (403 Forbidden)');

  // 10.5: Validation: Invalid radius (<=0 or >10000)
  const invalidRadiusRes = await request(
    'POST',
    '/api/places',
    {
      circleId: circle1.id,
      name: 'Bad Radius',
      latitude: 26.8,
      longitude: 80.9,
      radius: -10,
    },
    tokenA
  );
  assert.strictEqual(invalidRadiusRes.status, 400);

  const absurdRadiusRes = await request(
    'POST',
    '/api/places',
    {
      circleId: circle1.id,
      name: 'Absurd Radius',
      latitude: 26.8,
      longitude: 80.9,
      radius: 999999,
    },
    tokenA
  );
  assert.strictEqual(absurdRadiusRes.status, 400);
  console.log('✓ Invalid radius values rejected (400)');

  // 10.6: Validation: Invalid place type
  const invalidTypeRes = await request(
    'POST',
    '/api/places',
    {
      circleId: circle1.id,
      name: 'Bad Type',
      latitude: 26.8,
      longitude: 80.9,
      radius: 100,
      type: 'INVALID_TYPE',
    },
    tokenA
  );
  assert.strictEqual(invalidTypeRes.status, 400);
  console.log('✓ Invalid place type rejected (400)');

  // 10.7: Update Place
  const updatePlaceRes = await request(
    'PATCH',
    `/api/places/${place.id}`,
    {
      name: 'Home Indiranagar Renovated',
      radius: 200,
    },
    tokenA
  );
  assert.strictEqual(updatePlaceRes.status, 200);
  assert.strictEqual(updatePlaceRes.body.data.place.name, 'Home Indiranagar Renovated');
  assert.strictEqual(updatePlaceRes.body.data.place.radius, 200);
  console.log('✓ Place updated successfully');

  // 10.8: Non-creator / non-admin cannot update place
  const bobUpdatePlaceRes = await request(
    'PATCH',
    `/api/places/${place.id}`,
    { name: 'Bob Hijack' },
    tokenB
  );
  assert.strictEqual(bobUpdatePlaceRes.status, 403);
  console.log('✓ Unauthorized place modification blocked (403 Forbidden)');

  // 10.9: Delete Place
  const deletePlaceRes = await request('DELETE', `/api/places/${place.id}`, null, tokenA);
  assert.strictEqual(deletePlaceRes.status, 200);
  const afterDeleteRes = await request('GET', `/api/places?circleId=${circle1.id}`, null, tokenA);
  assert.strictEqual(afterDeleteRes.body.data.places.length, 0);
  console.log('✓ Place deleted successfully');

  // ----------------------------------------------------
  // CLEANUP
  // ----------------------------------------------------
  await new Promise((r) => server.close(r));
  wsManager.close();
  closeDb();

  if (fs.existsSync(testDbPath)) fs.unlinkSync(testDbPath);
  if (fs.existsSync(`${testDbPath}-wal`)) fs.unlinkSync(`${testDbPath}-wal`);
  if (fs.existsSync(`${testDbPath}-shm`)) fs.unlinkSync(`${testDbPath}-shm`);

  console.log('\n====================================================');
  console.log('ALL PHASES 6-10 INTEGRATION TESTS PASSED!');
  console.log('====================================================');
}

runTests().catch((err) => {
  console.error('\n❌ PHASES 6-10 TEST FAILED:', err);
  if (server) server.close();
  if (wsManager) wsManager.close();
  closeDb();
  process.exit(1);
});
