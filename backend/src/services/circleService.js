import crypto from 'crypto';
import { getDb } from '../config/database.js';
import {
  NotFoundError,
  ForbiddenError,
  ValidationError,
  ConflictError,
} from '../utils/errors.js';
import {
  validateCircleName,
  normalizeEmail,
} from '../utils/validation.js';

import {
  assertCircleMember,
  assertCircleAdmin,
  assertCircleOwner,
  getCircleRecord,
  getMembershipRecord,
} from '../middleware/circleAuthMiddleware.js';
import { generateCircleJoinCode, hashJoinCode } from '../utils/idGenerator.js';

let wsBroadcaster = null;
export function setCircleWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

const failedJoinAttempts = new Map();

function checkJoinRateLimit(userId) {
  const now = Date.now();
  const entry = failedJoinAttempts.get(userId);
  if (entry) {
    if (now - entry.lastAttempt > 15 * 60 * 1000) {
      failedJoinAttempts.delete(userId);
    } else if (entry.count >= 5) {
      throw new ValidationError('Too many invalid join attempts. Please try again after 15 minutes.');
    }
  }
}

function recordFailedJoinAttempt(userId) {
  const now = Date.now();
  const entry = failedJoinAttempts.get(userId) || { count: 0, lastAttempt: now };
  entry.count += 1;
  entry.lastAttempt = now;
  failedJoinAttempts.set(userId, entry);
}

function clearFailedJoinAttempts(userId) {
  failedJoinAttempts.delete(userId);
}

