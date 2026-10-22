import { getDb } from '../config/database.js';
import { NotFoundError, ForbiddenError, ValidationError } from '../utils/errors.js';

/**
 * Retrieves the circle record or throws NotFoundError.
 */
export function getCircleRecord(circleId) {
  if (!circleId || typeof circleId !== 'string') {
    throw new ValidationError('Circle ID is required');
  }
  const db = getDb();
  const circle = db
    .prepare('SELECT id, name, owner_id as ownerId, invite_code as inviteCode, created_at as createdAt, updated_at as updatedAt FROM circles WHERE id = ?')
    .get(circleId);

  if (!circle) {
    throw new NotFoundError('Circle not found');
  }
  return circle;
}

/**
 * Retrieves the user's membership in the specified circle, or null.
 */
export function getMembershipRecord(circleId, userId) {
  const db = getDb();
  return db
    .prepare('SELECT id, circle_id as circleId, user_id as userId, role, status, joined_at as joinedAt FROM circle_members WHERE circle_id = ? AND user_id = ?')
    .get(circleId, userId);
}

/**
 * Asserts that the user is an ACTIVE member of the circle.
 * Rejects non-members, as well as users with status 'LEFT' or 'REMOVED'.
 */
export function assertCircleMember(circleId, userId) {
  getCircleRecord(circleId);
  const membership = getMembershipRecord(circleId, userId);

  if (!membership) {
    throw new ForbiddenError('You are not a member of this circle');
  }

  if (membership.status !== 'ACTIVE') {
    throw new ForbiddenError(`Circle membership is ${membership.status.toLowerCase()}`);
  }

  return membership;
}

/**
 * Asserts that the user is an ACTIVE ADMIN or OWNER in the circle.
 */
export function assertCircleAdmin(circleId, userId) {
  const membership = assertCircleMember(circleId, userId);
  if (membership.role !== 'ADMIN' && membership.role !== 'OWNER') {
    throw new ForbiddenError('Admin or Owner permissions required');
  }
  return membership;
}

/**
 * Asserts that the user is the ACTIVE OWNER of the circle.
 */
export function assertCircleOwner(circleId, userId) {
  const membership = assertCircleMember(circleId, userId);
  if (membership.role !== 'OWNER') {
    throw new ForbiddenError('Only the circle owner can perform this operation');
  }
  return membership;
}

/**
 * Verifies that two users share at least one active circle.
 * Returns the list of shared active circle IDs, or throws ForbiddenError if none.
 */
export function assertSharedActiveCircle(userId1, userId2) {
  if (userId1 === userId2) {
    return [];
  }
  const db = getDb();
  const shared = db
    .prepare(`
      SELECT cm1.circle_id as circleId
      FROM circle_members cm1
      JOIN circle_members cm2 ON cm1.circle_id = cm2.circle_id
      WHERE cm1.user_id = ? AND cm1.status = 'ACTIVE'
        AND cm2.user_id = ? AND cm2.status = 'ACTIVE'
    `)
    .all(userId1, userId2);

  if (!shared || shared.length === 0) {
    throw new ForbiddenError('You do not share an active circle with this user');
  }
  return shared.map((s) => s.circleId);
}

/**
 * Express middleware helper to extract circleId from params, body, or query.
 */
function extractCircleId(req, paramName) {
  return (
    req.params[paramName] ||
    req.body[paramName] ||
    req.query[paramName] ||
    req.params.circleId ||
    req.body.circleId ||
    req.query.circleId
  );
}

/**
 * Express middleware enforcing ACTIVE circle membership.
 */
export function requireCircleMember(paramName = 'circleId') {
  return (req, res, next) => {
    try {
      const circleId = extractCircleId(req, paramName);
      if (!circleId) {
        throw new ValidationError('Circle ID is required');
      }
      const membership = assertCircleMember(circleId, req.user.id);
      req.circleMembership = membership;
      req.circleId = circleId;
      next();
    } catch (err) {
      next(err);
    }
  };
}

/**
 * Express middleware enforcing ACTIVE ADMIN or OWNER role.
 */
export function requireCircleAdmin(paramName = 'circleId') {
  return (req, res, next) => {
    try {
      const circleId = extractCircleId(req, paramName);
      if (!circleId) {
        throw new ValidationError('Circle ID is required');
      }
      const membership = assertCircleAdmin(circleId, req.user.id);
      req.circleMembership = membership;
      req.circleId = circleId;
      next();
    } catch (err) {
      next(err);
    }
  };
}

/**
 * Express middleware enforcing ACTIVE OWNER role.
 */
export function requireCircleOwner(paramName = 'circleId') {
  return (req, res, next) => {
    try {
      const circleId = extractCircleId(req, paramName);
      if (!circleId) {
        throw new ValidationError('Circle ID is required');
      }
      const membership = assertCircleOwner(circleId, req.user.id);
      req.circleMembership = membership;
      req.circleId = circleId;
      next();
    } catch (err) {
      next(err);
    }
  };
}
