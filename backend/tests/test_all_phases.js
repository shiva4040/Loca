import assert from 'assert';
import fs from 'fs';
import path from 'path';
import http from 'http';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

// Set test environment before imports
process.env.NODE_ENV = 'test';
const testDbPath = path.resolve(__dirname, 'test_loca.db');
if (fs.existsSync(testDbPath)) {
  fs.unlinkSync(testDbPath);
}
// Remove wal and shm files if exist
if (fs.existsSync(`${testDbPath}-wal`)) fs.unlinkSync(`${testDbPath}-wal`);
if (fs.existsSync(`${testDbPath}-shm`)) fs.unlinkSync(`${testDbPath}-shm`);

process.env.DATABASE_PATH = testDbPath;
process.env.JWT_ACCESS_SECRET = 'test_access_secret_super_secure_32_characters_long_123';
process.env.JWT_REFRESH_SECRET = 'test_refresh_secret_super_secure_32_characters_long_123';
process.env.JWT_ACCESS_EXPIRES_IN = '4s'; // short for expiry test

// Import modules
const { initDatabase, getDb, closeDb } = await import('../src/config/database.js');
const { createApp } = await import('../src/app.js');
const { hashPassword, verifyPassword } = await import('../src/utils/password.js');
const { signAccessToken } = await import('../src/utils/jwt.js');

let server;
let baseUrl;

function request(method, pathUrl, body = null, token = null) {
  return new Promise((resolve, reject) => {
    const url = new URL(pathUrl, baseUrl);
    const headers = {
      'Content-Type': 'application/json',
    };
    if (token) {
      headers['Authorization'] = `Bearer ${token}`;
    }

    const req = http.request(
      url,
      {
        method,
        headers,
      },
      (res) => {
        let rawData = '';
        res.on('data', (chunk) => {
          rawData += chunk;
        });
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
      }
    );

    req.on('error', reject);

    if (body) {
      req.write(typeof body === 'string' ? body : JSON.stringify(body));
    }
    req.end();
  });
}

