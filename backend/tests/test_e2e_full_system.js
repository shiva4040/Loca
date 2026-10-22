import assert from 'assert';
import { WebSocket } from 'ws';
import { createApp } from '../src/app.js';
import { WebSocketManager } from '../src/websocket/wsManager.js';
import { initDatabase, closeDb } from '../src/config/database.js';

const PORT = 4599;
const BASE_URL = `http://127.0.0.1:${PORT}/api`;
const WS_URL = `ws://127.0.0.1:${PORT}/ws`;

async function postJson(url, data, token = null) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers['Authorization'] = `Bearer ${token}`;
  const res = await fetch(url, {
    method: 'POST',
    headers,
    body: JSON.stringify(data),
  });
  const body = await res.json().catch(() => ({}));
  return { status: res.status, body };
}

async function getJson(url, token = null) {
  const headers = {};
  if (token) headers['Authorization'] = `Bearer ${token}`;
  const res = await fetch(url, { method: 'GET', headers });
  const body = await res.json().catch(() => ({}));
  return { status: res.status, body };
}

function connectWs(token) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(`${WS_URL}?token=${token}`);
    const receivedMessages = [];

    ws.on('open', () => resolve({ ws, receivedMessages }));
    ws.on('message', (data) => {
      try {
        const msg = JSON.parse(data.toString());
        receivedMessages.push(msg);
      } catch (err) {
        console.error('WS Parse Error:', err);
      }
    });
    ws.on('error', reject);
  });
}

function waitForMessage(receivedMessages, predicate, timeoutMs = 4000) {
  return new Promise((resolve, reject) => {
    const start = Date.now();
    const interval = setInterval(() => {
      const match = receivedMessages.find(predicate);
      if (match) {
        clearInterval(interval);
        resolve(match);
      } else if (Date.now() - start > timeoutMs) {
        clearInterval(interval);
        reject(new Error(`Timeout waiting for WebSocket message. Received: ${JSON.stringify(receivedMessages)}`));
      }
    }, 50);
  });
}

