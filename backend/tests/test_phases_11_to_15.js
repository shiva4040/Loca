import assert from 'assert';
import fs from 'fs';
import path from 'path';
import http from 'http';
import { fileURLToPath } from 'url';
import WebSocket from 'ws';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

// Set test environment
process.env.NODE_ENV = 'test';
const testDbPath = path.resolve(__dirname, 'test_loca_11_15.db');
if (fs.existsSync(testDbPath)) {
  fs.unlinkSync(testDbPath);
}
if (fs.existsSync(`${testDbPath}-wal`)) fs.unlinkSync(`${testDbPath}-wal`);
if (fs.existsSync(`${testDbPath}-shm`)) fs.unlinkSync(`${testDbPath}-shm`);

process.env.DATABASE_PATH = testDbPath;
process.env.JWT_ACCESS_SECRET = 'test_access_secret_super_secure_32_characters_long_123';
process.env.JWT_REFRESH_SECRET = 'test_refresh_secret_super_secure_32_characters_long_123';
process.env.JWT_ACCESS_EXPIRES_IN = '1h';

// Import modules after env
const { initDatabase, getDb, closeDb } = await import('../src/config/database.js');
const { createApp } = await import('../src/app.js');
const { WebSocketManager } = await import('../src/websocket/wsManager.js');
const { haversineDistanceMeters } = await import('../src/services/geofenceService.js');
const { getScoreTier } = await import('../src/services/safetyScoreService.js');

let server;
let baseUrl;
let wsUrl;
let wsManager;

function request(method, pathUrl, body = null, token = null) {
  return new Promise((resolve, reject) => {
    const url = new URL(pathUrl, baseUrl);
    const headers = { 'Content-Type': 'application/json' };
    if (token) headers['Authorization'] = `Bearer ${token}`;

    const req = http.request(
      url,
      { method, headers },
      (res) => {
        let data = '';
        res.on('data', (chunk) => (data += chunk));
        res.on('end', () => {
          let parsed;
          try {
            parsed = JSON.parse(data);
          } catch {
            parsed = data;
          }
          resolve({ status: res.statusCode, headers: res.headers, body: parsed });
        });
      }
    );
    req.on('error', reject);
    if (body) req.write(JSON.stringify(body));
    req.end();
  });
}

async function sendLocation(body, token) {
  await new Promise((r) => setTimeout(r, 120)); // Ensure rate limiter (>100ms) clears
  const res = await request('POST', '/api/v1/locations/update', body, token);
  assert.strictEqual(res.status, 200, `Location update failed with ${res.status}: ${JSON.stringify(res.body)}`);
  return res;
}