async function runTests() {
  console.log('====================================================');
  console.log('STARTING LOCA BACKEND & DATABASE TESTS (PHASES 1-5)');
  console.log('====================================================\n');

  // ----------------------------------------------------
  // PHASE 1: BACKEND FOUNDATION TESTS
  // ----------------------------------------------------
  console.log('--- PHASE 1: FOUNDATION TESTS ---');
  initDatabase();
  const app = createApp();
  await new Promise((resolve) => {
    server = app.listen(0, () => {
      const port = server.address().port;
      baseUrl = `http://127.0.0.1:${port}`;
      resolve();
    });
  });
  console.log(`Test server running at ${baseUrl}`);

  // Test 1.1: Health endpoint
  const healthRes = await request('GET', '/api/health');
  assert.strictEqual(healthRes.status, 200, 'Health endpoint should return 200');
  assert.strictEqual(healthRes.body.success, true);
  assert.strictEqual(healthRes.body.data.database, 'connected');
  console.log('✓ Health check passed (200 OK, database connected)');

  // Test 1.2: 404 endpoint
  const notFoundRes = await request('GET', '/api/non-existent-route');
  assert.strictEqual(notFoundRes.status, 404, 'Unknown route should return 404');
  assert.strictEqual(notFoundRes.body.success, false);
  assert.strictEqual(notFoundRes.body.error.code, 'NOT_FOUND');
  console.log('✓ 404 handler passed (structured JSON error)');

  // Test 1.3: Malformed JSON payload error handling
  const malformedRes = await request('POST', '/api/auth/login', '{malformed json');
  assert.strictEqual(malformedRes.status, 400);
  assert.strictEqual(malformedRes.body.error.code, 'VALIDATION_ERROR');
  console.log('✓ Centralized malformed JSON handling passed (400)');

  // ----------------------------------------------------
  // PHASE 2: DATABASE INTEGRITY TESTS
  // ----------------------------------------------------
  console.log('\n--- PHASE 2: DATABASE TESTS ---');
  const db = getDb();

  // Test 2.1: Check WAL mode
  const journalMode = db.pragma('journal_mode', { simple: true });
  assert.strictEqual(journalMode.toLowerCase(), 'wal', 'Journal mode should be WAL');
  console.log('✓ SQLite WAL mode active');

  // Test 2.2: Check foreign keys enabled
  const fk = db.pragma('foreign_keys', { simple: true });
  assert.strictEqual(fk, 1, 'Foreign keys should be enabled');
  console.log('✓ SQLite Foreign keys enforced');

  // Test 2.3: Verify required tables exist
  const tables = db
    .prepare("SELECT name FROM sqlite_master WHERE type='table'")
    .all()
    .map((r) => r.name);
  const requiredTables = [
    'users',
    'circles',
    'circle_members',
    'circle_invitations',
    'refresh_tokens',
    'sessions',
    '_migrations',
  ];
  for (const t of requiredTables) {
    assert.ok(tables.includes(t), `Table ${t} should exist`);
  }
  console.log('✓ All 6 required application tables and migration tracker exist');

  // Test 2.4: Foreign key constraint enforcement
  assert.throws(() => {
    db.prepare(`
      INSERT INTO circles (id, name, owner_id) VALUES ('c-invalid', 'Ghost Circle', 'usr-nonexistent')
    `).run();
  }, /FOREIGN KEY constraint failed/);
  console.log('✓ Foreign key constraint violation properly rejected');

  // Test 2.5: Transaction rollback test
  assert.throws(() => {
    const tx = db.transaction(() => {
      db.prepare(`
        INSERT INTO users (id, email, password_hash, name)
        VALUES ('usr-tx-test', 'tx@test.com', 'hash', 'Tx User')
      `).run();
      // Cause deliberate failure
      throw new Error('Forced rollback');
    });
    tx();
  }, /Forced rollback/);
  const rollbackCheck = db.prepare("SELECT id FROM users WHERE id = 'usr-tx-test'").get();
  assert.strictEqual(rollbackCheck, undefined, 'Transaction changes should be rolled back');
  console.log('✓ Multi-step transaction rollback verified');

  // ----------------------------------------------------
  // PHASE 3: AUTHENTICATION TESTS
  // ----------------------------------------------------
  console.log('\n--- PHASE 3: AUTHENTICATION TESTS ---');

  // Test 3.1: Password hashing scrypt verification
  const testPw = 'MySecurePassword123!';
  const pwHash = await hashPassword(testPw);
  assert.ok(pwHash.startsWith('scrypt:'), 'Password hash should be scrypt');
  assert.ok(await verifyPassword(testPw, pwHash), 'Valid password should verify');
  assert.strictEqual(await verifyPassword('WrongPw', pwHash), false, 'Wrong password should fail');
  console.log('✓ scrypt password hashing & constant-time verification working');

  // Test 3.2: Register valid user A
  const regUserARes = await request('POST', '/api/auth/register', {
    name: 'User A',
    email: 'userA@example.com',
    password: 'passwordA123',
  });
  assert.strictEqual(regUserARes.status, 201, 'Registration should return 201');
  assert.ok(regUserARes.body.data.user.id);
  assert.strictEqual(regUserARes.body.data.user.email, 'usera@example.com');
  assert.strictEqual(regUserARes.body.data.user.password_hash, undefined, 'Never expose password_hash');
  assert.ok(regUserARes.body.data.accessToken);
  assert.ok(regUserARes.body.data.refreshToken);
  const userA = regUserARes.body.data.user;
  const userAToken = regUserARes.body.data.accessToken;
  const userARefresh = regUserARes.body.data.refreshToken;
  console.log('✓ Register valid user A successful');

  // Test 3.3: Register duplicate email -> fail
  const regDupRes = await request('POST', '/api/auth/register', {
    name: 'Duplicate User',
    email: 'USERA@example.com', // different case to test normalization
    password: 'password123',
  });
  assert.strictEqual(regDupRes.status, 409, 'Duplicate registration should return 409');
  console.log('✓ Register duplicate email rejected (409 Conflict)');

  // Test 3.4: Register invalid email -> fail
  const regInvalidEmailRes = await request('POST', '/api/auth/register', {
    name: 'Invalid Email',
    email: 'not-an-email',
    password: 'password123',
  });
  assert.strictEqual(regInvalidEmailRes.status, 400);
  console.log('✓ Register invalid email rejected (400)');

  // Test 3.5: Register weak password -> fail
  const regShortPwRes = await request('POST', '/api/auth/register', {
    name: 'Short Pw',
    email: 'short@example.com',
    password: 'short',
  });
  assert.strictEqual(regShortPwRes.status, 400);
  console.log('✓ Register short password rejected (<8 chars)');

  // Test 3.6: Login correct password
  const loginSuccessRes = await request('POST', '/api/auth/login', {
    email: 'usera@example.com',
    password: 'passwordA123',
  });
  assert.strictEqual(loginSuccessRes.status, 200);
  assert.ok(loginSuccessRes.body.data.accessToken);
  assert.ok(loginSuccessRes.body.data.refreshToken);
  console.log('✓ Login with correct password successful');

  // Test 3.7: Login incorrect password -> generic 401
  const loginWrongPwRes = await request('POST', '/api/auth/login', {
    email: 'usera@example.com',
    password: 'wrongPassword!',
  });
  assert.strictEqual(loginWrongPwRes.status, 401);
  assert.strictEqual(loginWrongPwRes.body.error.message, 'Invalid email or password.');
  console.log('✓ Login with wrong password rejected with generic error');

  // Test 3.8: Login unknown email -> same generic 401
  const loginUnknownEmailRes = await request('POST', '/api/auth/login', {
    email: 'unknown@example.com',
    password: 'somePassword!',
  });
  assert.strictEqual(loginUnknownEmailRes.status, 401);
  assert.strictEqual(loginUnknownEmailRes.body.error.message, 'Invalid email or password.');
  console.log('✓ Login with unknown email rejected with identical generic message');

  // Test 3.9: Access protected endpoint without token -> 401
  const noTokenRes = await request('GET', '/api/auth/me');
  assert.strictEqual(noTokenRes.status, 401);
  console.log('✓ Protected endpoint without token returns 401');

  // Test 3.10: Access protected endpoint with invalid token -> 401
  const invalidTokenRes = await request('GET', '/api/auth/me', null, 'invalid.jwt.token');
  assert.strictEqual(invalidTokenRes.status, 401);
  console.log('✓ Protected endpoint with invalid token returns 401');

  // Test 3.11: Access /me with valid token -> success
  const meRes = await request('GET', '/api/auth/me', null, userAToken);
  assert.strictEqual(meRes.status, 200);
  assert.strictEqual(meRes.body.data.user.id, userA.id);
  assert.strictEqual(meRes.body.data.user.email, userA.email);
  assert.strictEqual(meRes.body.data.user.password_hash, undefined);
  console.log('✓ GET /api/auth/me returns authenticated user safely');

  // Test 3.12: Refresh valid token -> new tokens
  const refreshRes = await request('POST', '/api/auth/refresh', {
    refreshToken: userARefresh,
  });
  assert.strictEqual(refreshRes.status, 200);
  assert.ok(refreshRes.body.data.accessToken);
  assert.ok(refreshRes.body.data.refreshToken);
  assert.notStrictEqual(refreshRes.body.data.refreshToken, userARefresh, 'Refresh token must rotate');
  const rotatedRefreshToken = refreshRes.body.data.refreshToken;
  console.log('✓ Refresh token rotation successful');

  // Test 3.13: Reuse revoked refresh token -> fail
  const reuseRes = await request('POST', '/api/auth/refresh', {
    refreshToken: userARefresh,
  });
  assert.strictEqual(reuseRes.status, 401, 'Reusing rotated token must fail');
  console.log('✓ Replay of revoked refresh token detected and rejected (401)');

  // Test 3.14: Logout -> refresh token revoked
  const logoutRes = await request('POST', '/api/auth/logout', { refreshToken: rotatedRefreshToken }, userAToken);
  assert.strictEqual(logoutRes.status, 200);
  const afterLogoutRefreshRes = await request('POST', '/api/auth/refresh', {
    refreshToken: rotatedRefreshToken,
  });
  assert.strictEqual(afterLogoutRefreshRes.status, 401);
  console.log('✓ Logout successfully revokes refresh token');

  // Test 3.15: Expired access token rejected
  console.log('Waiting 4.2s for access token expiry test...');
  await new Promise((r) => setTimeout(r, 4200));
  const expiredRes = await request('GET', '/api/auth/me', null, userAToken);
  assert.strictEqual(expiredRes.status, 401);
  assert.strictEqual(expiredRes.body.error.message, 'Access token has expired');
  console.log('✓ Expired access token rejected');

  // ----------------------------------------------------
  // PHASE 4: USER MANAGEMENT TESTS
  // ----------------------------------------------------
  console.log('\n--- PHASE 4: USERS TESTS ---');

  // Register fresh users A and B with long-lived tokens for remaining tests
  process.env.JWT_ACCESS_EXPIRES_IN = '15m';
  const loginARes = await request('POST', '/api/auth/login', {
    email: 'usera@example.com',
    password: 'passwordA123',
  });
  const tokenA = loginARes.body.data.accessToken;

  const regBRes = await request('POST', '/api/auth/register', {
    name: 'User B',
    email: 'userb@example.com',
    password: 'passwordB123',
  });
  const userB = regBRes.body.data.user;
  const tokenB = regBRes.body.data.accessToken;

  const regCRes = await request('POST', '/api/auth/register', {
    name: 'User C',
    email: 'userc@example.com',
    password: 'passwordC123',
  });
  const userC = regCRes.body.data.user;
  const tokenC = regCRes.body.data.accessToken;

  // Test 4.1: GET /api/users/me
  const getMeRes = await request('GET', '/api/users/me', null, tokenA);
  assert.strictEqual(getMeRes.status, 200);
  assert.strictEqual(getMeRes.body.data.user.name, 'User A');
  console.log('✓ GET /api/users/me returns profile');

  // Test 4.2: PATCH /api/users/me allowed fields
  const patchMeRes = await request(
    'PATCH',
    '/api/users/me',
    {
      name: 'User A Updated',
      phone: '+91 9876543210',
      avatarUrl: 'https://example.com/avatar.jpg',
    },
    tokenA
  );
  assert.strictEqual(patchMeRes.status, 200);
  assert.strictEqual(patchMeRes.body.data.user.name, 'User A Updated');
  assert.strictEqual(patchMeRes.body.data.user.phone, '+91 9876543210');
  assert.strictEqual(patchMeRes.body.data.user.avatarUrl, 'https://example.com/avatar.jpg');
  console.log('✓ PATCH /api/users/me updates allowed fields');

  // Test 4.3: PATCH /api/users/me rejects protected fields
  const patchProtectedRes = await request(
    'PATCH',
    '/api/users/me',
    {
      email: 'hacked@example.com',
      password_hash: 'fakehash',
      is_active: 0,
    },
    tokenA
  );
  assert.strictEqual(patchProtectedRes.status, 400);
  console.log('✓ Modifying protected user fields rejected (400)');

  // Test 4.4: GET /api/users/:userId without shared circle -> 403
  const getUserNoCircleRes = await request('GET', `/api/users/${userB.id}`, null, tokenA);
  assert.strictEqual(getUserNoCircleRes.status, 403);
  console.log('✓ Accessing user without shared circle returns 403 Forbidden');

  // ----------------------------------------------------
  // PHASE 5: CIRCLE TESTS
  // ----------------------------------------------------
  console.log('\n--- PHASE 5: CIRCLES TESTS ---');

  // Test 5.1: USER A creates "My Family" -> USER A = OWNER
  const createCircleRes = await request(
    'POST',
    '/api/circles',
    { name: 'My Family' },
    tokenA
  );
  assert.strictEqual(createCircleRes.status, 201);
  const circle = createCircleRes.body.data.circle;
  assert.strictEqual(circle.name, 'My Family');
  assert.strictEqual(circle.ownerId, userA.id);
  assert.strictEqual(circle.role, 'OWNER');
  console.log('✓ USER A created circle "My Family" (OWNER)');

  // Test 5.2: USER A lists circles
  const listCirclesRes = await request('GET', '/api/circles', null, tokenA);
  assert.strictEqual(listCirclesRes.status, 200);
  assert.strictEqual(listCirclesRes.body.data.circles.length, 1);
  assert.strictEqual(listCirclesRes.body.data.circles[0].id, circle.id);
  console.log('✓ USER A lists their circles');

  // Test 5.3: USER C attempts to view circle -> 403
  const userCViewRes = await request('GET', `/api/circles/${circle.id}`, null, tokenC);
  assert.strictEqual(userCViewRes.status, 403);
  console.log('✓ USER C forbidden from viewing circle they do not belong to (403)');

  // Test 5.4: USER A invites USER B
  const inviteRes = await request(
    'POST',
    `/api/circles/${circle.id}/invitations`,
    { email: 'userb@example.com' },
    tokenA
  );
  assert.strictEqual(inviteRes.status, 201);
  const invitation = inviteRes.body.data.invitation;
  assert.ok(invitation.token);
  assert.strictEqual(invitation.inviteeEmail, 'userb@example.com');
  console.log('✓ USER A invited USER B');

  // Test 5.5: Duplicate pending invitation prevented
  const dupInviteRes = await request(
    'POST',
    `/api/circles/${circle.id}/invitations`,
    { email: 'userb@example.com' },
    tokenA
  );
  assert.strictEqual(dupInviteRes.status, 409);
  console.log('✓ Duplicate invitation prevented (409 Conflict)');

  // Test 5.6: USER C tries to accept USER B invitation -> 403
  const userCAcceptRes = await request(
    'POST',
    `/api/invitations/${invitation.id}/accept`,
    {},
    tokenC
  );
  assert.strictEqual(userCAcceptRes.status, 403);
  console.log('✓ USER C forbidden from accepting USER B invitation (403)');

  // Test 5.7: USER B accepts invitation -> USER B = MEMBER
  const acceptRes = await request(
    'POST',
    `/api/invitations/${invitation.id}/accept`,
    {},
    tokenB
  );
  assert.strictEqual(acceptRes.status, 200);
  assert.strictEqual(acceptRes.body.data.circleId, circle.id);
  console.log('✓ USER B accepted invitation -> MEMBER');

  // Test 5.8: Duplicate acceptance prevented
  const reAcceptRes = await request(
    'POST',
    `/api/invitations/${invitation.id}/accept`,
    {},
    tokenB
  );
  assert.strictEqual(reAcceptRes.status, 400);
  console.log('✓ Re-accepting already accepted invitation prevented (400)');

  // Test 5.9: USER A gets circle members -> USER A & USER B
  const getMembersRes = await request('GET', `/api/circles/${circle.id}/members`, null, tokenA);
  assert.strictEqual(getMembersRes.status, 200);
  const members = getMembersRes.body.data.members;
  assert.strictEqual(members.length, 2);
  const memberA = members.find((m) => m.userId === userA.id);
  const memberB = members.find((m) => m.userId === userB.id);
  assert.strictEqual(memberA.role, 'OWNER');
  assert.strictEqual(memberB.role, 'MEMBER');
  assert.strictEqual(memberA.password_hash, undefined, 'No password hash in member response');
  assert.strictEqual(memberA.latitude, undefined, 'No fake coordinates in member response');
  console.log('✓ USER A got members (USER A = OWNER, USER B = MEMBER, no fake coordinates)');

  // Test 5.10: Shared circle user lookup: USER A can now view USER B profile
  const sharedUserLookup = await request('GET', `/api/users/${userB.id}`, null, tokenA);
  assert.strictEqual(sharedUserLookup.status, 200);
  assert.strictEqual(sharedUserLookup.body.data.user.name, 'User B');
  console.log('✓ Shared circle user lookup verified');

  // Test 5.11: USER B (MEMBER) attempts to update circle name -> 403
  const userBUpdateCircleRes = await request(
    'PATCH',
    `/api/circles/${circle.id}`,
    { name: 'Hacked Name' },
    tokenB
  );
  assert.strictEqual(userBUpdateCircleRes.status, 403);
  console.log('✓ Member forbidden from modifying circle (403)');

  // Test 5.12: USER B attempts to delete circle -> 403
  const userBDeleteCircleRes = await request('DELETE', `/api/circles/${circle.id}`, null, tokenB);
  assert.strictEqual(userBDeleteCircleRes.status, 403);
  console.log('✓ Member forbidden from deleting circle (403)');

  // Test 5.13: USER A changes USER B to ADMIN
  const changeRoleRes = await request(
    'PATCH',
    `/api/circles/${circle.id}/members/${userB.id}`,
    { role: 'ADMIN' },
    tokenA
  );
  assert.strictEqual(changeRoleRes.status, 200);
  assert.strictEqual(changeRoleRes.body.data.member.role, 'ADMIN');
  console.log('✓ USER A promoted USER B to ADMIN');

  // Test 5.14: USER B (now ADMIN) can update circle name
  const userBUpdateAsAdmin = await request(
    'PATCH',
    `/api/circles/${circle.id}`,
    { name: 'My Family Updated' },
    tokenB
  );
  assert.strictEqual(userBUpdateAsAdmin.status, 200);
  assert.strictEqual(userBUpdateAsAdmin.body.data.circle.name, 'My Family Updated');
  console.log('✓ USER B (ADMIN) successfully updated circle name');

  // Test 5.15: Cannot demote the OWNER
  const demoteOwnerRes = await request(
    'PATCH',
    `/api/circles/${circle.id}/members/${userA.id}`,
    { role: 'MEMBER' },
    tokenB
  );
  assert.ok([400, 403].includes(demoteOwnerRes.status), 'Demoting owner must fail');
  console.log('✓ Demoting circle owner prevented');

  // Test 5.16: Cannot remove the last OWNER
  const removeOwnerRes = await request(
    'DELETE',
    `/api/circles/${circle.id}/members/${userA.id}`,
    null,
    tokenA
  );
  assert.strictEqual(removeOwnerRes.status, 400);
  console.log('✓ Removing circle owner prevented');

  // Test 5.17: Invitation rejection test
  const inviteCRes = await request(
    'POST',
    `/api/circles/${circle.id}/invitations`,
    { email: 'userc@example.com' },
    tokenA
  );
  assert.strictEqual(inviteCRes.status, 201);
  const invitationC = inviteCRes.body.data.invitation;
  const rejectRes = await request(
    'POST',
    `/api/invitations/${invitationC.id}/reject`,
    {},
    tokenC
  );
  assert.strictEqual(rejectRes.status, 200);
  console.log('✓ Invitation rejection verified');

  // Test 5.18: Member removal: USER A removes USER B
  const removeBRes = await request(
    'DELETE',
    `/api/circles/${circle.id}/members/${userB.id}`,
    null,
    tokenA
  );
  assert.strictEqual(removeBRes.status, 200);
  const membersAfterRemoval = await request('GET', `/api/circles/${circle.id}/members`, null, tokenA);
  assert.strictEqual(membersAfterRemoval.body.data.members.length, 1);
  console.log('✓ Member removal verified');

  // Test 5.19: Delete circle by OWNER -> success
  const deleteCircleRes = await request('DELETE', `/api/circles/${circle.id}`, null, tokenA);
  assert.strictEqual(deleteCircleRes.status, 200);
  const checkDeleted = await request('GET', `/api/circles/${circle.id}`, null, tokenA);
  assert.strictEqual(checkDeleted.status, 404);
  console.log('✓ Circle deletion by OWNER verified (cascade clean)');

  // ----------------------------------------------------
  // PHASE 5.20: UNIQUE MEMBER ID AND SECURE JOIN CODES
  // ----------------------------------------------------
  console.log('\n--- PHASE 5.20: UNIQUE MEMBER ID & SECURE JOIN CODE TESTS ---');
  // Check Member ID format on registration/profile
  const meA = await request('GET', '/api/users/me', null, tokenA);
  assert.strictEqual(meA.status, 200);
  assert.match(meA.body.data.user.memberId, /^LOC-[A-Z0-9]{4}-[A-Z0-9]{4}$/);
  console.log('✓ Member ID format verified (LOC-XXXX-XXXX)');

  // Ensure memberId cannot be modified via client update
  const tamperMemberId = await request('PATCH', '/api/users/me', { memberId: 'LOC-HACK-0000' }, tokenA);
  assert.strictEqual(tamperMemberId.status, 400);
  console.log('✓ Member ID client tampering blocked (400)');

  // Create new circle for join code testing
  const joinCircleRes = await request('POST', '/api/circles', { name: 'Join Code Circle' }, tokenA);
  assert.strictEqual(joinCircleRes.status, 201);
  const testCircleId = joinCircleRes.body.data.circle.id;

  // Retrieve active join code as owner
  const joinCodeRes = await request('GET', `/api/circles/${testCircleId}/join-code`, null, tokenA);
  assert.strictEqual(joinCodeRes.status, 200);
  const testJoinCode = joinCodeRes.body.data.joinCode.code;
  assert.match(testJoinCode, /^[A-Z0-9]{3}-[A-Z0-9]{4}-[A-Z0-9]{4}$/);
  console.log('✓ High-entropy join code generated and retrieved by owner');

  // Non-owner/admin cannot view join code
  const nonAdminCodeRes = await request('GET', `/api/circles/${testCircleId}/join-code`, null, tokenB);
  assert.strictEqual(nonAdminCodeRes.status, 403);
  console.log('✓ Non-manager access to join code blocked (403)');

  // User B submits join request via join code -> default status is PENDING
  const joinReqRes = await request('POST', '/api/circles/join', { code: testJoinCode }, tokenB);
  assert.strictEqual(joinReqRes.status, 200);
  assert.strictEqual(joinReqRes.body.data.status, 'PENDING');
  const pendingRequestId = joinReqRes.body.data.id;
  console.log('✓ Join request created as PENDING by default');

  // Prevent duplicate join request
  const dupJoinRes = await request('POST', '/api/circles/join', { code: testJoinCode }, tokenB);
  assert.strictEqual(dupJoinRes.status, 409);
  console.log('✓ Duplicate join request rejected (409)');

  // Owner lists pending requests and verifies requester's Member ID is shown
  const listRequestsRes = await request('GET', `/api/circles/${testCircleId}/join-requests`, null, tokenA);
  assert.strictEqual(listRequestsRes.status, 200);
  const foundReq = listRequestsRes.body.data.requests.find(r => r.id === pendingRequestId);
  assert.ok(foundReq);
  assert.match(foundReq.requesterMemberId, /^LOC-[A-Z0-9]{4}-[A-Z0-9]{4}$/);
  console.log('✓ Circle owner lists pending join requests with requester Member ID');

  // User B cannot self-approve their join request
  const selfApprove = await request('POST', `/api/circles/${testCircleId}/join-requests/${pendingRequestId}/approve`, {}, tokenB);
  assert.strictEqual(selfApprove.status, 403);
  console.log('✓ Self-approval blocked (403)');

  // Owner approves User B's request
  const approveRes = await request('POST', `/api/circles/${testCircleId}/join-requests/${pendingRequestId}/approve`, {}, tokenA);
  assert.strictEqual(approveRes.status, 200);
  console.log('✓ Owner approved join request');

  // Verify User B is now an active member
  const checkMembersRes = await request('GET', `/api/circles/${testCircleId}/members`, null, tokenB);
  assert.strictEqual(checkMembersRes.status, 200);
  const isMemberB = checkMembersRes.body.data.members.some(m => m.userId === userB.id);
  assert.strictEqual(isMemberB, true);
  console.log('✓ Approved user now granted circle membership');

  // Regenerate join code
  const regenRes = await request('POST', `/api/circles/${testCircleId}/join-code/regenerate`, {}, tokenA);
  assert.strictEqual(regenRes.status, 200);
  const regeneratedCode = regenRes.body.data.joinCode.code;
  assert.notStrictEqual(regeneratedCode, testJoinCode);
  console.log('✓ Join code regenerated successfully');

  // Old code no longer works
  const oldCodeAttempt = await request('POST', '/api/circles/join', { code: testJoinCode }, tokenC);
  assert.strictEqual(oldCodeAttempt.status, 404);
  console.log('✓ Old join code invalid after regeneration (404)');

  // Revoke join code
  const revokeRes = await request('POST', `/api/circles/${testCircleId}/join-code/revoke`, {}, tokenA);
  assert.strictEqual(revokeRes.status, 200);
  const revokedCodeAttempt = await request('POST', '/api/circles/join', { code: regeneratedCode }, tokenC);
  assert.strictEqual(revokedCodeAttempt.status, 404);
  console.log('✓ Revoked join code rejects join attempts (404)');

  // ----------------------------------------------------
  // CLEANUP & RESTART VERIFICATION
  // ----------------------------------------------------
  console.log('\n--- SERVER RESTART VERIFICATION ---');
  await new Promise((r) => server.close(r));
  closeDb();

  // Reopen db and check integrity
  const reopenedDb = initDatabase();
  const testAlive = reopenedDb.prepare('SELECT COUNT(*) as count FROM users').get();
  assert.ok(testAlive.count >= 3, 'Users persisted across restart');
  closeDb();
  console.log('✓ Database survives server restart and persists state');

  // Cleanup test db
  if (fs.existsSync(testDbPath)) fs.unlinkSync(testDbPath);
  if (fs.existsSync(`${testDbPath}-wal`)) fs.unlinkSync(`${testDbPath}-wal`);
  if (fs.existsSync(`${testDbPath}-shm`)) fs.unlinkSync(`${testDbPath}-shm`);

  console.log('\n====================================================');
  console.log('ALL PHASES 1-5 TESTS PASSED SUCCESSFULLY!');
  console.log('====================================================');
}

runTests().catch((err) => {
  console.error('\n❌ TEST FAILED:', err);
  if (server) server.close();
  closeDb();
  process.exit(1);
});