async function runEndToEndVerification() {
  console.log('===========================================================');
  console.log('LOCA FULL REAL-TIME END-TO-END SYSTEM VERIFICATION');
  console.log('===========================================================');

  initDatabase(':memory:');
  const app = createApp();
  const server = app.listen(PORT);
  const wsManager = new WebSocketManager(server);

  try {
    // 1. Register Alice, Bob, and Charlie
    console.log('\n--- 1. Registering Users ---');
    const ts = Date.now();
    const aliceReg = await postJson(`${BASE_URL}/auth/register`, {
      name: 'Alice Smith',
      email: `alice.${ts}@loca.app`,
      password: 'Password123!',
      phone: '+1555010001',
    });
    assert.strictEqual(aliceReg.status, 201, 'Alice registration failed');
    const aliceToken = aliceReg.body.data.accessToken;
    const aliceId = aliceReg.body.data.user.id;
    console.log(`✔ Alice registered: ID=${aliceId}, MemberID=${aliceReg.body.data.user.memberId}`);

    const bobReg = await postJson(`${BASE_URL}/auth/register`, {
      name: 'Bob Jones',
      email: `bob.${ts}@loca.app`,
      password: 'Password123!',
      phone: '+1555010002',
    });
    assert.strictEqual(bobReg.status, 201, 'Bob registration failed');
    const bobToken = bobReg.body.data.accessToken;
    const bobId = bobReg.body.data.user.id;
    console.log(`✔ Bob registered: ID=${bobId}, MemberID=${bobReg.body.data.user.memberId}`);

    const charlieReg = await postJson(`${BASE_URL}/auth/register`, {
      name: 'Charlie Stranger',
      email: `charlie.${ts}@loca.app`,
      password: 'Password123!',
      phone: '+1555010003',
    });
    assert.strictEqual(charlieReg.status, 201, 'Charlie registration failed');
    const charlieToken = charlieReg.body.data.accessToken;
    console.log(`✔ Charlie registered: ID=${charlieReg.body.data.user.id}`);

    // 2. Alice creates Circle
    console.log('\n--- 2. Circle Creation & Join Code ---');
    const circleRes = await postJson(`${BASE_URL}/circles`, { name: 'Alpha Family' }, aliceToken);
    assert.strictEqual(circleRes.status, 201, 'Circle creation failed');
    const circleId = circleRes.body.data.circle.id;
    const joinCode = circleRes.body.data.circle.joinCode || circleRes.body.data.circle.inviteCode;
    assert.ok(joinCode, 'Circle should have an active join code');
    console.log(`✔ Alice created circle: ID=${circleId}, JoinCode=${joinCode}`);

    // 3. Bob joins circle via join code
    console.log('\n--- 3. Real Join Request & Approval ---');
    const joinRes = await postJson(`${BASE_URL}/circles/join`, { code: joinCode }, bobToken);
    assert.strictEqual(joinRes.status, 200, 'Bob join request failed');
    const requestId = joinRes.body.data.id;
    console.log(`✔ Bob submitted join request: Status=${joinRes.body.data.status}, RequestID=${requestId}`);

    // Alice approves Bob's request
    const approveRes = await postJson(`${BASE_URL}/circles/${circleId}/join-requests/${requestId}/approve`, {}, aliceToken);
    assert.strictEqual(approveRes.status, 200, 'Alice approval failed');
    console.log('✔ Alice approved Bob into the Circle');

    // Verify Bob is now an active member
    const membersRes = await getJson(`${BASE_URL}/circles/${circleId}/members`, bobToken);
    assert.strictEqual(membersRes.status, 200, 'Bob could not fetch members');
    const memberIds = membersRes.body.data.members.map((m) => m.userId);
    assert.ok(memberIds.includes(aliceId) && memberIds.includes(bobId), 'Both Alice and Bob must be active members');
    console.log(`✔ Verified members: ${membersRes.body.data.members.map(m => m.name).join(', ')}`);

    // 4. WebSocket Real-Time Location Sharing
    console.log('\n--- 4. Real-Time WebSocket Multi-Device Distribution ---');
    const aliceSocket = await connectWs(aliceToken);
    const bobSocket = await connectWs(bobToken);
    const charlieSocket = await connectWs(charlieToken);

    // Alice and Bob subscribe to circleId
    aliceSocket.ws.send(JSON.stringify({ type: 'SUBSCRIBE_CIRCLE', circleId }));
    bobSocket.ws.send(JSON.stringify({ type: 'SUBSCRIBE_CIRCLE', circleId }));

    await waitForMessage(aliceSocket.receivedMessages, (m) => m.type === 'SUBSCRIBED');
    await waitForMessage(bobSocket.receivedMessages, (m) => m.type === 'SUBSCRIBED');
    console.log('✔ Alice and Bob subscribed to Alpha Family via WebSocket');

    // Charlie tries to subscribe to Alpha Family -> must be rejected with FORBIDDEN
    charlieSocket.ws.send(JSON.stringify({ type: 'SUBSCRIBE_CIRCLE', circleId }));
    const charlieErr = await waitForMessage(charlieSocket.receivedMessages, (m) => m.type === 'ERROR');
    assert.strictEqual(charlieErr.code, 'FORBIDDEN', 'Unauthorized subscription must receive FORBIDDEN');
    console.log('✔ Privacy Isolation: Charlie rejected from Alpha Family subscription (FORBIDDEN)');

    // Alice sends live GPS update
    const gpsUpdate = {
      type: 'LOCATION_UPDATE',
      circleId,
      latitude: 37.774929,
      longitude: -122.419416,
      accuracy: 4.5,
      speed: 25,
      bearing: 180.0,
      battery: 92,
      activity: 'DRIVING',
      timestamp: Date.now(),
    };
    aliceSocket.ws.send(JSON.stringify(gpsUpdate));

    // Bob must receive Alice's location update in real time
    const bobReceivedLoc = await waitForMessage(
      bobSocket.receivedMessages,
      (m) => m.type === 'LOCATION_UPDATE' && m.memberId === aliceId
    );
    assert.strictEqual(bobReceivedLoc.latitude, 37.774929, 'Bob received wrong latitude');
    assert.strictEqual(bobReceivedLoc.longitude, -122.419416, 'Bob received wrong longitude');
    console.log(`✔ Real-Time Sync: Bob received Alice's live GPS update (${bobReceivedLoc.latitude}, ${bobReceivedLoc.longitude})`);

    // Charlie must NOT have received Alice's location
    const charlieLeaked = charlieSocket.receivedMessages.some((m) => m.type === 'LOCATION_UPDATE');
    assert.strictEqual(charlieLeaked, false, 'Charlie must never receive Alice location');
    console.log('✔ Privacy Isolation: Charlie received 0 unauthorized location updates');

    // 5. Places & Geofencing Real-Time Synchronization
    console.log('\n--- 5. Real-Time Places Synchronization ---');
    const placeRes = await postJson(
      `${BASE_URL}/places`,
      {
        circleId,
        name: 'Safe Home',
        latitude: 37.7749,
        longitude: -122.4194,
        radius: 150,
        address: 'Market St, San Francisco, CA',
        type: 'HOME',
      },
      aliceToken
    );
    assert.strictEqual(placeRes.status, 201, 'Place creation failed');

    // Bob receives PLACE_UPDATED over WebSocket
    const bobPlaceUpdate = await waitForMessage(
      bobSocket.receivedMessages,
      (m) => m.type === 'PLACE_UPDATED' && m.action === 'CREATED'
    );
    assert.strictEqual(bobPlaceUpdate.place.name, 'Safe Home');
    console.log(`✔ Real-Time Place Sync: Bob received PLACE_UPDATED for '${bobPlaceUpdate.place.name}'`);

    // 6. Emergency / SOS Durable Lifecycle & Real-Time Alert
    console.log('\n--- 6. Emergency / SOS Lifecycle ---');
    const sosRes = await postJson(
      `${BASE_URL}/emergency/sos`,
      {
        circleId,
        message: 'Alice needs assistance!',
        latitude: 37.7749,
        longitude: -122.4194,
      },
      aliceToken
    );
    assert.ok(sosRes.status === 200 || sosRes.status === 201, 'SOS creation failed');
    const emergencyId = sosRes.body.id || sosRes.body.data?.emergency?.id;
    const emergencyStatus = sosRes.body.status || sosRes.body.data?.emergency?.status;
    console.log(`✔ Alice created Emergency SOS: ID=${emergencyId}, Status=${emergencyStatus}`);

    // Bob receives EMERGENCY_ALERT over WebSocket
    const bobEmergencyAlert = await waitForMessage(
      bobSocket.receivedMessages,
      (m) => m.type === 'EMERGENCY_ALERT' && (m.emergency?.id === emergencyId || m.emergencyId === emergencyId)
    );
    assert.strictEqual(bobEmergencyAlert.emergency.status, 'ACTIVE');
    console.log('✔ Bob received real-time EMERGENCY_ALERT over WebSocket');

    // Bob acknowledges emergency
    const ackRes = await postJson(`${BASE_URL}/emergency/${emergencyId}/acknowledge`, {}, bobToken);
    assert.strictEqual(ackRes.status, 200, 'Bob emergency acknowledgement failed');

    // Alice receives EMERGENCY_ACKNOWLEDGED
    const aliceAck = await waitForMessage(
      aliceSocket.receivedMessages,
      (m) => m.type === 'EMERGENCY_ALERT' && m.event === 'EMERGENCY_ACKNOWLEDGED'
    );
    assert.strictEqual(aliceAck.acknowledgedBy, bobId);
    console.log('✔ Alice received real-time EMERGENCY_ACKNOWLEDGED by Bob');

    // Alice resolves emergency
    const resolveRes = await postJson(`${BASE_URL}/emergency/${emergencyId}/resolve`, {}, aliceToken);
    assert.strictEqual(resolveRes.status, 200, 'Alice resolve emergency failed');

    const bobResolved = await waitForMessage(
      bobSocket.receivedMessages,
      (m) => m.type === 'EMERGENCY_RESOLVED' && m.emergencyId === emergencyId
    );
    assert.strictEqual(bobResolved.status, 'RESOLVED');
    console.log('✔ Bob received real-time EMERGENCY_RESOLVED notification');

    // 7. Persistent Notifications Sync
    console.log('\n--- 7. Notifications Sync ---');
    const notifsRes = await getJson(`${BASE_URL}/notifications`, bobToken);
    assert.strictEqual(notifsRes.status, 200);
    const notifs = notifsRes.body.notifications || notifsRes.body.data?.notifications || [];
    assert.ok(notifs.length >= 1, 'Bob must have received persistent emergency notification');
    console.log(`✔ Bob has ${notifs.length} persistent notification(s)`);

    // Clean up WebSockets
    aliceSocket.ws.close();
    bobSocket.ws.close();
    charlieSocket.ws.close();

    console.log('\n===========================================================');
    console.log('✅ ALL REAL-TIME MULTI-USER END-TO-END TESTS PASSED!');
    console.log('===========================================================');
  } finally {
    try { wsManager.close(); } catch (_) {}
    try { server.close(); } catch (_) {}
    try { closeDb(); } catch (_) {}
    process.exit(0);
  }
}

runEndToEndVerification().catch((err) => {
  console.error('\n❌ E2E TEST FAILED:', err);
  process.exit(1);
});
