import assert from 'assert';
import http from 'http';
import { createApp } from '../src/app.js';
import { initDatabase, closeDb, getDb } from '../src/config/database.js';
import { WebSocketManager } from '../src/websocket/wsManager.js';

let server;
let baseUrl;

function request(method, path, body = null, token = null) {
  return new Promise((resolve, reject) => {
    const url = new URL(path, baseUrl);
    const headers = { 'Content-Type': 'application/json' };
    if (token) headers['Authorization'] = `Bearer ${token}`;

    const req = http.request(url, { method, headers }, (res) => {
      let data = '';
      res.on('data', (chunk) => (data += chunk));
      res.on('end', () => {
        let json;
        try {
          json = JSON.parse(data);
        } catch {
          json = data;
        }
        resolve({ status: res.statusCode, body: json });
      });
    });
    req.on('error', reject);
    if (body) req.write(JSON.stringify(body));
    req.end();
  });
}

async function run() {
  process.env.JWT_SECRET = 'test_secret_key_loca_1234567890123456';
  process.env.DATABASE_PATH = ':memory:';

  initDatabase();
  const app = createApp();
  server = http.createServer(app);
  const wsManager = new WebSocketManager(server);

  await new Promise((res) => server.listen(0, res));
  baseUrl = `http://127.0.0.1:${server.address().port}`;

  console.log('Testing Weekly Report and Editable Profile...');

  // 1. Register User
  const email = `alice_${Date.now()}@loca.app`;
  const regRes = await request('POST', '/api/auth/register', {
    name: 'Alice Johnson',
    email,
    password: 'Password123!',
  });
  assert.strictEqual(regRes.status, 201);
  const token = regRes.body.data.accessToken;
  const user = regRes.body.data.user;

  // 2. Test Get Me has new default fields
  const meRes = await request('GET', '/api/users/me', null, token);
  assert.strictEqual(meRes.status, 200);
  assert.strictEqual(meRes.body.data.user.speedUnit, 'kmh');
  assert.strictEqual(meRes.body.data.user.locationSharingEnabled, true);
  assert.strictEqual(meRes.body.data.user.speedThresholdKmh, 90);

  // 3. Test Patch Me updates supported fields
  const updateRes = await request('PATCH', '/api/users/me', {
    name: 'Alice J.',
    phone: '+15551234567',
    emergencyContactName: 'Bob Partner',
    emergencyContactPhone: '+15559876543',
    speedUnit: 'mph',
    speedThresholdKmh: 80.0,
    drivingAlertsEnabled: true,
  }, token);
  assert.strictEqual(updateRes.status, 200);
  assert.strictEqual(updateRes.body.data.user.name, 'Alice J.');
  assert.strictEqual(updateRes.body.data.user.emergencyContactName, 'Bob Partner');
  assert.strictEqual(updateRes.body.data.user.emergencyContactPhone, '+15559876543');
  assert.strictEqual(updateRes.body.data.user.speedUnit, 'mph');
  assert.strictEqual(updateRes.body.data.user.speedThresholdKmh, 80);

  // 4. Create Circle
  const circleRes = await request('POST', '/api/circles', { name: 'Alice Family' }, token);
  assert.strictEqual(circleRes.status, 201);
  const circleId = circleRes.body.data.circle.id;

  // 5. Test Weekly Report with zero trips (status INSUFFICIENT_DATA)
  const reportZero = await request('GET', `/api/trips/weekly-report?circleId=${circleId}`, null, token);
  assert.strictEqual(reportZero.status, 200);
  assert.strictEqual(reportZero.body.data.status, 'INSUFFICIENT_DATA');
  assert.strictEqual(reportZero.body.data.tripCount, 0);
  assert.strictEqual(reportZero.body.data.distractedDriving.status, 'UNAVAILABLE');
  assert.strictEqual(reportZero.body.data.distractedDriving.available, false);
  assert.strictEqual(reportZero.body.data.trends.length, 7);

  // 6. Simulate real trip in DB
  const db = getDb();
  const tripId = `test-trip-${Date.now()}-${Math.random()}`;
  const eventId = `test-event-${Date.now()}-${Math.random()}`;
  const nowIso = new Date().toISOString();
  db.prepare(`
    INSERT INTO trips (id, user_id, circle_id, started_at, ended_at, start_latitude, start_longitude, end_latitude, end_longitude, distance_meters, duration_seconds, average_speed, max_speed, status, created_at, updated_at)
    VALUES (?, ?, ?, ?, ?, 37.7749, -122.4194, 37.7849, -122.4094, 2500, 300, 8.33, 14.5, 'COMPLETED', ?, ?)
  `).run(tripId, user.id, circleId, nowIso, nowIso, nowIso, nowIso);

  // Add a speeding event
  db.prepare(`
    INSERT INTO driving_events (id, user_id, circle_id, trip_id, timestamp, event_type, severity, latitude, longitude, speed, value, threshold, metadata, created_at)
    VALUES (?, ?, ?, ?, ?, 'SPEEDING', 'LOW', 37.78, -122.41, 26.0, 94, 90, '{}', ?)
  `).run(eventId, user.id, circleId, tripId, nowIso, nowIso);

  // 7. Test Weekly Report with real recorded data
  const reportValid = await request('GET', `/api/trips/weekly-report?circleId=${circleId}&weekOffset=0`, null, token);
  assert.strictEqual(reportValid.status, 200);
  assert.strictEqual(reportValid.body.data.status, 'VALID');
  assert.strictEqual(reportValid.body.data.tripCount, 1);
  assert.strictEqual(reportValid.body.data.totalDistanceKm, 2.5);
  assert.strictEqual(reportValid.body.data.events.speeding, 1);
  assert.strictEqual(reportValid.body.data.events.harshBraking, 0);
  assert.strictEqual(reportValid.body.data.safetyScore, 97); // 100 - 3 (LOW speeding)
  assert.strictEqual(reportValid.body.data.scoreTier, 'EXCELLENT');
  assert.strictEqual(reportValid.body.data.comparison.distanceDeltaKm, 2.5);
  assert.strictEqual(reportValid.body.data.comparison.tripsDelta, 1);

  console.log('✅ Weekly Report & Profile tests passed successfully!');

  try { wsManager.close(); } catch (_) {}
  try { server.close(); } catch (_) {}
  try { closeDb(); } catch (_) {}
  process.exit(0);
}

run().catch((err) => {
  console.error('Test failed:', err);
  if (server) server.close();
  closeDb();
  process.exit(1);
});