async function runTests() {
  console.log('====================================================');
  console.log('STARTING LOCA PHASES 11-15 INTEGRATION TESTS');
  console.log('====================================================\n');

  initDatabase();
  const app = createApp();
  server = http.createServer(app);
  wsManager = new WebSocketManager(server);
  app.set('wsManager', wsManager);

  await new Promise((resolve) => {
    server.listen(0, '127.0.0.1', () => {
      const port = server.address().port;
      baseUrl = `http://127.0.0.1:${port}`;
      wsUrl = `ws://127.0.0.1:${port}/ws`;
      console.log(`Server & WebSocket running at ${baseUrl}`);
      resolve();
    });
  });

  // Setup Users: Alice (Circle 1 Owner), Bob (Circle 1 Member), Charlie (Circle 2 Owner, Outsider)
  const regAlice = await request('POST', '/api/auth/register', { name: 'Alice', email: 'alice@example.com', password: 'password123' });
  const tokenAlice = regAlice.body.data.accessToken;
  const userAlice = regAlice.body.data.user;

  const regBob = await request('POST', '/api/auth/register', { name: 'Bob', email: 'bob@example.com', password: 'password123' });
  const tokenBob = regBob.body.data.accessToken;
  const userBob = regBob.body.data.user;

  const regCharlie = await request('POST', '/api/auth/register', { name: 'Charlie', email: 'charlie@example.com', password: 'password123' });
  const tokenCharlie = regCharlie.body.data.accessToken;
  const userCharlie = regCharlie.body.data.user;

  // Alice creates Circle 1 and invites Bob
  const createCircleRes = await request('POST', '/api/circles', { name: "Alice's Circle" }, tokenAlice);
  const circleId = createCircleRes.body.data.circle.id;

  const inviteRes = await request('POST', `/api/circles/${circleId}/invitations`, { email: 'bob@example.com' }, tokenAlice);
  await request('POST', `/api/invitations/${inviteRes.body.data.invitation.id}/accept`, null, tokenBob);

  // Charlie creates Circle 2 (Isolated)
  const circle2Res = await request('POST', '/api/circles', { name: "Charlie's Circle" }, tokenCharlie);
  const circle2Id = circle2Res.body.data.circle.id;

  // Setup WebSocket client for Alice to listen for real-time events
  const receivedWsEvents = [];
  const wsAlice = new WebSocket(`${wsUrl}?token=${tokenAlice}`);
  wsAlice.on('message', (msg) => {
    try {
      receivedWsEvents.push(JSON.parse(msg.toString()));
    } catch {}
  });
  await new Promise((resolve, reject) => {
    if (wsAlice.readyState === WebSocket.OPEN) return resolve();
    wsAlice.on('open', resolve);
    wsAlice.on('error', reject);
  });

  const waitForWsMessage = (predicate, timeoutMs = 2500) => {
    return new Promise((resolve, reject) => {
      const start = Date.now();
      const interval = setInterval(() => {
        const foundIndex = receivedWsEvents.findIndex(predicate);
        if (foundIndex !== -1) {
          clearInterval(interval);
          const [item] = receivedWsEvents.splice(foundIndex, 1);
          resolve(item);
        } else if (Date.now() - start > timeoutMs) {
          clearInterval(interval);
          reject(new Error(`Timeout after ${timeoutMs}ms waiting for WS message. Received: ${JSON.stringify(receivedWsEvents)}`));
        }
      }, 25);
    });
  };

  // Wait for AUTH_SUCCESS, then Subscribe to Circle 1
  await waitForWsMessage((m) => m.type === 'AUTH_SUCCESS');
  wsAlice.send(JSON.stringify({ type: 'SUBSCRIBE_CIRCLE', circleId }));
  await waitForWsMessage((m) => m.type === 'SUBSCRIBED');
  await waitForWsMessage((m) => m.type === 'CIRCLE_MEMBERS_SYNC');

  // ====================================================
  // PHASE 11: GEOFENCING TESTS
  // ====================================================
  console.log('\n--- PHASE 11: GEOFENCING TESTS ---');

  // Test 11.1: Haversine distance unit test
  const dist = haversineDistanceMeters(12.9716, 77.5946, 12.9720, 77.5950);
  assert.ok(dist > 50 && dist < 70, `Haversine distance should be ~60m, got ${dist}`);
  console.log('✓ Haversine distance calculation verified');

  // Test 11.2: Create a Place (Home) with radius 150m in Circle 1
  const createPlaceRes = await request('POST', '/api/places', {
    circleId,
    name: 'Home',
    latitude: 12.9716,
    longitude: 77.5946,
    radius: 150,
    type: 'HOME',
  }, tokenAlice);
  assert.strictEqual(createPlaceRes.status, 201);
  const placeId = createPlaceRes.body.data.place.id;

  // Test 11.3: Configure Geofence for this place
  const createGfRes = await request('POST', '/api/geofences', {
    placeId,
    circleId,
    radius: 150,
    enabled: true,
  }, tokenAlice);
  assert.strictEqual(createGfRes.status, 200);
  assert.strictEqual(createGfRes.body.enabled, true);
  assert.strictEqual(createGfRes.body.radius, 150);
  const geofenceId = createGfRes.body.id;
  console.log('✓ Geofence configured for place');

  // Test 11.4: Cross-circle access forbidden
  const charlieGfRes = await request('GET', `/api/circles/${circleId}/geofences`, null, tokenCharlie);
  assert.strictEqual(charlieGfRes.status, 403);
  console.log('✓ Cross-circle geofence listing blocked (403)');

  // Test 11.5: List circle geofences
  const listGfRes = await request('GET', `/api/circles/${circleId}/geofences`, null, tokenAlice);
  assert.strictEqual(listGfRes.status, 200);
  assert.strictEqual(listGfRes.body.geofences.length, 1);
  assert.strictEqual(listGfRes.body.geofences[0].currentState, 'UNKNOWN');
  console.log('✓ Initial geofence state is UNKNOWN');

  // Test 11.6: First observation established baseline (outside), does not emit false enter event
  receivedWsEvents.length = 0;
  await sendLocation({
    circleId,
    latitude: 12.9800, // ~1 km away
    longitude: 77.5946,
    accuracy: 10,
    timestamp: new Date().toISOString(),
  }, tokenBob);

  await new Promise((r) => setTimeout(r, 100));
  const gfEventsAfterFirst = receivedWsEvents.filter((e) => e.type === 'PLACE_ALERT');
  assert.strictEqual(gfEventsAfterFirst.length, 0, 'First observation should establish baseline without false enter');
  console.log('✓ First observation establishes baseline without false enter event');

  // Test 11.7: Move Bob inside geofence (within 150m - margin -> lat 12.9716, lon 77.5946 = 0m distance)
  await sendLocation({
    circleId,
    latitude: 12.9716,
    longitude: 77.5946,
    accuracy: 10,
    timestamp: new Date().toISOString(),
  }, tokenBob);

  const enterEvent = await waitForWsMessage((e) => e.type === 'PLACE_ALERT' && e.event === 'PLACE_ENTER');
  assert.strictEqual(enterEvent.userId, userBob.id);
  console.log('✓ PLACE_ENTER event generated and broadcast over WebSocket');

  // Test 11.8: Repeated points inside do NOT generate repeated enter events
  receivedWsEvents.length = 0;
  await sendLocation({
    circleId,
    latitude: 12.97162,
    longitude: 77.59462,
    accuracy: 10,
    timestamp: new Date().toISOString(),
  }, tokenBob);
  await new Promise((r) => setTimeout(r, 100));
  const repeatedEnter = receivedWsEvents.filter((e) => e.type === 'PLACE_ALERT');
  assert.strictEqual(repeatedEnter.length, 0, 'Repeated points inside must not generate repeated enter');
  console.log('✓ Repeated locations inside geofence do not generate duplicate ENTER');

  // Test 11.9: Jitter protection (near boundary, within margin: radius=150, dist=145m, margin=15m -> not exit yet)
  receivedWsEvents.length = 0;
  await sendLocation({
    circleId,
    latitude: 12.9729,
    longitude: 77.5946,
    accuracy: 15,
    timestamp: new Date().toISOString(),
  }, tokenBob);
  await new Promise((r) => setTimeout(r, 100));
  const jitterEvents = receivedWsEvents.filter((e) => e.type === 'PLACE_ALERT');
  assert.strictEqual(jitterEvents.length, 0, 'Hysteresis prevents rapid boundary oscillation');
  console.log('✓ Hysteresis boundary margin protects against GPS jitter');

  // Test 11.10: Move Bob far outside (> radius + margin -> lat 12.9800 ~ 950m)
  await sendLocation({
    circleId,
    latitude: 12.9800,
    longitude: 77.5946,
    accuracy: 10,
    timestamp: new Date().toISOString(),
  }, tokenBob);
  const exitEvent = await waitForWsMessage((e) => e.type === 'PLACE_ALERT' && e.event === 'PLACE_EXIT');
  assert.strictEqual(exitEvent.userId, userBob.id);
  console.log('✓ PLACE_EXIT event generated upon crossing outside boundary');

  // Test 11.11: Query Geofence events API
  const gfEventsRes = await request('GET', `/api/circles/${circleId}/geofence-events`, null, tokenAlice);
  assert.strictEqual(gfEventsRes.status, 200);
  assert.ok(gfEventsRes.body.events.length >= 2);
  console.log('✓ GET /api/circles/:circleId/geofence-events returns recorded events');

  // Test 11.12: Disable geofence and verify no events triggered
  await request('PATCH', `/api/geofences/${geofenceId}`, { enabled: false }, tokenAlice);
  receivedWsEvents.length = 0;
  await sendLocation({
    circleId,
    latitude: 12.9716,
    longitude: 77.5946,
    accuracy: 10,
    timestamp: new Date().toISOString(),
  }, tokenBob);
  await new Promise((r) => setTimeout(r, 100));
  const disabledEvents = receivedWsEvents.filter((e) => e.type === 'PLACE_ALERT');
  assert.strictEqual(disabledEvents.length, 0, 'Disabled geofence must not emit events');
  console.log('✓ Disabled geofence does not generate events');

  // ====================================================
  // PHASE 12: TRIPS TESTS
  // ====================================================
  console.log('\n--- PHASE 12: TRIPS TESTS ---');

  // Test 12.1: Stationary location (speed 0.5 m/s < 3.5 m/s) does not create trip
  await sendLocation({
    circleId,
    latitude: 12.9716,
    longitude: 77.5946,
    speed: 0.5,
    timestamp: new Date(Date.now() - 300000).toISOString(),
  }, tokenBob);
  let activeTripRes = await request('GET', '/api/trips/active', null, tokenBob);
  assert.strictEqual(activeTripRes.body.trip, null);
  console.log('✓ Stationary location does not start a trip');

  // Test 12.2: Single speed spike (speed 5.0 m/s once) does NOT immediately start trip (requires 2-point confirmation)
  const t0 = Date.now() - 250000;
  await sendLocation({
    circleId,
    latitude: 12.9720,
    longitude: 77.5946,
    speed: 5.0,
    timestamp: new Date(t0).toISOString(),
  }, tokenBob);
  activeTripRes = await request('GET', '/api/trips/active', null, tokenBob);
  assert.strictEqual(activeTripRes.body.trip, null, 'Single speed spike must not start trip without confirmation');
  console.log('✓ Single speed spike does not start trip without confirmation');

  // Test 12.3: Second consecutive point >= 3.5 m/s confirms trip start
  const t1 = t0 + 2000;
  await sendLocation({
    circleId,
    latitude: 12.9722,
    longitude: 77.5946,
    speed: 6.0,
    timestamp: new Date(t1).toISOString(),
  }, tokenBob);

  const startTripEvent = await waitForWsMessage((e) => e.type === 'TRIP_UPDATE' && e.event === 'TRIP_STARTED');
  assert.strictEqual(startTripEvent.trip.status, 'ACTIVE');

  activeTripRes = await request('GET', '/api/trips/active', null, tokenBob);
  assert.ok(activeTripRes.body.trip, 'Trip must be active');
  assert.strictEqual(activeTripRes.body.trip.status, 'ACTIVE');
  const tripId = activeTripRes.body.trip.id;
  console.log('✓ Confirmed movement (2 points >= 3.5 m/s) starts active trip & emits TRIP_STARTED');

  // Test 12.4: Continuing movement accumulates distance and updates trip
  const t2 = t1 + 3000;
  await sendLocation({
    circleId,
    latitude: 12.9726,
    longitude: 77.5946,
    speed: 7.5,
    timestamp: new Date(t2).toISOString(),
  }, tokenBob);

  const updatedTripRes = await request('GET', `/api/trips/${tripId}`, null, tokenBob);
  assert.strictEqual(updatedTripRes.status, 200);
  assert.ok(updatedTripRes.body.trip.distanceMeters > 0);
  assert.strictEqual(updatedTripRes.body.trip.maxSpeed, 7.5);
  console.log('✓ Active trip accumulates distance and updates max speed');

  // Test 12.5: Stopping candidate (< 1.2 m/s) for < 180s does NOT complete trip
  const tStop1 = t2 + 10000;
  await sendLocation({
    circleId,
    latitude: 12.9726,
    longitude: 77.5946,
    speed: 0.2,
    timestamp: new Date(tStop1).toISOString(),
  }, tokenBob);
  activeTripRes = await request('GET', '/api/trips/active', null, tokenBob);
  assert.ok(activeTripRes.body.trip && activeTripRes.body.trip.status === 'ACTIVE');
  console.log('✓ Stationary for <180s leaves trip ACTIVE');

  // Test 12.6: Stopping candidate for >= 180s completes trip
  const tStop2 = tStop1 + 185000; // +185 seconds
  await sendLocation({
    circleId,
    latitude: 12.9726,
    longitude: 77.5946,
    speed: 0.1,
    timestamp: new Date(tStop2).toISOString(),
  }, tokenBob);

  const completeTripEvent = await waitForWsMessage((e) => e.type === 'TRIP_UPDATE' && e.event === 'TRIP_COMPLETED');
  assert.strictEqual(completeTripEvent.trip.status, 'COMPLETED');

  const completedTripRes = await request('GET', `/api/trips/${tripId}`, null, tokenBob);
  assert.strictEqual(completedTripRes.body.trip.status, 'COMPLETED');
  assert.ok(completedTripRes.body.trip.durationSeconds >= 180);
  console.log('✓ Stationary for >=180s transitions trip to COMPLETED & emits TRIP_COMPLETED');

  // Test 12.7: Cross-circle authorization on trip access
  const charlieTripRes = await request('GET', `/api/trips/${tripId}`, null, tokenCharlie);
  assert.strictEqual(charlieTripRes.status, 403, 'Charlie cannot access Alice & Bob circle trip');
  console.log('✓ Cross-circle trip access forbidden (403)');

  // ====================================================
  // PHASE 13: TELEMETRY INGESTION & QUERY TESTS
  // ====================================================
  console.log('\n--- PHASE 13: TELEMETRY TESTS ---');

  // Test 13.1: Ingest valid rich telemetry payload
  const telemetryTime = new Date().toISOString();
  const ingestRes = await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: telemetryTime,
    latitude: 12.9716,
    longitude: 77.5946,
    speed: 8.5,
    accuracy: 5.0,
    bearing: 45.0,
    altitude: 920.0,
    accelerometer: { x: 0.2, y: 1.5, z: 9.8 },
    gyroscope: { x: 0.01, y: 0.02, z: 0.0 },
    battery: 88,
    motionState: 'IN_VEHICLE',
  }, tokenBob);
  assert.strictEqual(ingestRes.status, 201);
  assert.ok(ingestRes.body.id);
  console.log('✓ Telemetry record ingested successfully (201 Created)');

  // Test 13.2: Ingestion with missing circleId fails (400)
  const badCircleRes = await request('POST', '/api/v1/locations/telemetry', {
    timestamp: telemetryTime,
    speed: 10,
  }, tokenBob);
  assert.strictEqual(badCircleRes.status, 400);
  console.log('✓ Missing circleId rejected (400)');

  // Test 13.3: Ingestion with invalid sensor data (NaN/out of bounds) fails
  const badSensorRes = await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: telemetryTime,
    accelerometer: { x: 999999, y: 0, z: 0 },
  }, tokenBob);
  assert.strictEqual(badSensorRes.status, 400);
  console.log('✓ Extreme/invalid sensor values rejected (400)');

  // Test 13.4: Cross-circle telemetry query forbidden
  const charlieTelemRes = await request('GET', `/api/users/${userBob.id}/telemetry?circleId=${circleId}`, null, tokenCharlie);
  assert.strictEqual(charlieTelemRes.status, 403);
  console.log('✓ Cross-circle telemetry query blocked (403 Forbidden)');

  // Test 13.5: Authorized member queries telemetry
  const aliceTelemRes = await request('GET', `/api/users/${userBob.id}/telemetry?circleId=${circleId}`, null, tokenAlice);
  assert.strictEqual(aliceTelemRes.status, 200);
  assert.ok(aliceTelemRes.body.telemetry.length >= 1);
  assert.strictEqual(aliceTelemRes.body.telemetry[0].battery, 88);
  console.log('✓ Authorized circle member retrieves telemetry with sensor data');

  // ====================================================
  // PHASE 14: DRIVING EVENTS TESTS
  // ====================================================
  console.log('\n--- PHASE 14: DRIVING EVENTS TESTS ---');

  // Test 14.1: Harsh Acceleration (speed 5 m/s -> 13 m/s in 2s => accel = 4.0 m/s^2 >= 3.0 m/s^2)
  const tAccel0 = Date.now() - 100000;
  await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: new Date(tAccel0).toISOString(),
    latitude: 12.9716,
    longitude: 77.5946,
    speed: 5.0,
    bearing: 90,
  }, tokenBob);

  await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: new Date(tAccel0 + 2000).toISOString(),
    latitude: 12.9718,
    longitude: 77.5946,
    speed: 13.0, // deltaV = 8 m/s in 2s => 4.0 m/s^2 (MEDIUM severity)
    bearing: 90,
  }, tokenBob);

  const accelEvent = await waitForWsMessage((e) => e.type === 'DRIVING_EVENT' && e.event.eventType === 'HARSH_ACCELERATION');
  assert.strictEqual(accelEvent.event.severity, 'MEDIUM');
  console.log('✓ HARSH_ACCELERATION detected (accel >= 3.0 m/s^2) with correct severity');

  // Test 14.2: Harsh Braking (speed 18 m/s -> 8 m/s in 2s => decel = 5.0 m/s^2 >= 3.5 m/s^2)
  // Wait >5s in timestamp to clear debouncing cooldown
  const tBrake0 = tAccel0 + 10000;
  await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: new Date(tBrake0).toISOString(),
    latitude: 12.9720,
    longitude: 77.5946,
    speed: 18.0,
    bearing: 90,
  }, tokenBob);

  await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: new Date(tBrake0 + 2000).toISOString(),
    latitude: 12.9722,
    longitude: 77.5946,
    speed: 8.0, // deltaV = -10 m/s in 2s => 5.0 m/s^2 decel (MEDIUM severity)
    bearing: 90,
  }, tokenBob);

  const brakeEvent = await waitForWsMessage((e) => e.type === 'DRIVING_EVENT' && e.event.eventType === 'HARSH_BRAKING');
  assert.strictEqual(brakeEvent.event.severity, 'MEDIUM');
  console.log('✓ HARSH_BRAKING detected (decel >= 3.5 m/s^2) with correct severity');

  // Test 14.3: Speeding event (speed 28.0 m/s ~ 100.8 km/h >= 25.0 m/s threshold)
  const tSpeed0 = tBrake0 + 10000;
  await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: new Date(tSpeed0).toISOString(),
    latitude: 12.9724,
    longitude: 77.5946,
    speed: 28.0,
    bearing: 90,
  }, tokenBob);

  const speedEvent = await waitForWsMessage((e) => e.type === 'DRIVING_EVENT' && e.event.eventType === 'SPEEDING');
  assert.strictEqual(speedEvent.event.eventType, 'SPEEDING');
  console.log('✓ SPEEDING detected (speed >= 25.0 m/s)');

  // Test 14.4: Sharp Turn with 0/360 wrap-around (bearing 355° -> 15° = 20° change in 0.5s = 40°/s)
  const tTurn0 = tSpeed0 + 10000;
  await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: new Date(tTurn0).toISOString(),
    latitude: 12.9726,
    longitude: 77.5946,
    speed: 8.0,
    bearing: 355.0,
  }, tokenBob);

  await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: new Date(tTurn0 + 500).toISOString(),
    latitude: 12.9728,
    longitude: 77.5948,
    speed: 8.0,
    bearing: 15.0, // 20 deg turn over 0.5s = 40 deg/s >= 25 deg/s
  }, tokenBob);

  const turnEvent = await waitForWsMessage((e) => e.type === 'DRIVING_EVENT' && e.event.eventType === 'SHARP_TURN');
  assert.strictEqual(turnEvent.event.severity, 'MEDIUM');
  console.log('✓ SHARP_TURN detected with correct 0/360 bearing wrap-around normalization');

  // Test 14.5: Debouncing cooldown (submitting another sharp turn 1s later ignored)
  receivedWsEvents.length = 0;
  await request('POST', '/api/v1/locations/telemetry', {
    circleId,
    timestamp: new Date(tTurn0 + 1500).toISOString(),
    latitude: 12.9730,
    longitude: 77.5950,
    speed: 8.0,
    bearing: 60.0,
  }, tokenBob);
  await new Promise((r) => setTimeout(r, 100));
  const debouncedTurn = receivedWsEvents.filter((e) => e.type === 'DRIVING_EVENT' && e.event.eventType === 'SHARP_TURN');
  assert.strictEqual(debouncedTurn.length, 0, 'Should debounce within 5s cooldown');
  console.log('✓ 5-second cooldown successfully debounces duplicate driving events');

  // Test 14.6: Query driving events API
  const bobEventsRes = await request('GET', `/api/users/${userBob.id}/driving-events?circleId=${circleId}`, null, tokenAlice);
  assert.strictEqual(bobEventsRes.status, 200);
  assert.ok(bobEventsRes.body.drivingEvents.length >= 4);
  console.log('✓ GET /api/users/:userId/driving-events returns recorded events');

  // ====================================================
  // PHASE 15: SAFETY SCORE TESTS
  // ====================================================
  console.log('\n--- PHASE 15: SAFETY SCORE TESTS ---');

  // Test 15.1: Tier mapping unit test
  assert.strictEqual(getScoreTier(95), 'EXCELLENT');
  assert.strictEqual(getScoreTier(80), 'GOOD');
  assert.strictEqual(getScoreTier(65), 'FAIR');
  assert.strictEqual(getScoreTier(50), 'NEEDS_ATTENTION');
  console.log('✓ Safety score tier boundaries verified');

  // Test 15.2: User with insufficient data (<500m or no trips) returns INSUFFICIENT_DATA
  const aliceScoreRes = await request('GET', `/api/users/${userAlice.id}/safety-score?circleId=${circleId}`, null, tokenAlice);
  assert.strictEqual(aliceScoreRes.status, 200);
  assert.strictEqual(aliceScoreRes.body.status, 'INSUFFICIENT_DATA');
  assert.strictEqual(aliceScoreRes.body.score, null);
  console.log('✓ User with insufficient data returns status=INSUFFICIENT_DATA and score=null');

  // Test 15.3: User Bob safety score calculation (has trips and driving events)
  const bobScoreRes = await request('GET', `/api/users/${userBob.id}/safety-score?circleId=${circleId}`, null, tokenAlice);
  assert.strictEqual(bobScoreRes.status, 200);
  assert.ok(bobScoreRes.body.score !== null);
  assert.ok(bobScoreRes.body.score >= 0 && bobScoreRes.body.score <= 100);
  assert.ok(bobScoreRes.body.tier);
  assert.ok(bobScoreRes.body.disclaimer.includes('heuristic'));
  assert.ok('harshBraking' in bobScoreRes.body.breakdown);
  assert.ok('harshAcceleration' in bobScoreRes.body.breakdown);
  assert.ok('sharpTurns' in bobScoreRes.body.breakdown);
  assert.ok('speeding' in bobScoreRes.body.breakdown);
  console.log(`✓ Safety score computed for Bob: ${bobScoreRes.body.score} (${bobScoreRes.body.tier}) with full breakdown`);

  // Test 15.4: Circle-level safety score
  const circleScoreRes = await request('GET', `/api/circles/${circleId}/safety-score`, null, tokenAlice);
  assert.strictEqual(circleScoreRes.status, 200);
  assert.strictEqual(circleScoreRes.body.circleId, circleId);
  assert.ok(circleScoreRes.body.members.length === 2);
  console.log('✓ GET /api/circles/:circleId/safety-score returns circle average & member breakdown');

  // Test 15.5: Cross-circle access forbidden on safety score
  const charlieScoreRes = await request('GET', `/api/circles/${circleId}/safety-score`, null, tokenCharlie);
  assert.strictEqual(charlieScoreRes.status, 403);
  console.log('✓ Cross-circle safety score access blocked (403)');

  // Clean up
  wsAlice.close();
  await new Promise((r) => server.close(r));
  if (wsManager) wsManager.close();
  closeDb();

  if (fs.existsSync(testDbPath)) fs.unlinkSync(testDbPath);
  if (fs.existsSync(`${testDbPath}-wal`)) fs.unlinkSync(`${testDbPath}-wal`);
  if (fs.existsSync(`${testDbPath}-shm`)) fs.unlinkSync(`${testDbPath}-shm`);

  console.log('\n====================================================');
  console.log('ALL PHASES 11-15 INTEGRATION TESTS PASSED!');
  console.log('====================================================');
  process.exit(0);
}

runTests().catch((err) => {
  console.error('\n❌ PHASES 11-15 TEST RUNNER FAILURE:', err);
  if (server) server.close();
  closeDb();
  process.exit(1);
});
