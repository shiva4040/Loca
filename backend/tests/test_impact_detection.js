import assert from 'assert';
import path from 'path';
import fs from 'fs';
import { fileURLToPath } from 'url';
import { initDatabase, closeDb, getDb } from '../src/config/database.js';
import { impactService } from '../src/services/impactService.js';
import { authService } from '../src/services/authService.js';
import { circleService } from '../src/services/circleService.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

async function runImpactTests() {
  console.log('\n======================================================');
  console.log('>>> RUNNING SUITE: IMPACT, DROP, CRASH & DAMAGE DETECTION <<<');
  console.log('======================================================\n');

  // Set test database path
  const testDbDir = path.resolve(__dirname, '../data');
  if (!fs.existsSync(testDbDir)) {
    fs.mkdirSync(testDbDir, { recursive: true });
  }

  process.env.DATABASE_PATH = path.resolve(testDbDir, 'test_loca_impact.db');
  if (fs.existsSync(process.env.DATABASE_PATH)) {
    fs.unlinkSync(process.env.DATABASE_PATH);
  }

  initDatabase();
  const db = getDb();

  // Setup test users and circle
  const ts = Date.now();
  const user1 = await authService.register({
    name: 'Alice ImpactTester',
    email: `alice.impact.${ts}@example.com`,
    password: 'Password123!',
  });

  const user2 = await authService.register({
    name: 'Bob ImpactMember',
    email: `bob.impact.${ts}@example.com`,
    password: 'Password123!',
  });

  const stranger = await authService.register({
    name: 'Eve Stranger',
    email: `eve.stranger.${ts}@example.com`,
    password: 'Password123!',
  });

  const circle = await circleService.createCircle(user1.user.id, {
    name: 'Safety Research Circle',
  });

  const memberId = 'cm-' + Date.now();
  db.prepare(`
    INSERT INTO circle_members (id, circle_id, user_id, role, status)
    VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')
  `).run(memberId, circle.id, user2.user.id);

  console.log('✔ Test fixtures initialized (Alice, Bob, Circle).');

  // Test 1: Reject unauthorized stranger
  try {
    await impactService.recordImpactEvent(stranger.user.id, {
      circleId: circle.id,
      eventType: 'POSSIBLE_PHONE_DROP',
      confidenceScore: 0.85,
    });
    assert.fail('Should have rejected stranger not in circle');
  } catch (err) {
    assert.strictEqual(err.statusCode, 403, 'Expected 403 Forbidden for non-member');
    console.log('✔ Phase 14.1: Blocked impact recording from non-circle member');
  }

  // Test 2: Reject invalid event type
  try {
    await impactService.recordImpactEvent(user1.user.id, {
      circleId: circle.id,
      eventType: 'ALIEN_ATTACK',
      confidenceScore: 0.9,
    });
    assert.fail('Should have rejected invalid event type');
  } catch (err) {
    assert.strictEqual(err.statusCode, 400, 'Expected 400 Bad Request');
    console.log('✔ Phase 14.2: Enforced strict event taxonomy');
  }

  // Test 3: Record Phone Drop (no emergency escalation)
  const dropEventId = 'drop-evt-' + Date.now();
  const dropRecord = await impactService.recordImpactEvent(user1.user.id, {
    id: dropEventId,
    circleId: circle.id,
    eventType: 'POSSIBLE_PHONE_DROP',
    confidenceScore: 0.82,
    confidenceKind: 'HEURISTIC',
    severity: 'LOW',
    latitude: 12.9716,
    longitude: 77.5946,
    accuracy: 8.5,
    evidenceSummary: {
      peakG: 4.2,
      freeFallDurationMs: 380,
      impactDurationMs: 45,
      postEventStationary: true,
      reason: 'Free-fall condition detected followed by sharp impact and stationary rest.',
    },
  });

  assert.strictEqual(dropRecord.id, dropEventId);
  assert.strictEqual(dropRecord.eventType, 'POSSIBLE_PHONE_DROP');
  assert.strictEqual(dropRecord.escalationStatus, 'NONE', 'Phone drop must not escalate to emergency SOS');
  assert.strictEqual(dropRecord.userResponse, 'PENDING');
  console.log('✔ Phase 14.3: Recorded POSSIBLE_PHONE_DROP with evidence and NO automatic SOS');

  // Test 4: Idempotent duplicate check
  const duplicateDrop = await impactService.recordImpactEvent(user1.user.id, {
    id: dropEventId,
    circleId: circle.id,
    eventType: 'POSSIBLE_PHONE_DROP',
    confidenceScore: 0.82,
  });
  assert.strictEqual(duplicateDrop.isExisting, true);
  assert.strictEqual(duplicateDrop.id, dropEventId);
  console.log('✔ Phase 14.4: Enforced event ID idempotency');

  // Test 5: User responds "No Damage"
  const responded = await impactService.respondToImpactEvent(user1.user.id, dropEventId, {
    response: 'NO_DAMAGE',
  });
  assert.strictEqual(responded.userResponse, 'NO_DAMAGE');
  assert.strictEqual(responded.escalationStatus, 'CANCELLED');
  console.log('✔ Phase 14.5: User confirmed NO_DAMAGE without false alarm');

  // Test 6: Possible Vehicle Collision with high confidence triggers COUNTDOWN
  const crashRecord = await impactService.recordImpactEvent(user1.user.id, {
    circleId: circle.id,
    eventType: 'POSSIBLE_VEHICLE_COLLISION',
    confidenceScore: 0.88,
    confidenceKind: 'HEURISTIC',
    severity: 'HIGH',
    latitude: 12.9800,
    longitude: 77.6000,
    accuracy: 6.0,
    evidenceSummary: {
      peakG: 6.5,
      speedDeltaKmh: -38.0,
      postRotationRadSec: 3.8,
      tripActive: true,
      reason: 'Sudden high deceleration matching running trip trajectory and rotational impulse.',
    },
  });
  assert.strictEqual(crashRecord.eventType, 'POSSIBLE_VEHICLE_COLLISION');
  assert.strictEqual(crashRecord.escalationStatus, 'COUNTDOWN', 'High-confidence vehicle collision starts safety countdown');
  console.log('✔ Phase 14.6: High-confidence vehicle collision initiated safety countdown');

  // Test 7: User reports damage to device
  const damageReport = await impactService.respondToImpactEvent(user1.user.id, dropEventId, {
    response: 'PHONE_DAMAGED',
  });
  assert.strictEqual(damageReport.eventType, 'POSSIBLE_DEVICE_DAMAGE', 'Updated to device damage based on user report');
  console.log('✔ Phase 14.7: User damage report verified without unsubstantiated sensor claims');

  // Test 8: Query history
  const history = await impactService.getImpactEvents(user2.user.id, {
    circleId: circle.id,
  });
  assert.strictEqual(history.count >= 2, true);
  console.log(`✔ Phase 14.8: Retrieved circle impact history (${history.count} events)`);

  closeDb();

  // Cleanup test db
  if (fs.existsSync(process.env.DATABASE_PATH)) {
    fs.unlinkSync(process.env.DATABASE_PATH);
  }

  console.log('\n======================================================');
  console.log('✅ ALL IMPACT & DAMAGE DETECTION TESTS PASSED!');
  console.log('======================================================\n');
}

runImpactTests().catch((err) => {
  console.error('\n❌ IMPACT TEST SUITE FAILED:', err);
  process.exit(1);
});
