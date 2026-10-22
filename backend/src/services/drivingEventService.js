import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember, assertSharedActiveCircle } from '../middleware/circleAuthMiddleware.js';
import { NotFoundError, ValidationError } from '../utils/errors.js';

let wsBroadcaster = null;

export function setDrivingEventWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

// In-memory state tracking per user:
// userId -> { lastPoint: { speed, bearing, timestampMs }, lastEventTimes: Map<eventType, number> }
const userDrivingStateMap = new Map();

export const drivingEventService = {
  /**
   * Processes a location/telemetry point and detects heuristic driving events.
   */
  async processTelemetryPoint(userId, circleId, point) {
    if (!point || point.speed === null || point.speed === undefined) {
      return [];
    }

    const currentSpeed = Number(point.speed);
    const nowMs = point.timestamp ? new Date(point.timestamp).getTime() : Date.now();
    const nowIso = new Date(nowMs).toISOString();

    let state = userDrivingStateMap.get(userId);
    if (!state) {
      state = { lastPoint: null, lastEventTimes: new Map() };
      userDrivingStateMap.set(userId, state);
    }

    const eventsToCreate = [];
    const prev = state.lastPoint;

    // Look up active trip if any for (userId, circleId)
    const db = getDb();
    const activeTrip = db
      .prepare("SELECT id FROM trips WHERE user_id = ? AND circle_id = ? AND status = 'ACTIVE' LIMIT 1")
      .get(userId, circleId);
    const tripId = activeTrip ? activeTrip.id : null;

    // Helper to check 5-second debouncing cooldown
    const canEmit = (eventType) => {
      const lastTime = state.lastEventTimes.get(eventType) || 0;
      if (nowMs - lastTime < 5000) {
        return false;
      }
      return true;
    };

    // 1. SPEEDING (Application threshold >= 25.0 m/s (~90 km/h))
    if (currentSpeed >= 25.0 && canEmit('SPEEDING')) {
      let severity = 'LOW';
      if (currentSpeed >= 36.0) severity = 'HIGH';
      else if (currentSpeed >= 30.0) severity = 'MEDIUM';

      eventsToCreate.push({
        eventType: 'SPEEDING',
        severity,
        value: Math.round(currentSpeed * 3.6), // in km/h
        threshold: 90,
        metadata: JSON.stringify({ speedMps: currentSpeed, speedKmh: Math.round(currentSpeed * 3.6) }),
      });
      state.lastEventTimes.set('SPEEDING', nowMs);
    }

    // Dynamic checks comparing with previous point
    if (prev && prev.timestampMs && nowMs > prev.timestampMs) {
      const deltaT = (nowMs - prev.timestampMs) / 1000;

      // Only check acceleration/braking if deltaT is between 0.2s and 10s (plausible consecutive GPS points)
      if (deltaT >= 0.2 && deltaT <= 10.0) {
        const deltaV = currentSpeed - prev.speed;
        const accel = deltaV / deltaT;

        // 2. HARSH ACCELERATION (accel >= 3.0 m/s^2)
        if (accel >= 3.0 && canEmit('HARSH_ACCELERATION')) {
          let severity = 'LOW';
          if (accel >= 5.5) severity = 'HIGH';
          else if (accel >= 4.0) severity = 'MEDIUM';

          eventsToCreate.push({
            eventType: 'HARSH_ACCELERATION',
            severity,
            value: Math.round(accel * 10) / 10,
            threshold: 3.0,
            metadata: JSON.stringify({ accelerationMps2: Math.round(accel * 10) / 10, deltaSec: deltaT }),
          });
          state.lastEventTimes.set('HARSH_ACCELERATION', nowMs);
        }

        // 3. HARSH BRAKING (decel >= 3.5 m/s^2)
        const decel = -accel;
        if (decel >= 3.5 && canEmit('HARSH_BRAKING')) {
          let severity = 'LOW';
          if (decel >= 6.5) severity = 'HIGH';
          else if (decel >= 4.8) severity = 'MEDIUM';

          eventsToCreate.push({
            eventType: 'HARSH_BRAKING',
            severity,
            value: Math.round(decel * 10) / 10,
            threshold: 3.5,
            metadata: JSON.stringify({ decelerationMps2: Math.round(decel * 10) / 10, deltaSec: deltaT }),
          });
          state.lastEventTimes.set('HARSH_BRAKING', nowMs);
        }
      }

      // 4. SHARP TURN (Bearing wrap-around delta check while moving at >= 5.0 m/s (~18 km/h))
      if (
        currentSpeed >= 5.0 &&
        point.bearing !== null &&
        point.bearing !== undefined &&
        prev.bearing !== null &&
        prev.bearing !== undefined &&
        canEmit('SHARP_TURN')
      ) {
        const deltaT = (nowMs - prev.timestampMs) / 1000;
        if (deltaT >= 0.2 && deltaT <= 10.0) {
          // Normalize angle difference across 0/360 boundary
          const diff = ((point.bearing - prev.bearing + 540) % 360) - 180;
          const turnRate = Math.abs(diff) / deltaT; // degrees per second

          if (turnRate >= 25.0) {
            let severity = 'LOW';
            if (turnRate >= 50.0) severity = 'HIGH';
            else if (turnRate >= 35.0) severity = 'MEDIUM';

            eventsToCreate.push({
              eventType: 'SHARP_TURN',
              severity,
              value: Math.round(turnRate),
              threshold: 25.0,
              metadata: JSON.stringify({ turnRateDegPerSec: Math.round(turnRate), angleDiff: Math.round(diff) }),
            });
            state.lastEventTimes.set('SHARP_TURN', nowMs);
          }
        }
      }
    }

    state.lastPoint = {
      speed: currentSpeed,
      bearing: point.bearing !== null && point.bearing !== undefined ? point.bearing : null,
      timestampMs: nowMs,
    };

    // Persist and broadcast detected events
    const savedEvents = [];
    for (const ev of eventsToCreate) {
      const eventId = crypto.randomUUID();
      db.prepare(`
        INSERT INTO driving_events (
          id, user_id, circle_id, trip_id, timestamp, event_type,
          severity, latitude, longitude, speed, value, threshold, metadata, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).run(
        eventId,
        userId,
        circleId,
        tripId,
        nowIso,
        ev.eventType,
        ev.severity,
        point.latitude || null,
        point.longitude || null,
        currentSpeed,
        ev.value,
        ev.threshold,
        ev.metadata,
        nowIso
      );

      const record = {
        id: eventId,
        userId,
        circleId,
        tripId,
        timestamp: nowIso,
        eventType: ev.eventType,
        severity: ev.severity,
        speed: currentSpeed,
        value: ev.value,
        latitude: point.latitude || null,
        longitude: point.longitude || null,
      };

      savedEvents.push(record);

      if (wsBroadcaster) {
        wsBroadcaster(circleId, {
          type: 'DRIVING_EVENT',
          event: record,
        });
      }
    }

    return savedEvents;
  },

  /**
   * Retrieves driving events for a specific trip.
   */
  async getTripDrivingEvents(requesterId, tripId) {
    const db = getDb();
    const trip = db.prepare('SELECT id, circle_id as circleId FROM trips WHERE id = ?').get(tripId);
    if (!trip) {
      throw new NotFoundError('Trip not found');
    }

    assertCircleMember(trip.circleId, requesterId);

    const rows = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, trip_id as tripId,
             timestamp, event_type as eventType, severity,
             latitude, longitude, speed, value, threshold, created_at as createdAt
      FROM driving_events
      WHERE trip_id = ?
      ORDER BY timestamp ASC
    `).all(tripId);

    return { tripId, drivingEvents: rows };
  },

  /**
   * Retrieves driving events for a user across authorized circles.
   */
  async getUserDrivingEvents(requesterId, targetUserId, options = {}) {
    const db = getDb();
    let circleIds = [];

    if (options.circleId) {
      assertCircleMember(options.circleId, requesterId);
      if (requesterId !== targetUserId) {
        assertCircleMember(options.circleId, targetUserId);
      }
      circleIds = [options.circleId];
    } else {
      if (requesterId === targetUserId) {
        const rows = db.prepare("SELECT circle_id as circleId FROM circle_members WHERE user_id = ? AND status = 'ACTIVE'").all(requesterId);
        circleIds = rows.map((r) => r.circleId);
      } else {
        circleIds = assertSharedActiveCircle(requesterId, targetUserId);
      }
    }

    if (circleIds.length === 0) {
      return { drivingEvents: [], count: 0 };
    }

    const placeholders = circleIds.map(() => '?').join(', ');
    const params = [targetUserId, ...circleIds];
    let whereClause = `user_id = ? AND circle_id IN (${placeholders})`;

    if (options.type) {
      whereClause += ' AND event_type = ?';
      params.push(options.type.toUpperCase());
    }

    if (options.severity) {
      whereClause += ' AND severity = ?';
      params.push(options.severity.toUpperCase());
    }

    if (options.from) {
      whereClause += ' AND timestamp >= ?';
      params.push(new Date(options.from).toISOString());
    }

    if (options.to) {
      whereClause += ' AND timestamp <= ?';
      params.push(new Date(options.to).toISOString());
    }

    const limit = Math.min(Math.max(1, parseInt(options.limit, 10) || 50), 200);
    params.push(limit);

    const rows = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, trip_id as tripId,
             timestamp, event_type as eventType, severity,
             latitude, longitude, speed, value, threshold, created_at as createdAt
      FROM driving_events
      WHERE ${whereClause}
      ORDER BY timestamp DESC
      LIMIT ?
    `).all(...params);

    return {
      userId: targetUserId,
      drivingEvents: rows,
      count: rows.length,
    };
  },
};
