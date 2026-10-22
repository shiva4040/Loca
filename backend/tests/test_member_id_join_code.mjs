
import http from 'http';
import { createApp } from '../src/app.js';
import { initDatabase, closeDb } from '../src/config/database.js';

let server = null;
let BASE_URL = 'http://localhost:4000/api';

async function request(endpoint, method = 'GET', body = null, token = null) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers['Authorization'] = `Bearer ${token}`;
  const res = await fetch(`${BASE_URL}${endpoint}`, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await res.json().catch(() => ({}));
  return { status: res.status, ok: res.ok, data };
}

async function runTests() {
  console.log('--- STARTING MEMBER ID & JOIN CODE TESTS ---');

  const probe = await fetch('http://localhost:4000/api/health').catch(() => null);
  if (!probe || !probe.ok) {
    initDatabase();
    const app = createApp();
    server = http.createServer(app);
    await new Promise((resolve) => server.listen(0, resolve));
    const port = server.address().port;
    BASE_URL = `http://127.0.0.1:${port}/api`;
  }

  const timestamp = Date.now();

  // Test 1: Register User A (Circle Owner)
  const userAEmail = `owner_${timestamp}@loca.test`;
  const regA = await request('/auth/register', 'POST', {
    name: 'Owner Alice',
    email: userAEmail,
    password: 'Password123!',
  });
  console.log('1. User A Registration status:', regA.status);
  if (!regA.ok) throw new Error(`Reg A failed: ${JSON.stringify(regA.data)}`);
  const tokenA = regA.data.data.accessToken;
  const userA = regA.data.data.user;
  console.log('   User A Member ID:', userA.memberId);
  if (!/^LOC-[A-Z0-9]{4}-[A-Z0-9]{4}$/.test(userA.memberId)) {
    throw new Error(`User A Member ID format invalid: ${userA.memberId}`);
  }

  // Test 2: Register User B (Join Requester)
  const userBEmail = `member_${timestamp}@loca.test`;
  const regB = await request('/auth/register', 'POST', {
    name: 'Requester Bob',
    email: userBEmail,
    password: 'Password123!',
  });
  console.log('2. User B Registration status:', regB.status);
  if (!regB.ok) throw new Error(`Reg B failed: ${JSON.stringify(regB.data)}`);
  const tokenB = regB.data.data.accessToken;
  const userB = regB.data.data.user;
  console.log('   User B Member ID:', userB.memberId);
  if (!/^LOC-[A-Z0-9]{4}-[A-Z0-9]{4}$/.test(userB.memberId)) {
    throw new Error(`User B Member ID format invalid: ${userB.memberId}`);
  }

  // Test 3: Create Circle by User A
  const circleRes = await request('/circles', 'POST', {
    name: `Test Circle ${timestamp}`,
  }, tokenA);
  console.log('3. Circle Creation status:', circleRes.status);
  if (!circleRes.ok) throw new Error(`Create Circle failed: ${JSON.stringify(circleRes.data)}`);
  const circle = circleRes.data.data.circle;
  const circleId = circle.id;
  console.log('   Circle ID:', circleId);

  // Test 4: Get Active Join Code by Owner User A
  const codeResA = await request(`/circles/${circleId}/join-code`, 'GET', null, tokenA);
  console.log('4. Owner fetching Join Code status:', codeResA.status);
  if (!codeResA.ok) throw new Error(`Fetch join code failed: ${JSON.stringify(codeResA.data)}`);
  const joinCodeRecord = codeResA.data.data.joinCode;
  const joinCode = joinCodeRecord.code;
  console.log('   Active Join Code:', joinCode);
  if (!/^[A-Z0-9]{3}-[A-Z0-9]{4}-[A-Z0-9]{4}$/.test(joinCode)) {
    throw new Error(`Join code format invalid: ${joinCode}`);
  }

  // Test 5: Non-member/Requester User B cannot view Join Code
  const codeResB = await request(`/circles/${circleId}/join-code`, 'GET', null, tokenB);
  console.log('5. Non-admin fetching Join Code status (should be 403):', codeResB.status);
  if (codeResB.status !== 403) {
    throw new Error(`Expected 403 for non-admin, got ${codeResB.status}`);
  }

  // Test 6: User B joins circle using the join code (default is approval workflow -> PENDING)
  const joinResB = await request('/circles/join', 'POST', {
    code: joinCode,
  }, tokenB);
  console.log('6. User B Join Circle status:', joinResB.status);
  if (!joinResB.ok) throw new Error(`User B join failed: ${JSON.stringify(joinResB.data)}`);
  console.log('   Join Result:', joinResB.data.data);
  if (joinResB.data.data.status !== 'PENDING') {
    throw new Error(`Expected status PENDING, got ${joinResB.data.data.status}`);
  }
  const requestId = joinResB.data.data.id;

  // Test 7: User B tries to join again while pending (should be rejected as duplicate request)
  const duplicateJoinRes = await request('/circles/join', 'POST', {
    code: joinCode,
  }, tokenB);
  console.log('7. User B Duplicate Join status (should be 409):', duplicateJoinRes.status);
  if (duplicateJoinRes.status !== 409) {
    throw new Error(`Expected 409 for duplicate join request, got ${duplicateJoinRes.status}`);
  }

  // Test 8: User A (Owner) fetches pending join requests
  const requestsRes = await request(`/circles/${circleId}/join-requests`, 'GET', null, tokenA);
  console.log('8. Owner fetching Join Requests status:', requestsRes.status);
  if (!requestsRes.ok) throw new Error(`Fetch requests failed: ${JSON.stringify(requestsRes.data)}`);
  const pendingRequests = requestsRes.data.data.requests;
  console.log(`   Pending requests count: ${pendingRequests.length}`);
  const reqObj = pendingRequests.find(r => r.id === requestId);
  if (!reqObj) throw new Error(`Request ${requestId} not found in pending requests`);
  console.log('   Requester Member ID in request:', reqObj.requesterMemberId);
  if (reqObj.requesterMemberId !== userB.memberId) {
    throw new Error(`Requester Member ID mismatch: ${reqObj.requesterMemberId} vs ${userB.memberId}`);
  }

  // Test 9: User B cannot approve their own request
  const selfApproveRes = await request(`/circles/${circleId}/join-requests/${requestId}/approve`, 'POST', {}, tokenB);
  console.log('9. User B Self-Approve status (should be 403):', selfApproveRes.status);
  if (selfApproveRes.status !== 403) {
    throw new Error(`Expected 403 for self-approval, got ${selfApproveRes.status}`);
  }

  // Test 10: User A (Owner) approves User B's request
  const approveRes = await request(`/circles/${circleId}/join-requests/${requestId}/approve`, 'POST', {}, tokenA);
  console.log('10. Owner Approving Request status:', approveRes.status);
  if (!approveRes.ok) throw new Error(`Approval failed: ${JSON.stringify(approveRes.data)}`);

  // Test 11: Verify User B is now a member of the circle
  const membersRes = await request(`/circles/${circleId}/members`, 'GET', null, tokenB);
  console.log('11. Members list status for User B:', membersRes.status);
  if (!membersRes.ok) throw new Error(`Members fetch failed: ${JSON.stringify(membersRes.data)}`);
  const members = membersRes.data.data.members;
  const isMember = members.some(m => m.userId === userB.id || m.id === userB.id);
  console.log(`   User B is member: ${isMember}`);
  if (!isMember) throw new Error('User B was not found in circle members after approval');

  // Test 12: Regenerate Join Code by Owner
  const regenRes = await request(`/circles/${circleId}/join-code/regenerate`, 'POST', {}, tokenA);
  console.log('12. Regenerate Join Code status:', regenRes.status);
  if (!regenRes.ok) throw new Error(`Regen failed: ${JSON.stringify(regenRes.data)}`);
  const newCode = regenRes.data.data.joinCode.code;
  console.log('    New Join Code:', newCode);
  if (newCode === joinCode) throw new Error('Regenerated code should be different from old code');

  // Test 13: Revoked/old join code fails for new user C
  const userCEmail = `userc_${timestamp}@loca.test`;
  const regC = await request('/auth/register', 'POST', {
    name: 'Requester Charlie',
    email: userCEmail,
    password: 'Password123!',
  });
  const tokenC = regC.data.data.accessToken;
  const oldCodeJoinRes = await request('/circles/join', 'POST', { code: joinCode }, tokenC);
  console.log('13. Join with revoked/old code status (should be 400 or 404):', oldCodeJoinRes.status);
  if (oldCodeJoinRes.status !== 400 && oldCodeJoinRes.status !== 404) {
    throw new Error(`Expected 400/404 for old code, got ${oldCodeJoinRes.status}`);
  }

  // Test 14: Revoke Code by Owner
  const revokeRes = await request(`/circles/${circleId}/join-code/revoke`, 'POST', {}, tokenA);
  console.log('14. Revoke Join Code status:', revokeRes.status);
  if (!revokeRes.ok) throw new Error(`Revoke failed: ${JSON.stringify(revokeRes.data)}`);

  // Test 15: Join with just revoked code fails
  const revokedCodeJoinRes = await request('/circles/join', 'POST', { code: newCode }, tokenC);
  console.log('15. Join with newly revoked code status (should be 400 or 404):', revokedCodeJoinRes.status);
  if (revokedCodeJoinRes.status !== 400 && revokedCodeJoinRes.status !== 404) {
    throw new Error(`Expected 400/404 for revoked code, got ${revokedCodeJoinRes.status}`);
  }

  // Test 16: Profile GET returns memberId and cannot update memberId
  const meRes = await request('/users/me', 'GET', null, tokenA);
  console.log('16. Profile GET memberId:', meRes.data.data.user.memberId);
  if (meRes.data.data.user.memberId !== userA.memberId) {
    throw new Error('GET /users/me returned wrong memberId');
  }

  const patchRes = await request('/users/me', 'PATCH', { memberId: 'HACKED-ID-1234' }, tokenA);
  console.log('    Profile PATCH memberId status (should be 400):', patchRes.status);
  if (patchRes.status !== 400) {
    throw new Error(`Expected 400 when attempting to update memberId, got ${patchRes.status}`);
  }

  console.log('\n>>> ALL 16 BACKEND TESTS PASSED SUCCESSFULLY! <<<');
  if (server) {
    server.close();
    closeDb();
  }
}

runTests().catch((err) => {
  if (server) {
    server.close();
    closeDb();
  }
  console.error('\nXXX TEST FAILED:', err);
  process.exit(1);
});

