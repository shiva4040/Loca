import crypto from 'crypto';
import { getDb } from '../config/database.js';
import {
  assertCircleMember,
  getMembershipRecord,
} from '../middleware/circleAuthMiddleware.js';
import {
  validateCoordinates,
  validatePlaceName,
  validateRadius,
  validatePlaceType,
  validateAddress,
} from '../utils/validation.js';
import { NotFoundError, ForbiddenError, ValidationError } from '../utils/errors.js';

let wsBroadcaster = null;
export function setPlaceWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

export const placeService = {
  /**
   * Creates a new place inside an authorized circle.
   */
  async createPlace(userId, data) {
    if (!data || typeof data !== 'object') {
      throw new ValidationError('Place data is required');
    }

    const { circleId, name, latitude, longitude, radius, address, type } = data;
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    // Authorize: user must be active member of circle
    assertCircleMember(circleId, userId);

    // Validate fields
    const validName = validatePlaceName(name);
    const coords = validateCoordinates(latitude, longitude);
    const validRadius = validateRadius(radius);
    const validType = validatePlaceType(type);
    const validAddress = validateAddress(address);

    const placeId = crypto.randomUUID();
    const nowIso = new Date().toISOString();

    const dbType = ['HOME', 'WORK', 'SCHOOL', 'HOSPITAL'].includes(validType) ? validType : 'OTHER';

    const db = getDb();
    db.prepare(`
      INSERT INTO places (
        id, circle_id, created_by, name, latitude, longitude,
        radius, address, type, created_at, updated_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    `).run(
      placeId,
      circleId,
      userId,
      validName,
      coords.latitude,
      coords.longitude,
      validRadius,
      validAddress,
      dbType,
      nowIso,
      nowIso
    );

    // Auto-create corresponding geofence entry for active zone monitoring
    try {
      const geofenceId = crypto.randomUUID();
      db.prepare(`
        INSERT OR IGNORE INTO geofences (id, place_id, circle_id, enabled, radius, created_at, updated_at)
        VALUES (?, ?, ?, 1, ?, ?, ?)
      `).run(geofenceId, placeId, circleId, validRadius, nowIso, nowIso);
    } catch (_) {}

    const result = {
      id: placeId,
      circleId,
      createdBy: userId,
      name: validName,
      latitude: coords.latitude,
      longitude: coords.longitude,
      radius: validRadius,
      radiusMeters: validRadius,
      address: validAddress,
      type: validType,
      icon: validType === 'HOME' ? '⌂' : validType === 'WORK' ? '🏢' : validType === 'SCHOOL' ? '🎓' : validType === 'HOSPITAL' ? '🏥' : validType === 'GYM' ? '🏋️' : validType === 'BUBBLE' ? '🫧' : '📍',
      createdAt: nowIso,
      updatedAt: nowIso,
    };

    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'PLACE_UPDATED',
        action: 'CREATED',
        place: result,
      });
    }

    return result;
  },

  /**
   * Retrieves places for a specific circle or all authorized circles.
   */
  async getPlaces(userId, circleId = null) {
    const db = getDb();
    let rows = [];

    if (circleId) {
      assertCircleMember(circleId, userId);
      rows = db
        .prepare(`
          SELECT id, circle_id as circleId, created_by as createdBy, name,
                 latitude, longitude, radius, address, type,
                 created_at as createdAt, updated_at as updatedAt
          FROM places
          WHERE circle_id = ?
          ORDER BY created_at DESC
        `)
        .all(circleId);
    } else {
      rows = db
        .prepare(`
          SELECT p.id, p.circle_id as circleId, p.created_by as createdBy, p.name,
                 p.latitude, p.longitude, p.radius, p.address, p.type,
                 p.created_at as createdAt, p.updated_at as updatedAt
          FROM places p
          JOIN circle_members cm ON p.circle_id = cm.circle_id
          WHERE cm.user_id = ? AND cm.status = 'ACTIVE'
          ORDER BY p.created_at DESC
        `)
        .all(userId);
    }

    const places = rows.map((p) => ({
      ...p,
      radiusMeters: p.radius,
      icon: p.type === 'HOME' ? '⌂' : p.type === 'WORK' ? '🏢' : p.type === 'SCHOOL' ? '🎓' : p.type === 'HOSPITAL' ? '🏥' : p.type === 'GYM' ? '🏋️' : p.type === 'BUBBLE' ? '🫧' : '📍',
    }));

    return { places };
  },

  /**
   * Helper to fetch place or throw NotFoundError.
   */
  getPlaceOrThrow(placeId) {
    const db = getDb();
    const place = db
      .prepare(`
        SELECT id, circle_id as circleId, created_by as createdBy, name,
               latitude, longitude, radius, address, type,
               created_at as createdAt, updated_at as updatedAt
        FROM places
        WHERE id = ?
      `)
      .get(placeId);

    if (!place) {
      throw new NotFoundError('Place not found');
    }
    return place;
  },

  /**
   * Asserts that the requester is the place creator OR an admin/owner of the circle.
   */
  assertPlacePermission(place, userId) {
    if (place.createdBy === userId) {
      return true; // Creator is always authorized
    }
    const membership = getMembershipRecord(place.circleId, userId);
    if (membership && membership.status === 'ACTIVE' && ['OWNER', 'ADMIN'].includes(membership.role)) {
      return true;
    }
    throw new ForbiddenError('You do not have permission to modify this place');
  },

  /**
   * Updates an existing place.
   */
  async updatePlace(userId, placeId, updates) {
    if (!updates || typeof updates !== 'object') {
      throw new ValidationError('Update fields are required');
    }

    const place = this.getPlaceOrThrow(placeId);
    this.assertPlacePermission(place, userId);

    const setClauses = [];
    const values = [];

    if ('name' in updates) {
      const validName = validatePlaceName(updates.name);
      setClauses.push('name = ?');
      values.push(validName);
    }

    if ('latitude' in updates || 'longitude' in updates) {
      const lat = updates.latitude !== undefined ? updates.latitude : place.latitude;
      const lng = updates.longitude !== undefined ? updates.longitude : place.longitude;
      const coords = validateCoordinates(lat, lng);
      setClauses.push('latitude = ?', 'longitude = ?');
      values.push(coords.latitude, coords.longitude);
    }

    if ('radius' in updates) {
      const validRadius = validateRadius(updates.radius);
      setClauses.push('radius = ?');
      values.push(validRadius);
    }

    if ('address' in updates) {
      const validAddress = validateAddress(updates.address);
      setClauses.push('address = ?');
      values.push(validAddress);
    }

    if ('type' in updates) {
      const validType = validatePlaceType(updates.type);
      setClauses.push('type = ?');
      values.push(validType);
    }

    if (setClauses.length === 0) {
      throw new ValidationError('At least one field must be updated');
    }

    const nowIso = new Date().toISOString();
    setClauses.push('updated_at = ?');
    values.push(nowIso);

    values.push(placeId);

    const db = getDb();
    db.prepare(`UPDATE places SET ${setClauses.join(', ')} WHERE id = ?`).run(...values);

    const updated = this.getPlaceOrThrow(placeId);
    if (wsBroadcaster) {
      wsBroadcaster(place.circleId, {
        type: 'PLACE_UPDATED',
        action: 'UPDATED',
        place: updated,
      });
    }

    return updated;
  },

  /**
   * Deletes a place.
   */
  async deletePlace(userId, placeId) {
    const place = this.getPlaceOrThrow(placeId);
    this.assertPlacePermission(place, userId);

    const db = getDb();
    db.prepare('DELETE FROM places WHERE id = ?').run(placeId);

    if (wsBroadcaster) {
      wsBroadcaster(place.circleId, {
        type: 'PLACE_UPDATED',
        action: 'DELETED',
        placeId,
      });
    }

    return true;
  },
};
