import { getDb } from '../config/database.js';
import {
  NotFoundError,
  ForbiddenError,
  ValidationError,
} from '../utils/errors.js';
import {
  validateName,
  validatePhone,
  validateAvatarUrl,
} from '../utils/validation.js';

let wsBroadcaster = null;

export function setUserWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

export const userService = {
  /**
   * Retrieves profile of current user.
   */
  async getMe(userId) {
    const db = getDb();
    const user = db.prepare(`
      SELECT id, member_id as memberId, name, email, phone, avatar_url as avatarUrl,
             emergency_contact_name as emergencyContactName,
             emergency_contact_phone as emergencyContactPhone,
             speed_unit as speedUnit,
             location_sharing_enabled as locationSharingEnabled,
             driving_alerts_enabled as drivingAlertsEnabled,
             speed_threshold_kmh as speedThresholdKmh,
             created_at as createdAt, updated_at as updatedAt
      FROM users
      WHERE id = ? AND is_active = 1
    `).get(userId);

    if (!user) {
      throw new NotFoundError('User not found');
    }

    return {
      ...user,
      locationSharingEnabled: Boolean(user.locationSharingEnabled),
      drivingAlertsEnabled: Boolean(user.drivingAlertsEnabled),
    };
  },

  /**
   * Updates allowed profile fields for current user.
   */
  async updateMe(userId, updates) {
    if (!updates || typeof updates !== 'object') {
      throw new ValidationError('Invalid request body');
    }

    // Explicitly reject prohibited security and structural fields if attempted
    const forbiddenFields = ['id', 'member_id', 'memberId', 'email', 'password_hash', 'password', 'is_active', 'role', 'created_at', 'updated_at', 'last_login_at'];
    for (const field of forbiddenFields) {
      if (field in updates) {
        throw new ValidationError(`Field '${field}' cannot be updated through this endpoint`);
      }
    }

    const allowedKeys = [
      'name', 'phone', 'avatarUrl',
      'emergencyContactName', 'emergencyContactPhone',
      'speedUnit', 'locationSharingEnabled',
      'drivingAlertsEnabled', 'speedThresholdKmh'
    ];
    const keysPresent = Object.keys(updates).filter((k) => allowedKeys.includes(k));

    if (keysPresent.length === 0) {
      throw new ValidationError(`At least one valid field (${allowedKeys.join(', ')}) must be provided`);
    }

    const setClauses = [];
    const values = [];

    if ('name' in updates) {
      const validName = validateName(updates.name);
      setClauses.push('name = ?');
      values.push(validName);
    }

    if ('phone' in updates) {
      const validPhone = updates.phone ? validatePhone(updates.phone) : null;
      setClauses.push('phone = ?');
      values.push(validPhone);
    }

    if ('avatarUrl' in updates) {
      const validAvatar = updates.avatarUrl ? validateAvatarUrl(updates.avatarUrl) : null;
      setClauses.push('avatar_url = ?');
      values.push(validAvatar);
    }

    if ('emergencyContactName' in updates) {
      setClauses.push('emergency_contact_name = ?');
      values.push(typeof updates.emergencyContactName === 'string' ? updates.emergencyContactName.trim() : null);
    }

    if ('emergencyContactPhone' in updates) {
      setClauses.push('emergency_contact_phone = ?');
      values.push(typeof updates.emergencyContactPhone === 'string' ? updates.emergencyContactPhone.trim() : null);
    }

    if ('speedUnit' in updates) {
      const unit = (updates.speedUnit || 'kmh').toLowerCase();
      if (!['kmh', 'mph'].includes(unit)) {
        throw new ValidationError("speedUnit must be 'kmh' or 'mph'");
      }
      setClauses.push('speed_unit = ?');
      values.push(unit);
    }

    if ('locationSharingEnabled' in updates) {
      setClauses.push('location_sharing_enabled = ?');
      values.push(updates.locationSharingEnabled ? 1 : 0);
    }

    if ('drivingAlertsEnabled' in updates) {
      setClauses.push('driving_alerts_enabled = ?');
      values.push(updates.drivingAlertsEnabled ? 1 : 0);
    }

    if ('speedThresholdKmh' in updates) {
      const thresh = Number(updates.speedThresholdKmh);
      if (isNaN(thresh) || thresh < 20 || thresh > 250) {
        throw new ValidationError('speedThresholdKmh must be between 20 and 250 km/h');
      }
      setClauses.push('speed_threshold_kmh = ?');
      values.push(thresh);
    }

    const now = new Date().toISOString();
    setClauses.push('updated_at = ?');
    values.push(now);

    values.push(userId);

    const db = getDb();
    const result = db.prepare(`
      UPDATE users
      SET ${setClauses.join(', ')}
      WHERE id = ? AND is_active = 1
    `).run(...values);

    if (result.changes === 0) {
      throw new NotFoundError('User not found or inactive');
    }

    const updated = await this.getMe(userId);

    if (wsBroadcaster) {
      const circles = db.prepare("SELECT circle_id as circleId FROM circle_members WHERE user_id = ? AND status = 'ACTIVE'").all(userId);
      for (const c of circles) {
        wsBroadcaster(c.circleId, {
          type: 'MEMBER_PROFILE_UPDATED',
          member: {
            id: userId,
            userId,
            name: updated.name,
            avatarUrl: updated.avatarUrl,
            phone: updated.phone,
          },
        });
      }
    }

    return updated;
  },

  /**
   * Retrieves profile of another user, restricted to shared active circles.
   */
  async getUserById(requesterId, targetUserId) {
    if (!targetUserId || typeof targetUserId !== 'string') {
      throw new ValidationError('Invalid user ID');
    }

    const db = getDb();

    // If requesting own profile, return full me
    if (requesterId === targetUserId) {
      return this.getMe(requesterId);
    }

    // Verify target user exists and is active
    const targetUser = db.prepare(`
      SELECT id, name, avatar_url as avatarUrl, created_at as createdAt
      FROM users
      WHERE id = ? AND is_active = 1
    `).get(targetUserId);

    if (!targetUser) {
      throw new NotFoundError('User not found');
    }

    // Verify requester and target user share an active circle
    const sharedCircle = db.prepare(`
      SELECT 1 FROM circle_members cm1
      JOIN circle_members cm2 ON cm1.circle_id = cm2.circle_id
      WHERE cm1.user_id = ? AND cm1.status = 'ACTIVE'
        AND cm2.user_id = ? AND cm2.status = 'ACTIVE'
      LIMIT 1
    `).get(requesterId, targetUserId);

    if (!sharedCircle) {
      throw new ForbiddenError('You do not share a circle with this user');
    }

    return targetUser;
  },
};