export const circleService = {
  /**
   * Helper to retrieve circle and verify existence.
   */
  getCircleOrThrow(circleId) {
    return getCircleRecord(circleId);
  },

  /**
   * Helper to get membership in a circle.
   */
  getMembership(circleId, userId) {
    return getMembershipRecord(circleId, userId);
  },

  /**
   * Asserts user is active member of circle.
   */
  requireMember(circleId, userId) {
    return assertCircleMember(circleId, userId);
  },

  /**
   * Asserts user is ADMIN or OWNER in circle.
   */
  requireAdminOrOwner(circleId, userId) {
    return assertCircleAdmin(circleId, userId);
  },

  /**
   * Asserts user is OWNER of circle.
   */
  requireOwner(circleId, userId) {
    return assertCircleOwner(circleId, userId);
  },

  /**
   * Creates a new circle and adds the creator as OWNER.
   */
  async createCircle(userId, { name }) {
    const validName = validateCircleName(name);
    const circleId = crypto.randomUUID();
    const memberId = crypto.randomUUID();
    const joinCode = generateCircleJoinCode(validName);
    const codeHash = hashJoinCode(joinCode);
    const joinCodeId = crypto.randomUUID();
    const now = new Date().toISOString();

    const db = getDb();
    const createTx = db.transaction(() => {
      db.prepare(`
        INSERT INTO circles (id, name, owner_id, invite_code, created_at, updated_at)
        VALUES (?, ?, ?, ?, ?, ?)
      `).run(circleId, validName, userId, joinCode, now, now);

      db.prepare(`
        INSERT INTO circle_members (id, circle_id, user_id, role, joined_at, status)
        VALUES (?, ?, ?, 'OWNER', ?, 'ACTIVE')
      `).run(memberId, circleId, userId, now);

      db.prepare(`
        INSERT INTO circle_join_codes (id, circle_id, creator_id, code, code_hash, is_active, created_at)
        VALUES (?, ?, ?, ?, ?, 1, ?)
      `).run(joinCodeId, circleId, userId, joinCode, codeHash, now);
    });

    createTx();

    return {
      id: circleId,
      name: validName,
      ownerId: userId,
      role: 'OWNER',
      inviteCode: joinCode,
      joinCode: joinCode,
      membersCount: 1,
      createdAt: now,
      updatedAt: now,
    };
  },

  /**
   * Retrieves all circles the user is an active member of.
   */
  async getMyCircles(userId) {
    const db = getDb();
    const rows = db
      .prepare(`
        SELECT c.id, c.name, c.owner_id as ownerId, c.invite_code as inviteCode,
               cm.role, cm.status, c.created_at as createdAt, c.updated_at as updatedAt,
               (SELECT COUNT(*) FROM circle_members cm2 WHERE cm2.circle_id = c.id AND cm2.status = 'ACTIVE') as membersCount
        FROM circles c
        JOIN circle_members cm ON c.id = cm.circle_id
        WHERE cm.user_id = ? AND cm.status = 'ACTIVE'
        ORDER BY c.created_at DESC
      `)
      .all(userId);

    for (const row of rows) {
      if (!row.inviteCode) {
        row.inviteCode = generateCircleJoinCode(row.name);
        try {
          const codeHash = hashJoinCode(row.inviteCode);
          const joinCodeId = crypto.randomUUID();
          const now = new Date().toISOString();
          db.prepare('UPDATE circles SET invite_code = ? WHERE id = ?').run(row.inviteCode, row.id);
          db.prepare(`
            INSERT INTO circle_join_codes (id, circle_id, creator_id, code, code_hash, is_active, created_at)
            VALUES (?, ?, ?, ?, ?, 1, ?)
          `).run(joinCodeId, row.id, row.ownerId, row.inviteCode, codeHash, now);
        } catch {}
      }
    }

    return rows;
  },

  /**
   * Retrieves specific circle details after membership verification.
   */
  async getCircleById(userId, circleId) {
    const membership = this.requireMember(circleId, userId);
    const circle = this.getCircleOrThrow(circleId);
    const db = getDb();
    const countRow = db.prepare("SELECT COUNT(*) as cnt FROM circle_members WHERE circle_id = ? AND status = 'ACTIVE'").get(circleId);
    let inviteCode = circle.inviteCode || circle.invite_code;
    if (!inviteCode) {
      inviteCode = generateCircleJoinCode(circle.name);
      try {
        const codeHash = hashJoinCode(inviteCode);
        const joinCodeId = crypto.randomUUID();
        const now = new Date().toISOString();
        db.prepare('UPDATE circles SET invite_code = ? WHERE id = ?').run(inviteCode, circle.id);
        db.prepare(`
          INSERT INTO circle_join_codes (id, circle_id, creator_id, code, code_hash, is_active, created_at)
          VALUES (?, ?, ?, ?, ?, 1, ?)
        `).run(joinCodeId, circle.id, circle.ownerId, inviteCode, codeHash, now);
      } catch {}
    }

    return {
      id: circle.id,
      name: circle.name,
      ownerId: circle.ownerId,
      role: membership.role,
      inviteCode,
      joinCode: inviteCode,
      membersCount: countRow?.cnt || 1,
      createdAt: circle.createdAt,
      updatedAt: circle.updatedAt,
    };
  },

  /**
   * Updates circle name (OWNER or ADMIN).
   */
  async updateCircle(userId, circleId, { name }) {
    this.requireAdminOrOwner(circleId, userId);
    const validName = validateCircleName(name);
    const now = new Date().toISOString();

    const db = getDb();
    db.prepare(`
      UPDATE circles
      SET name = ?, updated_at = ?
      WHERE id = ?
    `).run(validName, now, circleId);

    const updated = await this.getCircleById(userId, circleId);
    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'CIRCLE_UPDATED',
        circleId,
        circle: updated,
        timestamp: now,
      });
    }
    return updated;
  },

  /**
   * Deletes a circle (OWNER only).
   */
  async deleteCircle(userId, circleId) {
    this.requireOwner(circleId, userId);

    const db = getDb();
    const deleteTx = db.transaction(() => {
      // CASCADE takes care of members and invitations
      db.prepare('DELETE FROM circles WHERE id = ?').run(circleId);
    });

    deleteTx();
    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'CIRCLE_DELETED',
        circleId,
        timestamp: new Date().toISOString(),
      });
    }
    return true;
  },

  /**
   * Lists active members of a circle.
   */
  async getCircleMembers(userId, circleId) {
    this.requireMember(circleId, userId);

    const db = getDb();
    const members = db
      .prepare(`
        SELECT cm.id, cm.user_id as userId, u.name, u.email, u.avatar_url as avatarUrl,
               cm.role, cm.status, cm.joined_at as joinedAt
        FROM circle_members cm
        JOIN users u ON cm.user_id = u.id
        WHERE cm.circle_id = ? AND cm.status = 'ACTIVE'
        ORDER BY CASE cm.role WHEN 'OWNER' THEN 1 WHEN 'ADMIN' THEN 2 ELSE 3 END, u.name ASC
      `)
      .all(circleId);

    return members;
  },

  /**
   * Updates a member's role (ADMIN or MEMBER).
   */
  async updateMemberRole(requesterId, circleId, targetUserId, newRole) {
    const requesterMembership = this.requireAdminOrOwner(circleId, requesterId);

    if (!['ADMIN', 'MEMBER'].includes(newRole)) {
      throw new ValidationError("Role must be 'ADMIN' or 'MEMBER'");
    }

    const db = getDb();
    const targetMembership = db
      .prepare('SELECT id, circle_id, user_id, role, status FROM circle_members WHERE circle_id = ? AND user_id = ? AND status = ?')
      .get(circleId, targetUserId, 'ACTIVE');

    if (!targetMembership) {
      throw new NotFoundError('Member not found in this circle');
    }

    // Owner protection
    if (targetMembership.role === 'OWNER') {
      throw new ValidationError('Cannot demote the circle owner');
    }

    // Admin permissions restriction: only OWNER can manage ADMINs
    if (requesterMembership.role === 'ADMIN') {
      if (targetMembership.role === 'ADMIN' || newRole === 'ADMIN') {
        throw new ForbiddenError('Only the circle owner can manage admin roles');
      }
    }

    db.prepare('UPDATE circle_members SET role = ? WHERE id = ?').run(newRole, targetMembership.id);

    const result = {
      id: targetMembership.id,
      circleId,
      userId: targetUserId,
      role: newRole,
      status: targetMembership.status,
    };

    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'CIRCLE_UPDATED',
        action: 'ROLE_CHANGED',
        circleId,
        userId: targetUserId,
        role: newRole,
        timestamp: new Date().toISOString(),
      });
    }

    return result;
  },

  /**
   * Removes a member or allows non-owner to leave circle.
   */
  async removeMember(requesterId, circleId, targetUserId) {
    this.getCircleOrThrow(circleId);
    const db = getDb();

    const targetMembership = db
      .prepare('SELECT id, circle_id, user_id, role, status FROM circle_members WHERE circle_id = ? AND user_id = ? AND status = ?')
      .get(circleId, targetUserId, 'ACTIVE');

    if (!targetMembership) {
      throw new NotFoundError('Member not found in this circle');
    }

    // Prevent removing the owner
    if (targetMembership.role === 'OWNER') {
      throw new ValidationError('The circle owner cannot be removed. Transfer ownership or delete the circle.');
    }

    const isSelf = requesterId === targetUserId;

    if (!isSelf) {
      const requesterMembership = this.requireAdminOrOwner(circleId, requesterId);

      // Admin cannot remove another Admin or the Owner
      if (requesterMembership.role === 'ADMIN' && targetMembership.role === 'ADMIN') {
        throw new ForbiddenError('Admins cannot remove other admins');
      }
    }

    const newStatus = isSelf ? 'LEFT' : 'REMOVED';
    db.prepare('UPDATE circle_members SET status = ? WHERE id = ?').run(newStatus, targetMembership.id);

    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'MEMBER_REMOVED',
        circleId,
        userId: targetUserId,
        status: newStatus,
        timestamp: new Date().toISOString(),
      });
    }

    return true;
  },

  /**
   * Creates an invitation to join a circle.
   */
  async createInvitation(requesterId, circleId, { email }) {
    this.requireAdminOrOwner(circleId, requesterId);
    const validEmail = normalizeEmail(email);
    const db = getDb();

    // Check if invitee is already an active member
    const existingMember = db
      .prepare(`
        SELECT cm.id FROM circle_members cm
        JOIN users u ON cm.user_id = u.id
        WHERE cm.circle_id = ? AND u.email = ? AND cm.status = 'ACTIVE'
      `)
      .get(circleId, validEmail);

    if (existingMember) {
      throw new ConflictError('User is already an active member of this circle');
    }

    // Check if pending invitation already exists
    const existingPending = db
      .prepare(`
        SELECT id FROM circle_invitations
        WHERE circle_id = ? AND invitee_email = ? AND status = 'PENDING' AND expires_at > datetime('now')
      `)
      .get(circleId, validEmail);

    if (existingPending) {
      throw new ConflictError('A pending invitation already exists for this email address');
    }

    const invitationId = crypto.randomUUID();
    const token = crypto.randomBytes(32).toString('hex');
    const now = new Date().toISOString();
    const expiresAt = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000).toISOString();

    db.prepare(`
      INSERT INTO circle_invitations (id, circle_id, inviter_id, invitee_email, token, status, expires_at, created_at)
      VALUES (?, ?, ?, ?, ?, 'PENDING', ?, ?)
    `).run(invitationId, circleId, requesterId, validEmail, token, expiresAt, now);

    return {
      id: invitationId,
      circleId,
      inviterId: requesterId,
      inviteeEmail: validEmail,
      token,
      status: 'PENDING',
      expiresAt,
      createdAt: now,
    };
  },

  /**
   * Accepts an invitation.
   */
  async acceptInvitation(userId, userEmail, invitationId) {
    const db = getDb();

    const invitation = db
      .prepare('SELECT id, circle_id, inviter_id, invitee_email, status, expires_at FROM circle_invitations WHERE id = ?')
      .get(invitationId);

    if (!invitation) {
      throw new NotFoundError('Invitation not found');
    }

    if (invitation.status !== 'PENDING') {
      throw new ValidationError(`Invitation is already ${invitation.status.toLowerCase()}`);
    }

    if (new Date(invitation.expires_at) <= new Date()) {
      db.prepare("UPDATE circle_invitations SET status = 'EXPIRED' WHERE id = ?").run(invitationId);
      throw new ValidationError('Invitation has expired');
    }

    if (userEmail.toLowerCase() !== invitation.invitee_email.toLowerCase()) {
      throw new ForbiddenError('This invitation was sent to a different email address');
    }

    const now = new Date().toISOString();

    const acceptTx = db.transaction(() => {
      // Check existing membership record (e.g. previously left)
      const existingMembership = db
        .prepare('SELECT id, status FROM circle_members WHERE circle_id = ? AND user_id = ?')
        .get(invitation.circle_id, userId);

      if (existingMembership) {
        if (existingMembership.status === 'ACTIVE') {
          throw new ConflictError('You are already an active member of this circle');
        }
        db.prepare(`
          UPDATE circle_members
          SET status = 'ACTIVE', role = 'MEMBER', joined_at = ?
          WHERE id = ?
        `).run(now, existingMembership.id);
      } else {
        const memberId = crypto.randomUUID();
        db.prepare(`
          INSERT INTO circle_members (id, circle_id, user_id, role, joined_at, status)
          VALUES (?, ?, ?, 'MEMBER', ?, 'ACTIVE')
        `).run(memberId, invitation.circle_id, userId, now);
      }

      // Mark invitation accepted
      db.prepare(`
        UPDATE circle_invitations
        SET status = 'ACCEPTED', accepted_at = ?
        WHERE id = ?
      `).run(now, invitationId);
    });

    acceptTx();

    return {
      circleId: invitation.circle_id,
      acceptedAt: now,
    };
  },

  /**
   * Rejects an invitation.
   */
  async rejectInvitation(userId, userEmail, invitationId) {
    const db = getDb();

    const invitation = db
      .prepare('SELECT id, invitee_email, status FROM circle_invitations WHERE id = ?')
      .get(invitationId);

    if (!invitation) {
      throw new NotFoundError('Invitation not found');
    }

    if (invitation.status !== 'PENDING') {
      throw new ValidationError(`Invitation is already ${invitation.status.toLowerCase()}`);
    }

    if (userEmail.toLowerCase() !== invitation.invitee_email.toLowerCase()) {
      throw new ForbiddenError('This invitation was sent to a different email address');
    }

    db.prepare("UPDATE circle_invitations SET status = 'REJECTED' WHERE id = ?").run(invitationId);

    return true;
  },

  /**
   * Retrieves active Circle Join Code (Owner / Admin only).
   */
  async getActiveJoinCode(circleId, callerId) {
    this.requireAdminOrOwner(circleId, callerId);
    const db = getDb();
    const record = db.prepare(`
      SELECT id, circle_id as circleId, code, max_uses as maxUses, uses_count as usesCount,
             expires_at as expiresAt, is_active as isActive, revoked_at as revokedAt, created_at as createdAt
      FROM circle_join_codes
      WHERE circle_id = ?
      ORDER BY created_at DESC
      LIMIT 1
    `).get(circleId);

    if (!record) {
      const circle = this.getCircleOrThrow(circleId);
      if (circle.invite_code) {
        return {
          id: null,
          circleId,
          code: circle.invite_code,
          maxUses: null,
          usesCount: 0,
          expiresAt: null,
          isActive: 1,
          isExpired: false,
          isRevoked: false,
          createdAt: circle.created_at,
        };
      }
      return null;
    }

    const isExpired = record.expiresAt ? new Date(record.expiresAt) < new Date() : false;
    const isRevoked = !record.isActive || record.revokedAt != null;

    return {
      id: record.id,
      circleId: record.circleId,
      code: record.code,
      maxUses: record.maxUses,
      usesCount: record.usesCount,
      expiresAt: record.expiresAt,
      isActive: (!isExpired && !isRevoked) ? 1 : 0,
      isExpired: Boolean(isExpired),
      isRevoked: Boolean(isRevoked),
      createdAt: record.createdAt,
    };
  },

  /**
   * Regenerates a high-entropy Circle Join Code and revokes previous codes.
   */
  async regenerateJoinCode(circleId, callerId, { expiresInDays = 7, maxUses = null } = {}) {
    this.requireAdminOrOwner(circleId, callerId);
    const circle = this.getCircleOrThrow(circleId);
    const newCode = generateCircleJoinCode(circle.name);
    const codeHash = hashJoinCode(newCode);
    const id = crypto.randomUUID();
    const now = new Date().toISOString();
    const expiresAt = expiresInDays ? new Date(Date.now() + expiresInDays * 24 * 60 * 60 * 1000).toISOString() : null;

    const db = getDb();
    const tx = db.transaction(() => {
      db.prepare(`
        UPDATE circle_join_codes
        SET is_active = 0, revoked_at = ?
        WHERE circle_id = ? AND is_active = 1
      `).run(now, circleId);

      db.prepare(`
        INSERT INTO circle_join_codes (id, circle_id, creator_id, code, code_hash, max_uses, uses_count, expires_at, is_active, created_at)
        VALUES (?, ?, ?, ?, ?, ?, 0, ?, 1, ?)
      `).run(id, circleId, callerId, newCode, codeHash, maxUses, expiresAt, now);

      db.prepare('UPDATE circles SET invite_code = ? WHERE id = ?').run(newCode, circleId);
    });

    tx();

    const result = {
      id,
      circleId,
      code: newCode,
      maxUses,
      usesCount: 0,
      expiresAt,
      isActive: 1,
      createdAt: now,
    };

    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'INVITATION_UPDATED',
        circleId,
        timestamp: now,
      });
    }

    return result;
  },

  /**
   * Revokes the active Circle Join Code immediately.
   */
  async revokeJoinCode(circleId, callerId) {
    this.requireAdminOrOwner(circleId, callerId);
    const now = new Date().toISOString();
    const db = getDb();

    const tx = db.transaction(() => {
      db.prepare(`
        UPDATE circle_join_codes
        SET is_active = 0, revoked_at = ?
        WHERE circle_id = ? AND is_active = 1
      `).run(now, circleId);

      db.prepare('UPDATE circles SET invite_code = NULL WHERE id = ?').run(circleId);
    });

    tx();

    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'INVITATION_UPDATED',
        circleId,
        timestamp: now,
      });
    }

    return { success: true, message: 'Circle join code revoked successfully' };
  },

  /**
   * Joins a circle or creates a pending membership request.
   */
  async joinCircle(userId, userEmail, codeInput, { autoApprove = false } = {}) {
    if (!codeInput || typeof codeInput !== 'string' || !codeInput.trim()) {
      throw new ValidationError('Invite code or token is required');
    }
    checkJoinRateLimit(userId);
    const cleanCode = codeInput.trim().toUpperCase();
    const codeHash = hashJoinCode(cleanCode);
    const db = getDb();

    // 1. Check circle_join_codes table by code_hash
    let codeRecord = db.prepare(`
      SELECT cjc.*, c.name as circleName, c.owner_id as ownerId
      FROM circle_join_codes cjc
      JOIN circles c ON cjc.circle_id = c.id
      WHERE cjc.code_hash = ? AND cjc.is_active = 1
    `).get(codeHash);

    // 2. Check legacy invite_code in circles table
    let circle = null;
    if (codeRecord) {
      circle = { id: codeRecord.circle_id, name: codeRecord.circleName, ownerId: codeRecord.ownerId };
    } else {
      circle = db.prepare('SELECT id, name, owner_id as ownerId, invite_code as inviteCode FROM circles WHERE UPPER(invite_code) = UPPER(?)').get(cleanCode);
    }

    // 3. Check circle_invitations by token or id (direct email invitations)
    let invitation = null;
    if (!circle && !codeRecord) {
      invitation = db.prepare(`
        SELECT id, circle_id, invitee_email, status, expires_at
        FROM circle_invitations
        WHERE (token = ? OR id = ? OR UPPER(token) = UPPER(?))
          AND status = 'PENDING'
          AND expires_at > datetime('now')
      `).get(cleanCode, cleanCode, cleanCode);

      if (invitation) {
        circle = db.prepare('SELECT id, name, owner_id as ownerId, invite_code as inviteCode FROM circles WHERE id = ?').get(invitation.circle_id);
      }
    }

    if (!circle) {
      recordFailedJoinAttempt(userId);
      throw new NotFoundError('Invalid or expired join code');
    }

    if (codeRecord && codeRecord.expires_at) {
      if (new Date(codeRecord.expires_at) < new Date()) {
        recordFailedJoinAttempt(userId);
        throw new ValidationError('This join code has expired');
      }
    }

    if (codeRecord && codeRecord.max_uses !== null) {
      if (codeRecord.uses_count >= codeRecord.max_uses) {
        recordFailedJoinAttempt(userId);
        throw new ValidationError('This join code has reached its maximum usage limit');
      }
    }

    clearFailedJoinAttempts(userId);

    const circleId = circle.id;
    const now = new Date().toISOString();

    // Prevent joining the same Circle twice if already an active member
    const existingMembership = db
      .prepare('SELECT id, status, role FROM circle_members WHERE circle_id = ? AND user_id = ?')
      .get(circleId, userId);

    if (existingMembership && existingMembership.status === 'ACTIVE') {
      throw new ConflictError('You are already an active member of this Circle');
    }

    // Direct email invitations or autoApprove/owner immediately grants membership
    if (invitation || autoApprove || circle.ownerId === userId) {
      const joinTx = db.transaction(() => {
        if (existingMembership) {
          db.prepare(`
            UPDATE circle_members
            SET status = 'ACTIVE', role = 'MEMBER', joined_at = ?
            WHERE id = ?
          `).run(now, existingMembership.id);
        } else {
          const memberId = crypto.randomUUID();
          db.prepare(`
            INSERT INTO circle_members (id, circle_id, user_id, role, joined_at, status)
            VALUES (?, ?, ?, 'MEMBER', ?, 'ACTIVE')
          `).run(memberId, circleId, userId, now);
        }

        if (codeRecord) {
          db.prepare('UPDATE circle_join_codes SET uses_count = uses_count + 1 WHERE id = ?').run(codeRecord.id);
        }

        if (invitation) {
          db.prepare("UPDATE circle_invitations SET status = 'ACCEPTED', accepted_at = ? WHERE id = ?").run(now, invitation.id);
        }
      });

      joinTx();
      const circleDetails = await this.getCircleById(userId, circleId);
      if (wsBroadcaster) {
        wsBroadcaster(circleId, {
          type: 'MEMBER_ADDED',
          circleId,
          userId,
          role: 'MEMBER',
          timestamp: now,
        });
      }
      return circleDetails;
    }

    // Standard join workflow: Create pending membership request by default
    const existingRequest = db.prepare(`
      SELECT id, status FROM circle_join_requests
      WHERE circle_id = ? AND user_id = ? AND status = 'PENDING'
    `).get(circleId, userId);

    if (existingRequest) {
      throw new ConflictError('You already have a pending join request for this Circle');
    }

    const requestId = crypto.randomUUID();
    const joinCodeId = codeRecord ? codeRecord.id : null;

    const requestTx = db.transaction(() => {
      db.prepare(`
        INSERT INTO circle_join_requests (id, circle_id, user_id, join_code_id, status, created_at)
        VALUES (?, ?, ?, ?, 'PENDING', ?)
      `).run(requestId, circleId, userId, joinCodeId, now);

      if (codeRecord) {
        db.prepare('UPDATE circle_join_codes SET uses_count = uses_count + 1 WHERE id = ?').run(codeRecord.id);
      }
    });

    requestTx();

    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'MEMBER_JOIN_REQUESTED',
        circleId,
        requestId,
        userId,
        timestamp: now,
      });
    }

    return {
      id: requestId,
      circleId,
      circleName: circle.name,
      status: 'PENDING',
      message: 'Join request submitted! A Circle manager must approve your request before you can access the Circle.',
    };
  },

  /**
   * Retrieves pending join requests for a circle (Owner / Admin only).
   */
  async getJoinRequests(circleId, callerId) {
    this.requireAdminOrOwner(circleId, callerId);
    const db = getDb();
    const requests = db.prepare(`
      SELECT cjr.id, cjr.circle_id as circleId, cjr.user_id as userId,
             cjr.status, cjr.created_at as createdAt,
             u.name as userName, u.email as userEmail, u.member_id as userMemberId, u.avatar_url as userAvatarUrl,
             u.name as requesterName, u.email as requesterEmail, u.member_id as requesterMemberId
      FROM circle_join_requests cjr
      JOIN users u ON cjr.user_id = u.id
      WHERE cjr.circle_id = ? AND cjr.status = 'PENDING'
      ORDER BY cjr.created_at DESC
    `).all(circleId);

    return requests;
  },

  /**
   * Approves a pending join request (Owner / Admin only).
   */
  async approveJoinRequest(circleId, callerId, requestId, wsManager = null) {
    this.requireAdminOrOwner(circleId, callerId);
    const db = getDb();
    const request = db.prepare('SELECT * FROM circle_join_requests WHERE id = ? AND circle_id = ?').get(requestId, circleId);

    if (!request || request.status !== 'PENDING') {
      throw new NotFoundError('Pending join request not found');
    }

    if (request.user_id === callerId) {
      throw new ForbiddenError('You cannot approve your own join request');
    }

    const now = new Date().toISOString();
    const tx = db.transaction(() => {
      db.prepare(`
        UPDATE circle_join_requests
        SET status = 'APPROVED', reviewed_by = ?, reviewed_at = ?
        WHERE id = ?
      `).run(callerId, now, requestId);

      const existingMem = db.prepare('SELECT id, status FROM circle_members WHERE circle_id = ? AND user_id = ?').get(circleId, request.user_id);
      if (existingMem) {
        db.prepare(`
          UPDATE circle_members
          SET status = 'ACTIVE', role = 'MEMBER', joined_at = ?
          WHERE id = ?
        `).run(now, existingMem.id);
      } else {
        const memId = crypto.randomUUID();
        db.prepare(`
          INSERT INTO circle_members (id, circle_id, user_id, role, joined_at, status)
          VALUES (?, ?, ?, 'MEMBER', ?, 'ACTIVE')
        `).run(memId, circleId, request.user_id, now);
      }
    });

    tx();

    const broadcast = (payload) => {
      if (wsManager) wsManager.broadcastToCircle(circleId, payload);
      else if (wsBroadcaster) wsBroadcaster(circleId, payload);
    };

    broadcast({
      type: 'MEMBER_JOIN_APPROVED',
      circleId,
      userId: request.user_id,
      timestamp: now,
    });
    broadcast({
      type: 'MEMBER_ADDED',
      circleId,
      userId: request.user_id,
      role: 'MEMBER',
      timestamp: now,
    });

    return { success: true, message: 'Join request approved. Member added to circle.' };
  },

  /**
   * Rejects a pending join request (Owner / Admin only).
   */
  async rejectJoinRequest(circleId, callerId, requestId, wsManager = null) {
    this.requireAdminOrOwner(circleId, callerId);
    const db = getDb();
    const request = db.prepare('SELECT * FROM circle_join_requests WHERE id = ? AND circle_id = ?').get(requestId, circleId);

    if (!request || request.status !== 'PENDING') {
      throw new NotFoundError('Pending join request not found');
    }

    const now = new Date().toISOString();
    db.prepare(`
      UPDATE circle_join_requests
      SET status = 'REJECTED', reviewed_by = ?, reviewed_at = ?
      WHERE id = ?
    `).run(callerId, now, requestId);

    const broadcast = (payload) => {
      if (wsManager) wsManager.broadcastToCircle(circleId, payload);
      else if (wsBroadcaster) wsBroadcaster(circleId, payload);
    };

    broadcast({
      type: 'MEMBER_JOIN_REJECTED',
      circleId,
      userId: request.user_id,
      timestamp: now,
    });

    return { success: true, message: 'Join request rejected.' };
  },

  /**
   * Retrieves pending join requests submitted by the current user.
   */
  async getMyPendingJoinRequests(userId) {
    const db = getDb();
    return db.prepare(`
      SELECT cjr.id, cjr.circle_id as circleId, cjr.status, cjr.created_at as createdAt,
             c.name as circleName
      FROM circle_join_requests cjr
      JOIN circles c ON cjr.circle_id = c.id
      WHERE cjr.user_id = ? AND cjr.status = 'PENDING'
      ORDER BY cjr.created_at DESC
    `).all(userId);
  },

  /**
   * Retrieves pending invitations for a user email.
   */
  async getPendingInvitations(userEmail) {
    if (!userEmail) return [];
    const db = getDb();
    const rows = db.prepare(`
      SELECT ci.id, ci.circle_id as circleId, ci.inviter_id as inviterId, ci.token,
             ci.status, ci.expires_at as expiresAt, ci.created_at as createdAt,
             c.name as circleName, c.invite_code as inviteCode,
             u.name as inviterName, u.email as inviterEmail
      FROM circle_invitations ci
      JOIN circles c ON ci.circle_id = c.id
      JOIN users u ON ci.inviter_id = u.id
      WHERE LOWER(ci.invitee_email) = LOWER(?)
        AND ci.status = 'PENDING'
        AND ci.expires_at > datetime('now')
      ORDER BY ci.created_at DESC
    `).all(userEmail);

    return rows;
  },
};
