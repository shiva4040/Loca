import crypto from 'crypto';
import { getDb } from '../config/database.js';
import {
  assertCircleMember,
  assertSharedActiveCircle,
} from '../middleware/circleAuthMiddleware.js';
import {
  validateCoordinates,
  validateAccuracy,
  validateSpeed,
  validateBearing,
  validateBattery,
  validateTimestamp,
  validateMotionState,
  validateOnlineState,
} from '../utils/validation.js';
import { ValidationError, AppError } from '../utils/errors.js';
import { geofenceService } from './geofenceService.js';
import { tripService } from './tripService.js';
import { drivingEventService } from './drivingEventService.js';

// Global reference for WebSocket broadcast (set by server startup)
let wsBroadcaster = null;
let userOnlineChecker = null;

export function setWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

export function setUserOnlineChecker(checker) {
  userOnlineChecker = checker;
}

// In-memory rate limiting map: userId -> lastInfo
const userLastUpdateMap = new Map();

export const locationService = {
  /**
   * Updates current location for a user in a circle, and records historical point.
   */
  async updateLocation(userId, data) {
    if (!data || typeof data !== 'object') {
      throw new ValidationError('Location data is required');
    }

    const { circleId } = data;
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    // Validate coordinates and parameters before authorization and rate limiting
    const { latitude, longitude } = validateCoordinates(data.latitude, data.longitude);
    const accuracy = validateAccuracy(data.accuracy);
    const speed = validateSpeed(data.speed);
    const bearing = validateBearing(data.bearing);
    const battery = validateBattery(data.battery);
    const altitude = typeof data.altitude === 'number' && !isNaN(data.altitude) ? data.altitude : null;
    const timestamp = validateTimestamp(data.timestamp);
    const motionState = validateMotionState(data.motionState || data.activity);
    const onlineState = validateOnlineState(data.onlineState);

    // Phase 6: Authorize that the user is an ACTIVE member of this circle
    assertCircleMember(circleId, userId);

    // Rate limiting & Safe Deduplication:
    // If the exact same observation is delivered (same circle, timestamp, and coordinates),
    // safely deduplicate and return the existing record instead of throwing HTTP 429.
    const nowMs = Date.now();
    const lastInfo = userLastUpdateMap.get(userId);
    if (lastInfo && nowMs - lastInfo.lastMs < 100) {
      const isDuplicate = lastInfo.circleId === circleId &&
        lastInfo.timestamp === timestamp &&
        Math.abs(lastInfo.latitude - latitude) < 0.000001 &&
        Math.abs(lastInfo.longitude - longitude) < 0.000001;

      if (isDuplicate) {
        return lastInfo.result;
      }
      throw new AppError('Location update rate limit exceeded', 429, 'RATE_LIMITED');
    }

    const db = getDb();
    const locationId = crypto.randomUUID();
    const historyId = crypto.randomUUID();
    const nowIso = new Date().toISOString();

    const tx = db.transaction(() => {
      // 1. Upsert into locations (latest location per user per circle)
      db.prepare(`
        INSERT INTO locations (
          id, user_id, circle_id, latitude, longitude, accuracy,
          timestamp, speed, bearing, altitude, battery,
          motion_state, online_state, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(user_id, circle_id) DO UPDATE SET
          latitude = excluded.latitude,
          longitude = excluded.longitude,
          accuracy = excluded.accuracy,
          timestamp = excluded.timestamp,
          speed = excluded.speed,
          bearing = excluded.bearing,
          altitude = excluded.altitude,
          battery = excluded.battery,
          motion_state = excluded.motion_state,
          online_state = excluded.online_state,
          updated_at = excluded.updated_at
        WHERE excluded.timestamp >= locations.timestamp
      `).run(
        locationId,
        userId,
        circleId,
        latitude,
        longitude,
        accuracy,
        timestamp,
        speed,
        bearing,
        altitude,
        battery,
        motionState,
        onlineState,
        nowIso,
        nowIso
      );

      // 2. Insert into location_history (Phase 9)
      db.prepare(`
        INSERT INTO location_history (
          id, user_id, circle_id, latitude, longitude, accuracy,
          timestamp, speed, bearing, altitude, battery,
          motion_state, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).run(
        historyId,
        userId,
        circleId,
        latitude,
        longitude,
        accuracy,
        timestamp,
        speed,
        bearing,
        altitude,
        battery,
        motionState,
        nowIso
      );
    });

    tx();

    const normalizedLocation = {
      userId,
      circleId,
      latitude,
      longitude,
      accuracy,
      timestamp,
      speed: speed ?? 0,
      bearing: bearing ?? 0,
      altitude,
      battery: battery ?? 100,
      motionState,
      onlineState,
      updatedAt: nowIso,
    };

    // Phase 8: Broadcast over WebSocket to active subscribers of this circle
    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'LOCATION_UPDATE',
        circleId,
        memberId: userId,
        latitude,
        longitude,
        accuracy,
        speed: speed ?? 0,
        bearing: bearing ?? 0,
        altitude,
        battery: battery ?? 100,
        activity: motionState,
        motionState,
        onlineState,
        timestamp: new Date(timestamp).getTime(),
      }, userId);
    }

    // Phase 11: Evaluate Geofencing
    try {
      await geofenceService.evaluateLocation(userId, circleId, normalizedLocation);
    } catch (err) {
      console.error('[Geofence Evaluation Error]', err.message);
    }

    // Phase 12: Process Trips
    try {
      await tripService.processLocationForTrips(userId, circleId, normalizedLocation);
    } catch (err) {
      console.error('[Trip Processing Error]', err.message);
    }

    // Phase 14: Process Driving Events
    try {
      await drivingEventService.processTelemetryPoint(userId, circleId, normalizedLocation);
    } catch (err) {
      console.error('[Driving Event Processing Error]', err.message);
    }

    userLastUpdateMap.set(userId, {
      lastMs: nowMs,
      circleId,
      timestamp,
      latitude,
      longitude,
      result: normalizedLocation,
    });

    return normalizedLocation;
  },

  /**
   * Refreshes presence / last-seen timestamp for stationary devices
   * without fabricating coordinates or creating fake movement.
   */
  async recordHeartbeat(userId, circleId = null, battery = null) {
    const db = getDb();
    const nowIso = new Date().toISOString();

    let parsedBattery = null;
    if (battery !== null && battery !== undefined) {
      try { parsedBattery = validateBattery(battery); } catch (_) {}
    }

    if (circleId) {
      assertCircleMember(circleId, userId);
      if (parsedBattery !== null) {
        db.prepare(`
          UPDATE locations
          SET updated_at = ?, online_state = 'LIVE', battery = ?
          WHERE user_id = ? AND circle_id = ?
        `).run(nowIso, parsedBattery, userId, circleId);
      } else {
        db.prepare(`
          UPDATE locations
          SET updated_at = ?, online_state = 'LIVE'
          WHERE user_id = ? AND circle_id = ?
        `).run(nowIso, userId, circleId);
      }
    } else {
      if (parsedBattery !== null) {
        db.prepare(`
          UPDATE locations
          SET updated_at = ?, online_state = 'LIVE', battery = ?
          WHERE user_id = ?
        `).run(nowIso, parsedBattery, userId);
      } else {
        db.prepare(`
          UPDATE locations
          SET updated_at = ?, online_state = 'LIVE'
          WHERE user_id = ?
        `).run(nowIso, userId);
      }
    }

    // Broadcast presence update to circle members
    if (wsBroadcaster && circleId) {
      try {
        wsBroadcaster(circleId, {
          type: 'MEMBER_PRESENCE',
          circleId,
          memberId: userId,
          onlineState: 'LIVE',
          online: true,
          lastUpdated: nowIso,
          presenceTimestamp: new Date(nowIso).getTime(),
          timestamp: new Date(nowIso).getTime(),
        }, userId);
      } catch (err) {
        console.error('[Heartbeat Broadcast Error]', err.message);
      }
    }

    return { success: true, timestamp: nowIso };
  },

  /**
   * Batch ingest multiple real location points (Phase 7.10)
   */
  async batchUpdate(userId, { circleId, locations }) {
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }
    if (!Array.isArray(locations) || locations.length === 0) {
      throw new ValidationError('locations array is required');
    }
    if (locations.length > 500) {
      throw new ValidationError('Maximum 500 locations per batch');
    }

    // Authorize
    assertCircleMember(circleId, userId);

    const db = getDb();
    const nowIso = new Date().toISOString();

    let latestPoint = null;
    let latestTime = -Infinity;

    // Validate all points first
    const validatedPoints = locations.map((pt) => {
      const { latitude, longitude } = validateCoordinates(pt.latitude, pt.longitude);
      const accuracy = validateAccuracy(pt.accuracy);
      const speed = validateSpeed(pt.speed);
      const bearing = validateBearing(pt.bearing);
      const battery = validateBattery(pt.battery);
      const altitude = typeof pt.altitude === 'number' && !isNaN(pt.altitude) ? pt.altitude : null;
      const timestamp = validateTimestamp(pt.timestamp);
      const motionState = validateMotionState(pt.motionState || pt.activity);
      const onlineState = validateOnlineState(pt.onlineState);

      const timeVal = new Date(timestamp).getTime();
      if (timeVal > latestTime) {
        latestTime = timeVal;
        latestPoint = {
          latitude,
          longitude,
          accuracy,
          speed,
          bearing,
          battery,
          altitude,
          timestamp,
          motionState,
          onlineState,
        };
      }

      return {
        id: crypto.randomUUID(),
        latitude,
        longitude,
        accuracy,
        speed,
        bearing,
        altitude,
        battery,
        timestamp,
        motionState,
        onlineState,
      };
    });

    const tx = db.transaction(() => {
      const insertHistoryStmt = db.prepare(`
        INSERT INTO location_history (
          id, user_id, circle_id, latitude, longitude, accuracy,
          timestamp, speed, bearing, altitude, battery,
          motion_state, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `);

      for (const pt of validatedPoints) {
        insertHistoryStmt.run(
          pt.id,
          userId,
          circleId,
          pt.latitude,
          pt.longitude,
          pt.accuracy,
          pt.timestamp,
          pt.speed,
          pt.bearing,
          pt.altitude,
          pt.battery,
          pt.motionState,
          nowIso
        );
      }

      if (latestPoint) {
        db.prepare(`
          INSERT INTO locations (
            id, user_id, circle_id, latitude, longitude, accuracy,
            timestamp, speed, bearing, altitude, battery,
            motion_state, online_state, created_at, updated_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          ON CONFLICT(user_id, circle_id) DO UPDATE SET
            latitude = excluded.latitude,
            longitude = excluded.longitude,
            accuracy = excluded.accuracy,
            timestamp = excluded.timestamp,
            speed = excluded.speed,
            bearing = excluded.bearing,
            altitude = excluded.altitude,
            battery = excluded.battery,
            motion_state = excluded.motion_state,
            online_state = excluded.online_state,
            updated_at = excluded.updated_at
          WHERE excluded.timestamp >= locations.timestamp
        `).run(
          crypto.randomUUID(),
          userId,
          circleId,
          latestPoint.latitude,
          latestPoint.longitude,
          latestPoint.accuracy,
          latestPoint.timestamp,
          latestPoint.speed,
          latestPoint.bearing,
          latestPoint.altitude,
          latestPoint.battery,
          latestPoint.motionState,
          latestPoint.onlineState,
          nowIso,
          nowIso
        );
      }
    });

    tx();

    // Process batch points through geofence, trip, and driving event engines
    for (const pt of validatedPoints) {
      try {
        await geofenceService.evaluateLocation(userId, circleId, pt);
        await tripService.processLocationForTrips(userId, circleId, pt);
        await drivingEventService.processTelemetryPoint(userId, circleId, pt);
      } catch (err) {
        // Continue processing batch points
      }
    }

    return {
      processed: validatedPoints.length,
      circleId,
      latestLocation: latestPoint,
    };
  },

  /**
   * Retrieves all members' current locations for a circle.
   * If a member has never reported location, latitude/longitude are null.
   */
  async getCircleLocations(requesterId, circleId) {
    assertCircleMember(circleId, requesterId);

    const db = getDb();
    const rows = db
      .prepare(`
        SELECT u.id as userId, u.name, u.email, u.phone, u.avatar_url as avatarUrl,
               cm.role, cm.status,
               l.latitude, l.longitude, l.accuracy, l.timestamp,
               l.speed, l.bearing, l.altitude, l.battery,
               l.motion_state as motionState,
               l.online_state as onlineState,
               l.updated_at as lastUpdated
        FROM circle_members cm
        JOIN users u ON cm.user_id = u.id
        LEFT JOIN locations l ON cm.circle_id = l.circle_id AND cm.user_id = l.user_id
        WHERE cm.circle_id = ? AND cm.status = 'ACTIVE'
        ORDER BY CASE cm.role WHEN 'OWNER' THEN 1 WHEN 'ADMIN' THEN 2 ELSE 3 END, u.name ASC
      `)
      .all(circleId);

    const nowMs = Date.now();
    const LIVE_THRESHOLD_MS = 2 * 60 * 1000; // 2 minutes
    const STALE_THRESHOLD_MS = 15 * 60 * 1000; // 15 minutes
    const members = rows.map((r) => {
      const hasCoords = r.latitude !== null && r.longitude !== null;
      let locState = 'OFFLINE';
      if (hasCoords) {
        const timeMs = r.timestamp ? new Date(r.timestamp).getTime() : 0;
        const diffMs = Math.max(0, nowMs - timeMs);
        if (timeMs > 0 && diffMs <= LIVE_THRESHOLD_MS) {
          locState = 'LIVE';
        } else if (timeMs > 0 && diffMs <= STALE_THRESHOLD_MS) {
          locState = 'STALE';
        } else {
          locState = 'OFFLINE';
        }
      }

      // Track network connectivity / presence separately from GPS fix age
      const lastContactMs = r.lastUpdated ? new Date(r.lastUpdated).getTime() : 0;
      const contactDiffMs = Math.max(0, nowMs - lastContactMs);
      const isSocketConnected = userOnlineChecker ? userOnlineChecker(r.userId) : false;
      const isOnline = isSocketConnected || (lastContactMs > 0 && contactDiffMs <= LIVE_THRESHOLD_MS);

      const onlineState = isOnline ? 'LIVE' : (contactDiffMs <= STALE_THRESHOLD_MS ? 'BACKGROUND' : 'OFFLINE');

      return {
        userId: r.userId,
        name: r.name,
        email: r.email || '',
        phone: r.phone || '',
        avatarUrl: r.avatarUrl || null,
        role: r.role,
        latitude: r.latitude,
        longitude: r.longitude,
        accuracy: r.accuracy,
        timestamp: r.timestamp,
        speed: r.speed ?? 0,
        bearing: r.bearing ?? 0,
        altitude: r.altitude,
        battery: r.battery ?? 100,
        motionState: r.motionState || 'STATIONARY',
        onlineState,
        locationState: locState,
        online: isOnline,
        lastUpdated: r.lastUpdated || 'No location reported',
        presenceTimestamp: lastContactMs > 0 ? lastContactMs : nowMs,
      };
    });

    return { circleId, members };
  },

  /**
   * Retrieves single user's latest location across shared active circle(s).
   */
  async getUserLocation(requesterId, targetUserId) {
    const db = getDb();

    // Verify shared active circle if querying another user
    let sharedCircles = [];
    if (requesterId === targetUserId) {
      const circles = db
        .prepare("SELECT circle_id as circleId FROM circle_members WHERE user_id = ? AND status = 'ACTIVE'")
        .all(requesterId);
      sharedCircles = circles.map((c) => c.circleId);
    } else {
      sharedCircles = assertSharedActiveCircle(requesterId, targetUserId);
    }

    if (sharedCircles.length === 0) {
      return {
        userId: targetUserId,
        latitude: null,
        longitude: null,
        locationState: 'OFFLINE',
        lastUpdated: 'No location reported',
      };
    }

    const placeholders = sharedCircles.map(() => '?').join(', ');
    const row = db
      .prepare(`
        SELECT l.latitude, l.longitude, l.accuracy, l.timestamp,
               l.speed, l.bearing, l.altitude, l.battery,
               l.motion_state as motionState, l.online_state as onlineState,
               l.updated_at as lastUpdated, l.circle_id as circleId
        FROM locations l
        WHERE l.user_id = ? AND l.circle_id IN (${placeholders})
        ORDER BY l.timestamp DESC
        LIMIT 1
      `)
      .get(targetUserId, ...sharedCircles);

    if (!row || row.latitude === null || row.longitude === null) {
      return {
        userId: targetUserId,
        latitude: null,
        longitude: null,
        locationState: 'OFFLINE',
        lastUpdated: 'No location reported',
      };
    }

    return {
      userId: targetUserId,
      circleId: row.circleId,
      latitude: row.latitude,
      longitude: row.longitude,
      accuracy: row.accuracy,
      timestamp: row.timestamp,
      speed: row.speed ?? 0,
      bearing: row.bearing ?? 0,
      altitude: row.altitude,
      battery: row.battery ?? 100,
      motionState: row.motionState || 'STATIONARY',
      onlineState: row.onlineState || 'LIVE',
      locationState: row.onlineState || 'LIVE',
      lastUpdated: row.lastUpdated,
    };
  },

  /**
   * Retrieves location history for a user (Phase 9).
   */
  async getUserLocationHistory(requesterId, targetUserId, options = {}) {
    const db = getDb();
    let sharedCircles = [];

    if (options.circleId) {
      // Must verify requester is active member of specified circle
      assertCircleMember(options.circleId, requesterId);
      if (requesterId !== targetUserId) {
        assertCircleMember(options.circleId, targetUserId);
      }
      sharedCircles = [options.circleId];
    } else {
      if (requesterId === targetUserId) {
        const circles = db
          .prepare("SELECT circle_id as circleId FROM circle_members WHERE user_id = ? AND status = 'ACTIVE'")
          .all(requesterId);
        sharedCircles = circles.map((c) => c.circleId);
      } else {
        sharedCircles = assertSharedActiveCircle(requesterId, targetUserId);
      }
    }

    if (sharedCircles.length === 0) {
      return { history: [], count: 0, limit: 50 };
    }

    // Limit validation: max 500, default 50
    let limit = 50;
    if (options.limit !== undefined && options.limit !== null) {
      const parsed = parseInt(options.limit, 10);
      if (isNaN(parsed) || parsed <= 0) {
        throw new ValidationError('Limit must be a positive integer');
      }
      if (parsed > 500) {
        throw new ValidationError('Maximum limit is 500');
      }
      limit = parsed;
    }

    // Date range validation
    let fromIso = null;
    let toIso = null;
    if (options.from) {
      fromIso = validateTimestamp(options.from);
    }
    if (options.to) {
      toIso = validateTimestamp(options.to);
    }
    if (fromIso && toIso && new Date(fromIso) > new Date(toIso)) {
      throw new ValidationError("'from' date cannot be after 'to' date");
    }

    // Order
    const order = options.order && options.order.toUpperCase() === 'ASC' ? 'ASC' : 'DESC';

    const placeholders = sharedCircles.map(() => '?').join(', ');
    const params = [targetUserId, ...sharedCircles];

    let whereClause = `user_id = ? AND circle_id IN (${placeholders})`;

    if (fromIso) {
      whereClause += ' AND timestamp >= ?';
      params.push(fromIso);
    }
    if (toIso) {
      whereClause += ' AND timestamp <= ?';
      params.push(toIso);
    }

    params.push(limit);

    const query = `
      SELECT id, user_id as userId, circle_id as circleId,
             latitude, longitude, accuracy, timestamp,
             speed, bearing, altitude, battery,
             motion_state as motionState, created_at as createdAt
      FROM location_history
      WHERE ${whereClause}
      ORDER BY timestamp ${order}
      LIMIT ?
    `;

    const rows = db.prepare(query).all(...params);

    return {
      userId: targetUserId,
      history: rows,
      count: rows.length,
      limit,
      order,
    };
  },
};
