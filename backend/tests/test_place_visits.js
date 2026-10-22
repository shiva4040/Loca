import { strict as assert } from 'assert';
import http from 'http';
import { createApp } from '../src/app.js';
import { initDatabase, closeDb, getDb } from '../src/config/database.js';
import { geofenceService } from '../src/services/geofenceService.js';
import { signAccessToken } from '../src/utils/jwt.js';

async function runPlaceVisitsTests() {
  console.log('--- STARTING PLACE VISITS & DURATION INTEGRATION TESTS ---');

  initDatabase();
  const db = getDb();

  // Create isolated circle and members
  const circleId = 'test-circle-visits-' + Date.now();
  const ownerId = 'test-user-owner-' + Date.now();
  const memberId = 'test-user-member-' + Date.now();

  db.prepare(`
    INSERT INTO users (id, name, email, password_hash)
    VALUES (?, 'Owner User', ?, 'hashed')
  `).run(ownerId, `${ownerId}@loca.test`);

  db.prepare(`
    INSERT INTO users (id, name, email, password_hash)
    VALUES (?, 'Member User', ?, 'hashed')
  `).run(memberId, `${memberId}@loca.test`);

  db.prepare(`
    INSERT INTO circles (id, name, owner_id)
    VALUES (?, 'Visits Test Circle', ?)
  `).run(circleId, ownerId);

  db.prepare(`
    INSERT INTO circle_members (id, circle_id, user_id, role, status)
    VALUES (?, ?, ?, 'OWNER', 'ACTIVE')
  `).run('cm-owner-' + Date.now(), circleId, ownerId);

  db.prepare(`
    INSERT INTO circle_members (id, circle_id, user_id, role, status)
    VALUES (?, ?, ?, 'MEMBER', 'ACTIVE')
  `).run('cm-member-' + Date.now(), circleId, memberId);

  // Create Place (e.g. Home)
  const placeId = 'place-home-' + Date.now();
  db.prepare(`
    INSERT INTO places (id, circle_id, created_by, name, latitude, longitude, radius, type)
    VALUES (?, ?, ?, 'Home', 12.9716, 77.5946, 100.0, 'HOME')
  `).run(placeId, circleId, ownerId);

  // Setup Geofence for this place
  await geofenceService.createOrUpdateGeofence(ownerId, {
    placeId,
    circleId,
    radius: 100.0,
    enabled: 1
  });

  console.log('✓ Circle, place, and geofence initialized');

  // 1. Initial point far away (OUTSIDE) -> establish baseline
  const outsidePoint = {
    latitude: 13.0500,
    longitude: 77.5946,
    accuracy: 10.0,
    timestamp: new Date(Date.now() - 3600000).toISOString()
  };
  await geofenceService.evaluateLocation(memberId, circleId, outsidePoint);

  // Verify no active visits yet
  let visits = await geofenceService.getPlaceVisits(ownerId, circleId, { placeId, memberId });
  assert.equal(visits.visits.length, 0, 'No visits should exist before entering');
  console.log('✓ No visits created while outside');

  // 2. Member arrives at Home (PLACE_ENTER)
  const arrivalTime = new Date(Date.now() - 1800000).toISOString(); // 30 minutes ago
  const enterPoint = {
    latitude: 12.9716,
    longitude: 77.5946,
    accuracy: 8.0,
    timestamp: arrivalTime
  };
  const enterEvents = await geofenceService.evaluateLocation(memberId, circleId, enterPoint);
  assert.equal(enterEvents.length, 1, 'Should generate 1 enter event');
  assert.equal(enterEvents[0].eventType, 'PLACE_ENTER');

  // Verify ACTIVE visit created
  visits = await geofenceService.getPlaceVisits(ownerId, circleId, { placeId, memberId });
  assert.equal(visits.visits.length, 1, 'Should record 1 visit');
  assert.equal(visits.visits[0].visitStatus, 'ACTIVE', 'Visit should be ACTIVE');
  assert.equal(visits.visits[0].arrivalAt, arrivalTime);
  assert.equal(visits.visits[0].departureAt, null);
  console.log('✓ ACTIVE place visit created upon PLACE_ENTER');

  // 3. Repeated point inside should NOT create duplicate active visit
  const stayPoint = {
    latitude: 12.97162,
    longitude: 77.59458,
    accuracy: 12.0,
    timestamp: new Date(Date.now() - 900000).toISOString()
  };
  const stayEvents = await geofenceService.evaluateLocation(memberId, circleId, stayPoint);
  assert.equal(stayEvents.length, 0, 'No new transition event for repeated inside points');

  visits = await geofenceService.getPlaceVisits(ownerId, circleId, { placeId, memberId });
  assert.equal(visits.visits.length, 1, 'Still only 1 active visit');
  console.log('✓ No duplicate visit created while lingering inside place');

  // 4. Member leaves Home (PLACE_EXIT)
  const departureTime = new Date(Date.now() - 60000).toISOString(); // 1 minute ago
  const exitPoint = {
    latitude: 13.0100,
    longitude: 77.5946,
    accuracy: 10.0,
    timestamp: departureTime
  };
  const exitEvents = await geofenceService.evaluateLocation(memberId, circleId, exitPoint);
  assert.equal(exitEvents.length, 1, 'Should generate 1 exit event');
  assert.equal(exitEvents[0].eventType, 'PLACE_EXIT');

  // Verify COMPLETED visit with duration
  visits = await geofenceService.getPlaceVisits(ownerId, circleId, { placeId, memberId });
  assert.equal(visits.visits.length, 1);
  const completedVisit = visits.visits[0];
  assert.equal(completedVisit.visitStatus, 'COMPLETED');
  assert.equal(completedVisit.departureAt, departureTime);
  assert(completedVisit.durationSeconds > 0, `Duration seconds should be > 0, got ${completedVisit.durationSeconds}`);
  console.log(`✓ COMPLETED visit with duration ${completedVisit.durationSeconds}s verified`);

  // 5. Cross-circle security test
  const unauthorizedUser = 'test-unauthorized-' + Date.now();
  db.prepare(`
    INSERT INTO users (id, name, email, password_hash)
    VALUES (?, 'Unauthorized User', ?, 'hashed')
  `).run(unauthorizedUser, `${unauthorizedUser}@loca.test`);

  await assert.rejects(
    async () => {
      await geofenceService.getPlaceVisits(unauthorizedUser, circleId);
    },
    /Forbidden|not a member/i,
    'Unauthorized member must be rejected'
  );
  console.log('✓ Unauthorized circle visit inspection blocked (403)');

  console.log('====================================================');
  console.log('✅ ALL PLACE VISITS & DURATION TESTS PASSED!');
  console.log('====================================================');
  closeDb();
}

runPlaceVisitsTests().catch((err) => {
  console.error('Test failed:', err);
  process.exit(1);
});
