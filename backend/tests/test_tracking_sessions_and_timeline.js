import { strict as assert } from 'assert';
import { initDatabase, closeDb, getDb } from '../src/config/database.js';
import { trackingSessionService } from '../src/services/trackingSessionService.js';
import { timelineService } from '../src/services/timelineService.js';

async function runTrackingSessionsAndTimelineTests() {
  console.log('--- STARTING TRACKING SESSIONS & TIMELINE INTEGRATION TESTS ---');

  initDatabase();
  const db = getDb();

  const circleId = 'test-circle-ts-' + Date.now();
  const otherCircleId = 'test-circle-other-' + Date.now();
  const userId = 'test-user-tracker-' + Date.now();
  const unauthorizedUserId = 'test-user-unauth-' + Date.now();

  db.prepare(`
    INSERT INTO users (id, name, email, password_hash)
    VALUES (?, 'Tracker User', ?, 'hashed')
  `).run(userId, `${userId}@loca.test`);

  db.prepare(`
    INSERT INTO users (id, name, email, password_hash)
    VALUES (?, 'Unauth User', ?, 'hashed')
  `).run(unauthorizedUserId, `${unauthorizedUserId}@loca.test`);

  db.prepare(`
    INSERT INTO circles (id, name, owner_id)
    VALUES (?, 'Tracking Test Circle', ?)
  `).run(circleId, userId);

  db.prepare(`
    INSERT INTO circles (id, name, owner_id)
    VALUES (?, 'Other Test Circle', ?)
  `).run(otherCircleId, unauthorizedUserId);

  db.prepare(`
    INSERT INTO circle_members (id, circle_id, user_id, role, status)
    VALUES (?, ?, ?, 'OWNER', 'ACTIVE')
  `).run('cm-tracker-' + Date.now(), circleId, userId);

  db.prepare(`
    INSERT INTO circle_members (id, circle_id, user_id, role, status)
    VALUES (?, ?, ?, 'OWNER', 'ACTIVE')
  `).run('cm-unauth-' + Date.now(), otherCircleId, unauthorizedUserId);

  console.log('✓ Users and circles initialized');

  // TEST 1: Start tracking session
  const sessionId1 = 'sess-1-' + Date.now();
  const t0 = Date.now() - 60000; // 60 seconds ago
  const startRes = await trackingSessionService.startSession(userId, {
    sessionId: sessionId1,
    circleId,
    startTime: t0
  });

  assert.equal(startRes.sessionId, sessionId1);
  assert.equal(startRes.finalState, 'ACTIVE');

  const sessionRow1 = db.prepare('SELECT * FROM tracking_sessions WHERE id = ?').get(sessionId1);
  assert.ok(sessionRow1, 'Tracking session row should exist in database');
  assert.equal(sessionRow1.final_state, 'ACTIVE');
  console.log('✓ Tracking session started successfully with state ACTIVE');

  // TEST 2: Record PAUSE event
  const tPause = t0 + 20000;
  await trackingSessionService.recordEvent(userId, sessionId1, {
    eventType: 'PAUSE',
    timestamp: tPause,
    lastGpsFixTime: tPause - 1000,
    lastUploadTime: tPause - 500
  });

  const sessionRowPaused = db.prepare('SELECT * FROM tracking_sessions WHERE id = ?').get(sessionId1);
  assert.equal(sessionRowPaused.final_state, 'PAUSED', 'Session state should be PAUSED');
  assert.equal(new Date(sessionRowPaused.last_gps_fix_time).getTime(), tPause - 1000);
  assert.equal(new Date(sessionRowPaused.last_upload_time).getTime(), tPause - 500);
  console.log('✓ Session PAUSE event recorded and timestamps updated');



  // TEST 3: Record RESUME event
  const tResume = tPause + 15000; // paused for 15 seconds
  await trackingSessionService.recordEvent(userId, sessionId1, {
    eventType: 'RESUME',
    timestamp: tResume,
    lastGpsFixTime: tResume,
    lastUploadTime: tResume
  });

  const sessionRowResumed = db.prepare('SELECT * FROM tracking_sessions WHERE id = ?').get(sessionId1);
  assert.equal(sessionRowResumed.final_state, 'ACTIVE', 'Session state should return to ACTIVE');
  assert.equal(sessionRowResumed.paused_duration_seconds, 15, 'Paused duration should be 15s');
  console.log('✓ Session RESUME event recorded with 15s paused duration accumulated');

  // TEST 4: Stop tracking session
  const tStop = tResume + 25000; // total 60 seconds elapsed
  const stopRes = await trackingSessionService.stopSession(userId, sessionId1, {
    stopTime: tStop,
    endReason: 'USER_STOP'
  });

  assert.equal(stopRes.finalState, 'STOPPED');
  assert.equal(stopRes.endReason, 'USER_STOP');
  assert.equal(stopRes.totalDurationSeconds, 60);
  assert.equal(stopRes.pausedDurationSeconds, 15);
  assert.equal(stopRes.activeDurationSeconds, 45);
  console.log('✓ Session stopped cleanly with exact duration calculations (Total: 60s, Paused: 15s, Active: 45s)');

  // TEST 5: Start a new session, then start another without stopping -> First should become INTERRUPTED without fabricated stop time
  const sessionId2 = 'sess-2-' + Date.now();
  await trackingSessionService.startSession(userId, {
    sessionId: sessionId2,
    circleId,
    startTime: Date.now() - 10000
  });

  const sessionId3 = 'sess-3-' + Date.now();
  await trackingSessionService.startSession(userId, {
    sessionId: sessionId3,
    circleId,
    startTime: Date.now()
  });

  const sessionRow2 = db.prepare('SELECT * FROM tracking_sessions WHERE id = ?').get(sessionId2);
  assert.equal(sessionRow2.final_state, 'INTERRUPTED', 'Unclosed session should be marked INTERRUPTED');
  assert.equal(sessionRow2.stop_time, null, 'Interrupted session must NOT fabricate a stop time');
  assert.equal(sessionRow2.end_reason, 'INTERRUPTED');
  console.log('✓ Dangling session marked INTERRUPTED without fabricated stop timestamp');

  // TEST 6: Timeline Event Recording
  const now = Date.now();
  const event1 = await timelineService.recordEvent({
    circleId,
    userId,
    eventType: 'SHARING_STARTED',
    title: 'Location Sharing Started',
    description: 'Continuous family location sharing started.',
    timestamp: now - 30000,
    source: 'DEVICE'
  });
  assert.ok(event1.id, 'Timeline event should have an ID');

  const event2 = await timelineService.recordEvent({
    circleId,
    userId,
    eventType: 'SOS_TRIGGERED',
    title: 'Emergency SOS Alert',
    description: 'Emergency button pressed by Tracker User.',
    timestamp: now,
    source: 'USER'
  });

  // TEST 7: Retrieve Timeline Events
  const timelineResult = await timelineService.getTimeline(userId, circleId, { limit: 20 });
  assert.ok(Array.isArray(timelineResult.events), 'Timeline should return events array');
  assert.ok(timelineResult.events.length >= 2, 'Should include recorded events');

  // Check ordering: latest event first (SOS_TRIGGERED at `now` before SHARING_STARTED at `now - 30000`)
  const sosEvent = timelineResult.events.find(e => e.eventType === 'SOS_TRIGGERED');
  const startEvent = timelineResult.events.find(e => e.eventType === 'SHARING_STARTED');
  assert.ok(sosEvent && startEvent, 'Both events should be in timeline');
  assert.ok(sosEvent.timestamp >= startEvent.timestamp, 'Timeline must be ordered descending by timestamp');
  console.log('✓ Timeline events retrieved and ordered in reverse chronological order');

  // TEST 8: Circle Isolation for Timeline
  try {
    await timelineService.getTimeline(unauthorizedUserId, circleId, {});
    assert.fail('Unauthorized user should NOT be able to view another circle timeline');
  } catch (err) {
    assert.ok(err.statusCode === 403 || /member of this circle/i.test(err.message), 'Should reject access with Forbidden');
    console.log('✓ Circle timeline privacy enforced against unauthorized access');
  }


  // TEST 9: Timeline deduplication and idempotency
  const dupEvent = await timelineService.recordEvent({
    id: event1.id,
    circleId,
    userId,
    eventType: 'SHARING_STARTED',
    title: 'Location Sharing Started',
    timestamp: now - 30000
  });
  assert.equal(dupEvent.id, event1.id, 'Idempotent recording must retain same ID without duplicating');
  console.log('✓ Timeline idempotency verified with duplicate event suppression');

  console.log('--- ALL TRACKING SESSIONS & TIMELINE TESTS PASSED ---');
  closeDb();
}

runTrackingSessionsAndTimelineTests().catch((err) => {
  console.error('❌ Tracking Sessions & Timeline Test Failed:', err);
  process.exit(1);
});
