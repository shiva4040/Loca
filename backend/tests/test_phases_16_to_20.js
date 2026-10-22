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
const testDbPath = path.resolve(__dirname, 'test_loca_16_20.db');
if (fs.existsSync(testDbPath)) fs.unlinkSync(testDbPath);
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

function createWsClient(token) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(`${wsUrl}?token=${token}`);
    const events = [];
    ws.on('message', (data) => {
      try {
        events.push(JSON.parse(data.toString()));
      } catch {}
    });
    ws.on('open', () => {
      resolve({
        ws,
        events,
        send(obj) {
          ws.send(JSON.stringify(obj));
        },
        waitForMessage(predicate, timeoutMs = 3000) {
          return new Promise((res, rej) => {
            const start = Date.now();
            const timer = setInterval(() => {
              const idx = events.findIndex(predicate);
              if (idx !== -1) {
                clearInterval(timer);
                const [item] = events.splice(idx, 1);
                res(item);
              } else if (Date.now() - start > timeoutMs) {
                clearInterval(timer);
                rej(new Error(`Timeout waiting for WebSocket message. Events received: ${JSON.stringify(events)}`));
              }
            }, 50);
          });
        },
        close() {
          ws.close();
        },
      });
    });
    ws.on('error', reject);
  });
}

describeLoca('Phases 16–20 Integration Tests: Accidents, SOS, Emergencies, Notifications, Offline Sync', async () => {
  let userA, userB, userC;
  let circleA, circleB;

  async function setup() {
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
        resolve();
      });
    });

    // 1. Register User A
    const resA = await request('POST', '/api/auth/register', {
      email: 'usera@loca.test',
      password: 'Password123!',
      name: 'User A',
    });
    userA = { ...resA.body.data.user, token: resA.body.data.accessToken };

    // 2. Register User B
    const resB = await request('POST', '/api/auth/register', {
      email: 'userb@loca.test',
      password: 'Password123!',
      name: 'User B',
    });
    userB = { ...resB.body.data.user, token: resB.body.data.accessToken };

    // 3. Register User C (unauthorized outsider)
    const resC = await request('POST', '/api/auth/register', {
      email: 'userc@loca.test',
      password: 'Password123!',
      name: 'User C',
    });
    userC = { ...resC.body.data.user, token: resC.body.data.accessToken };

    // 4. User A creates Circle A and invites User B
    const circleRes = await request('POST', '/api/circles', { name: 'Family Circle' }, userA.token);
    circleA = circleRes.body.data.circle;

    const inviteRes = await request('POST', `/api/circles/${circleA.id}/invitations`, { email: 'userb@loca.test' }, userA.token);
    await request('POST', `/api/invitations/${inviteRes.body.data.invitation.id}/accept`, null, userB.token);

    // 5. User C creates Circle B (separate)
    const circleBRes = await request('POST', '/api/circles', { name: 'Circle C' }, userC.token);
    circleB = circleBRes.body.data.circle;
  }

  async function teardown() {
    if (wsManager) wsManager.close();
    if (server) await new Promise((r) => server.close(r));
    closeDb();
    if (fs.existsSync(testDbPath)) fs.unlinkSync(testDbPath);
    if (fs.existsSync(`${testDbPath}-wal`)) fs.unlinkSync(`${testDbPath}-wal`);
    if (fs.existsSync(`${testDbPath}-shm`)) fs.unlinkSync(`${testDbPath}-shm`);
  }

  try {
    await setup();

    // ==========================================
    // PHASE 16: ACCIDENT EVENTS
    // ==========================================
    console.log('\n--- Running Phase 16 Tests: Accident Events ---');

    // 16.1 Reject low confidence below heuristic threshold (0.70)
    {
      const res = await request('POST', '/api/v1/accidents/detect', {
        circleId: circleA.id,
        confidence: 0.65, // Below 0.70
        latitude: 37.7749,
        longitude: -122.4194,
      }, userA.token);
      assert.strictEqual(res.status, 400, 'Low confidence below 0.70 must be rejected');
      console.log('✔ Phase 16.1: Rejected candidate with confidence < 0.70');
    }

    // 16.2 Reject invalid coordinates
    {
      const res = await request('POST', '/api/v1/accidents/detect', {
        circleId: circleA.id,
        confidence: 0.85,
        latitude: 120.0, // Invalid latitude
        longitude: -122.4194,
      }, userA.token);
      assert.strictEqual(res.status, 400, 'Invalid latitude must be rejected');
      console.log('✔ Phase 16.2: Rejected invalid coordinates');
    }

    // 16.3 Reject candidate for unauthorized Circle
    {
      const res = await request('POST', '/api/v1/accidents/detect', {
        circleId: circleB.id, // User A not in Circle B
        confidence: 0.88,
        latitude: 37.7749,
        longitude: -122.4194,
      }, userA.token);
      assert.strictEqual(res.status, 403, 'Unauthorized Circle candidate must be rejected');
      console.log('✔ Phase 16.3: Rejected accident candidate for unauthorized Circle');
    }

    // 16.4 Valid accident candidate -> DETECTED / COUNTDOWN status and WebSocket broadcast
    let accidentId;
    {
      const clientB = await createWsClient(userB.token);
      clientB.send({ type: 'SUBSCRIBE_CIRCLE', circleId: circleA.id });
      await clientB.waitForMessage((m) => m.type === 'SUBSCRIBED');

      const res = await request('POST', '/api/v1/accidents/detect', {
        circleId: circleA.id,
        confidence: 0.85,
        latitude: 37.7749,
        longitude: -122.4194,
        speed: 45.5,
        detectionType: 'IMPACT',
        sensorSummary: { gForce: 4.8, deceleration: 'HIGH' },
      }, userA.token);

      assert.strictEqual(res.status, 201, 'Valid accident candidate must return 201');
      assert.strictEqual(res.body.status, 'COUNTDOWN');
      accidentId = res.body.id;

      // Verify User B receives WebSocket ACCIDENT_DETECTED
      const wsMsg = await clientB.waitForMessage((m) => m.type === 'ACCIDENT_DETECTED');
      assert.strictEqual(wsMsg.accident.id, accidentId);
      assert.strictEqual(wsMsg.accident.status, 'COUNTDOWN');
      clientB.close();
      console.log('✔ Phase 16.4: Valid candidate created COUNTDOWN and broadcast to Circle members');
    }

    // 16.5 Duplicate candidate within 60s returns existing event
    {
      const res = await request('POST', '/api/v1/accidents/detect', {
        circleId: circleA.id,
        confidence: 0.90,
        latitude: 37.7750,
        longitude: -122.4195,
      }, userA.token);
      assert.strictEqual(res.status, 200, 'Duplicate candidate must return 200');
      assert.strictEqual(res.body.id, accidentId, 'Must return the existing accident record');
      assert.strictEqual(res.body.isExisting, true);
      console.log('✔ Phase 16.5: Duplicate accident candidate within 60s resolved to existing event');
    }

    // 16.6 User marks safe ("I'M SAFE") -> Transitions to CANCELLED
    {
      const res = await request('POST', `/api/v1/accidents/${accidentId}/cancel`, {}, userA.token);
      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.status, 'CANCELLED');
      console.log('✔ Phase 16.6: COUNTDOWN -> CANCELLED via "I\'M SAFE"');
    }

    // 16.7 Invalid transition from CANCELLED to ACTIVE must be rejected (409)
    {
      const res = await request('POST', `/api/v1/accidents/${accidentId}/activate`, {}, userA.token);
      assert.strictEqual(res.status, 409, 'CANCELLED to ACTIVE must return 409 Conflict');
      console.log('✔ Phase 16.7: Centralized state machine rejected invalid transition (409 Conflict)');
    }

    // 16.8 Full lifecycle: DETECTED -> COUNTDOWN -> ACTIVE -> ACKNOWLEDGED -> RESOLVED
    let secondAccidentId;
    {
      // Fast forward past duplicate window by updating timestamp in DB for testing
      const db = getDb();
      db.prepare("UPDATE accident_events SET detected_at = datetime('now', '-70 seconds')").run();

      const createRes = await request('POST', '/api/v1/accidents/detect', {
        circleId: circleA.id,
        confidence: 0.92,
        latitude: 37.7800,
        longitude: -122.4200,
      }, userA.token);
      assert.strictEqual(createRes.status, 201);
      secondAccidentId = createRes.body.id;

      // 1. Activate after timeout
      const actRes = await request('POST', `/api/v1/accidents/${secondAccidentId}/activate`, {}, userA.token);
      assert.strictEqual(actRes.status, 200);
      assert.strictEqual(actRes.body.status, 'ACTIVE');

      // 2. Member acknowledges
      const ackRes = await request('POST', `/api/v1/accidents/${secondAccidentId}/acknowledge`, {}, userB.token);
      assert.strictEqual(ackRes.status, 200);
      assert.strictEqual(ackRes.body.status, 'ACKNOWLEDGED');

      // 3. Resolve
      const resRes = await request('POST', `/api/v1/accidents/${secondAccidentId}/resolve`, {}, userA.token);
      assert.strictEqual(resRes.status, 200);
      assert.strictEqual(resRes.body.status, 'RESOLVED');

      console.log('✔ Phase 16.8: Verified complete accident lifecycle DETECTED -> COUNTDOWN -> ACTIVE -> ACKNOWLEDGED -> RESOLVED');
    }

    // ==========================================
    // PHASE 17: MANUAL SOS
    // ==========================================
    console.log('\n--- Running Phase 17 Tests: Manual SOS ---');

    // 17.1 Reject SOS for unauthorized Circle
    {
      const res = await request('POST', '/api/v1/emergency/sos', {
        circleId: circleB.id,
        latitude: 37.7749,
        longitude: -122.4194,
      }, userA.token);
      assert.strictEqual(res.status, 403, 'Unauthorized Circle SOS must be rejected');
      console.log('✔ Phase 17.1: Blocked manual SOS to unauthorized Circle');
    }

    // 17.2 Valid manual SOS starts directly in ACTIVE and broadcasts EMERGENCY_ALERT
    let sosEmergencyId;
    {
      const clientB = await createWsClient(userB.token);
      clientB.send({ type: 'SUBSCRIBE_CIRCLE', circleId: circleA.id });
      await clientB.waitForMessage((m) => m.type === 'SUBSCRIBED');

      const res = await request('POST', '/api/v1/emergency/sos', {
        circleId: circleA.id,
        latitude: 37.7749,
        longitude: -122.4194,
        accuracy: 10.0,
        message: 'Need help urgently!',
      }, userA.token);

      assert.strictEqual(res.status, 201);
      assert.strictEqual(res.body.type, 'MANUAL_SOS');
      assert.strictEqual(res.body.status, 'ACTIVE');
      sosEmergencyId = res.body.id;

      // Verify User B receives WebSocket EMERGENCY_ALERT
      const alertMsg = await clientB.waitForMessage((m) => m.type === 'EMERGENCY_ALERT');
      assert.strictEqual(alertMsg.emergency.id, sosEmergencyId);
      assert.strictEqual(alertMsg.emergency.status, 'ACTIVE');
      clientB.close();
      console.log('✔ Phase 17.2: Manual SOS activated immediately and broadcasted EMERGENCY_ALERT');
    }

    // 17.3 Rapid double-tap idempotency: 2nd SOS returns existing emergency
    {
      const res = await request('POST', '/api/v1/emergency/sos', {
        circleId: circleA.id,
        latitude: 37.7750,
        longitude: -122.4195,
      }, userA.token);
      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.id, sosEmergencyId);
      assert.strictEqual(res.body.isExisting, true);
      console.log('✔ Phase 17.3: Double-tap SOS idempotency protected duplicate emergency creation');
    }

    // 17.4 Acknowledge manual SOS by Circle member
    {
      const res = await request('POST', `/api/v1/emergency/${sosEmergencyId}/acknowledge`, {}, userB.token);
      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.status, 'ACKNOWLEDGED');
      console.log('✔ Phase 17.4: Emergency acknowledged by member');
    }

    // 17.5 Resolve manual SOS by initiator
    {
      const res = await request('POST', `/api/v1/emergency/${sosEmergencyId}/resolve`, {}, userA.token);
      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.status, 'RESOLVED');
      console.log('✔ Phase 17.5: Emergency resolved by initiator');
    }

    // ==========================================
    // PHASE 18: EMERGENCY SYSTEM
    // ==========================================
    console.log('\n--- Running Phase 18 Tests: Unified Emergency System ---');

    // 18.1 Invalid transition: Cannot acknowledge an already RESOLVED emergency
    {
      const res = await request('POST', `/api/v1/emergency/${sosEmergencyId}/acknowledge`, {}, userB.token);
      assert.strictEqual(res.status, 409, 'RESOLVED -> ACKNOWLEDGED must return 409');
      console.log('✔ Phase 18.1: State transition validator prevented 409 conflict');
    }

    // 18.2 Bounded emergency history query
    {
      const res = await request('GET', `/api/v1/emergency/history?circleId=${circleA.id}&limit=10`, null, userA.token);
      assert.strictEqual(res.status, 200);
      assert(Array.isArray(res.body.emergencies));
      assert(res.body.emergencies.length >= 1);
      console.log(`✔ Phase 18.2: Emergency history retrieved bounded list (${res.body.emergencies.length} items)`);
    }

    // 18.3 Outsider cannot access Circle emergency history
    {
      const res = await request('GET', `/api/v1/emergency/history?circleId=${circleA.id}`, null, userC.token);
      assert.strictEqual(res.status, 403, 'Outsider must be forbidden from circle emergency history');
      console.log('✔ Phase 18.3: Circle isolation enforced on emergency history');
    }

    // ==========================================
    // PHASE 19: NOTIFICATIONS
    // ==========================================
    console.log('\n--- Running Phase 19 Tests: Notifications ---');

    // 19.1 Verify persistent notifications created for User B during User A's SOS
    let notificationId;
    {
      const res = await request('GET', `/api/v1/notifications?circleId=${circleA.id}`, null, userB.token);
      assert.strictEqual(res.status, 200);
      assert(Array.isArray(res.body.notifications));
      assert(res.body.notifications.length >= 1, 'User B must have received emergency notification');
      const sosNotif = res.body.notifications.find((n) => n.type === 'EMERGENCY_ALERT');
      assert(sosNotif, 'Must find EMERGENCY_ALERT notification');
      assert.strictEqual(sosNotif.isRead, false);
      notificationId = sosNotif.id;
      console.log('✔ Phase 19.1: Persistent emergency notification retrieved by recipient');
    }

    // 19.2 Unauthorized user cannot see other users notifications
    {
      const res = await request('GET', '/api/v1/notifications', null, userC.token);
      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.notifications.length, 0, 'User C must have 0 notifications');
      console.log('✔ Phase 19.2: Notification user isolation verified');
    }

    // 19.3 Mark single notification as read (idempotent)
    {
      const res = await request('PATCH', `/api/v1/notifications/${notificationId}/read`, {}, userB.token);
      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.isRead, true);

      // Repeat request to verify idempotency
      const resRepeat = await request('PATCH', `/api/v1/notifications/${notificationId}/read`, {}, userB.token);
      assert.strictEqual(resRepeat.status, 200);
      assert.strictEqual(resRepeat.body.isRead, true);
      console.log('✔ Phase 19.3: Mark as read succeeded and is idempotent');
    }

    // 19.4 Mark all notifications as read
    {
      const res = await request('PATCH', '/api/v1/notifications/read-all', { circleId: circleA.id }, userB.token);
      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.success, true);
      console.log('✔ Phase 19.4: Mark all as read succeeded');
    }

    // ==========================================
    // PHASE 20: OFFLINE SYNCHRONIZATION
    // ==========================================
    console.log('\n--- Running Phase 20 Tests: Offline Batch Synchronization ---');

    // 20.1 Batch sync of queued offline location, SOS, and telemetry
    const syncItemLocationKey = `test_sync_loc_${Date.now()}`;
    const syncItemSosKey = `test_sync_sos_${Date.now()}`;
    {
      const batchPayload = {
        items: [
          {
            localId: 'local_loc_001',
            idempotencyKey: syncItemLocationKey,
            eventType: 'LOCATION',
            payload: {
              circleId: circleA.id,
              latitude: 37.7760,
              longitude: -122.4180,
              accuracy: 6.5,
              speed: 12.0,
              timestamp: new Date().toISOString(),
              motionState: 'VEHICLE',
            },
          },
          {
            localId: 'local_sos_002',
            idempotencyKey: syncItemSosKey,
            eventType: 'SOS',
            payload: {
              circleId: circleA.id,
              latitude: 37.7760,
              longitude: -122.4180,
              message: 'Queued offline SOS now syncing',
            },
          },
        ],
      };

      const res = await request('POST', '/api/v1/sync', batchPayload, userB.token);
      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.success, true);
      assert.strictEqual(res.body.processedCount, 2);
      assert.strictEqual(res.body.results.length, 2);
      assert.strictEqual(res.body.results[0].status, 'PROCESSED');
      assert.strictEqual(res.body.results[1].status, 'PROCESSED');
      console.log('✔ Phase 20.1: Batch synchronization processed queued offline records');
    }

    // 20.2 Idempotency: Resending same batch returns ALREADY_PROCESSED with zero duplicated records
    {
      const batchPayload = {
        items: [
          {
            localId: 'local_loc_001',
            idempotencyKey: syncItemLocationKey,
            eventType: 'LOCATION',
            payload: {
              circleId: circleA.id,
              latitude: 37.7760,
              longitude: -122.4180,
            },
          },
        ],
      };

      const res = await request('POST', '/api/v1/sync', batchPayload, userB.token);
      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.results[0].status, 'ALREADY_PROCESSED');
      console.log('✔ Phase 20.2: Verified offline sync idempotency guard (ALREADY_PROCESSED)');
    }

    // 20.3 Location Ordering: Stale offline location does not overwrite newer location
    {
      // Set current latest location for User B to NOW
      const nowIso = new Date().toISOString();
      await request('POST', '/api/v1/locations/update', {
        circleId: circleA.id,
        latitude: 37.7800,
        longitude: -122.4100,
        accuracy: 5.0,
        timestamp: nowIso,
      }, userB.token);

      // Now sync an older queued location from 30 minutes ago
      const olderTimestamp = new Date(Date.now() - 30 * 60 * 1000).toISOString();
      const olderKey = `stale_loc_${Date.now()}`;

      const res = await request('POST', '/api/v1/sync', {
        items: [
          {
            localId: 'local_stale_001',
            idempotencyKey: olderKey,
            eventType: 'LOCATION',
            payload: {
              circleId: circleA.id,
              latitude: 37.7000, // Stale coordinates
              longitude: -122.4000,
              accuracy: 5.0,
              timestamp: olderTimestamp,
            },
          },
        ],
      }, userB.token);

      assert.strictEqual(res.status, 200);
      assert.strictEqual(res.body.results[0].status, 'PROCESSED');
      assert.strictEqual(res.body.results[0].data.updatedLatest, false, 'Stale location must NOT overwrite latest map fix');

      // Verify the active latest location is STILL the newer one
      const locCheck = await request('GET', `/api/circles/${circleA.id}/locations`, null, userA.token);
      const userBLoc = locCheck.body.data.members.find((m) => m.userId === userB.id);
      assert(userBLoc);
      assert.strictEqual(userBLoc.latitude, 37.7800, 'Current location must retain the newer coordinates');
      console.log('✔ Phase 20.3: Location ordering verified — older offline observation did NOT overwrite newer location');
    }

    console.log('\n======================================================');
    console.log('ALL PHASES 16–20 INTEGRATION TESTS PASSED SUCCESSFULLY');
    console.log('======================================================\n');
  } finally {
    await teardown();
  }
});

function describeLoca(title, fn) {
  console.log(`\nStarting Suite: ${title}`);
  fn()
    .then(() => {
      console.log(`Suite "${title}" finished with success.`);
      process.exit(0);
    })
    .catch((err) => {
      console.error(`\n❌ Test Suite "${title}" FAILED:`, err);
      process.exit(1);
    });
}
