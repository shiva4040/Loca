import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember, assertSharedActiveCircle } from '../middleware/circleAuthMiddleware.js';
import { haversineDistanceMeters } from './geofenceService.js';
import { NotFoundError, ForbiddenError, ValidationError } from '../utils/errors.js';

let wsBroadcaster = null;

export function setTripWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

// In-memory candidate trackers per (userId + ':' + circleId):
// { movementCandidate: point, stationarySinceMs: number, lastPoint: point }
const tripCandidateMap = new Map();

export const tripService = {
  /**
   * Evaluates location update for trip lifecycle (start, progress, completion).
   * Thresholds: Start >= 3.5 m/s (confirmed by 2 consecutive observations)
   *             End < 1.2 m/s for >= 180 seconds
   */
  async processLocationForTrips(userId, circleId, locationPoint) {
    if (!locationPoint || locationPoint.latitude === null || locationPoint.longitude === null) {
      return null;
    }

    const db = getDb();
    const speed = typeof locationPoint.speed === 'number' ? locationPoint.speed : 0;
    const key = `${userId}:${circleId}`;
    const nowMs = locationPoint.timestamp ? new Date(locationPoint.timestamp).getTime() : Date.now();
    const nowIso = new Date(nowMs).toISOString();

    let tracker = tripCandidateMap.get(key);
    if (!tracker) {
      tracker = { movementCandidate: null, stationarySinceMs: null, lastPoint: null };
      tripCandidateMap.set(key, tracker);
    }

    // Check if there is already an ACTIVE trip in DB for this user & circle
    const activeTrip = db.prepare(`
      SELECT id, started_at as startedAt, start_latitude as startLat, start_longitude as startLng,
             distance_meters as distanceMeters, duration_seconds as durationSeconds,
             average_speed as avgSpeed, max_speed as maxSpeed
      FROM trips
      WHERE user_id = ? AND circle_id = ? AND status = 'ACTIVE'
      LIMIT 1
    `).get(userId, circleId);

    // CASE 1: No active trip currently
    if (!activeTrip) {
      if (speed >= 3.5) {
        if (!tracker.movementCandidate) {
          // First point >= 3.5 m/s: register candidate for confirmation
          tracker.movementCandidate = { ...locationPoint, timestampMs: nowMs };
          tracker.lastPoint = locationPoint;
          return null;
        } else {
          // Second consecutive point >= 3.5 m/s: CONFIRMED TRIP START
          const tripId = crypto.randomUUID();
          const firstPoint = tracker.movementCandidate;
          const startedAt = firstPoint.timestamp || nowIso;

          db.prepare(`
            INSERT INTO trips (
              id, user_id, circle_id, started_at, start_latitude, start_longitude,
              end_latitude, end_longitude, distance_meters, duration_seconds,
              average_speed, max_speed, status, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?, ?, 'ACTIVE', ?, ?)
          `).run(
            tripId,
            userId,
            circleId,
            startedAt,
            firstPoint.latitude,
            firstPoint.longitude,
            locationPoint.latitude,
            locationPoint.longitude,
            speed,
            speed,
            nowIso,
            nowIso
          );

          // Store first two route waypoints
          const insertPt = db.prepare(`
            INSERT INTO trip_points (id, trip_id, latitude, longitude, speed, bearing, timestamp, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
          `);

          insertPt.run(crypto.randomUUID(), tripId, firstPoint.latitude, firstPoint.longitude, firstPoint.speed || 0, firstPoint.bearing || null, startedAt, nowIso);
          insertPt.run(crypto.randomUUID(), tripId, locationPoint.latitude, locationPoint.longitude, speed, locationPoint.bearing || null, nowIso, nowIso);

          tracker.movementCandidate = null;
          tracker.stationarySinceMs = null;
          tracker.lastPoint = locationPoint;

          const tripData = {
            id: tripId,
            userId,
            circleId,
            status: 'ACTIVE',
            startedAt,
            startLatitude: firstPoint.latitude,
            startLongitude: firstPoint.longitude,
            currentSpeed: speed,
            distanceMeters: 0,
            durationSeconds: 0,
          };

          if (wsBroadcaster) {
            wsBroadcaster(circleId, {
              type: 'TRIP_UPDATE',
              event: 'TRIP_STARTED',
              trip: tripData,
            });
          }

          return tripData;
        }
      } else {
        // Stationary: clear any candidate
        tracker.movementCandidate = null;
        tracker.lastPoint = locationPoint;
        return null;
      }
    }

    // CASE 2: Trip is already ACTIVE
    const tripId = activeTrip.id;
    let distanceDelta = 0;

    if (tracker.lastPoint) {
      const stepDistance = haversineDistanceMeters(
        tracker.lastPoint.latitude,
        tracker.lastPoint.longitude,
        locationPoint.latitude,
        locationPoint.longitude
      );

      // GPS noise filter: Ignore impossible jump > 70 m/s (~250 km/h)
      const timeDeltaSec = Math.max(1, (nowMs - (tracker.lastPoint.timestampMs || nowMs - 1000)) / 1000);
      const computedSpeed = stepDistance / timeDeltaSec;

      if (computedSpeed <= 70) {
        distanceDelta = stepDistance;
      }
    }

    const newDistance = Math.round((activeTrip.distanceMeters + distanceDelta) * 10) / 10;
    const startMs = new Date(activeTrip.startedAt).getTime();
    const durationSeconds = Math.max(1, Math.round((nowMs - startMs) / 1000));
    const newMaxSpeed = Math.max(activeTrip.maxSpeed, speed);
    const newAvgSpeed = Math.round((newDistance / durationSeconds) * 10) / 10;

    // Check stop threshold: speed < 1.2 m/s for >= 180 seconds (3 min)
    if (speed < 1.2) {
      if (!tracker.stationarySinceMs) {
        tracker.stationarySinceMs = nowMs;
      } else if (nowMs - tracker.stationarySinceMs >= 180000) {
        // Trip completed!
        db.prepare(`
          UPDATE trips
          SET ended_at = ?, end_latitude = ?, end_longitude = ?,
              distance_meters = ?, duration_seconds = ?, average_speed = ?,
              max_speed = ?, status = 'COMPLETED', updated_at = ?
          WHERE id = ?
        `).run(
          nowIso,
          locationPoint.latitude,
          locationPoint.longitude,
          newDistance,
          durationSeconds,
          newAvgSpeed,
          newMaxSpeed,
          nowIso,
          tripId
        );

        tracker.movementCandidate = null;
        tracker.stationarySinceMs = null;
        tracker.lastPoint = null;

        const completedTrip = {
          id: tripId,
          userId,
          circleId,
          status: 'COMPLETED',
          startedAt: activeTrip.startedAt,
          endedAt: nowIso,
          distanceMeters: newDistance,
          durationSeconds,
          averageSpeed: newAvgSpeed,
          maxSpeed: newMaxSpeed,
        };

        if (wsBroadcaster) {
          wsBroadcaster(circleId, {
            type: 'TRIP_UPDATE',
            event: 'TRIP_COMPLETED',
            trip: completedTrip,
          });
        }

        return completedTrip;
      }
    } else {
      // Moving again: reset stationary timer
      tracker.stationarySinceMs = null;
    }

    // Active trip progress update
    db.prepare(`
      UPDATE trips
      SET end_latitude = ?, end_longitude = ?, distance_meters = ?,
          duration_seconds = ?, average_speed = ?, max_speed = ?, updated_at = ?
      WHERE id = ?
    `).run(
      locationPoint.latitude,
      locationPoint.longitude,
      newDistance,
      durationSeconds,
      newAvgSpeed,
      newMaxSpeed,
      nowIso,
      tripId
    );

    // Append waypoint
    db.prepare(`
      INSERT INTO trip_points (id, trip_id, latitude, longitude, speed, bearing, timestamp, created_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?)
    `).run(
      crypto.randomUUID(),
      tripId,
      locationPoint.latitude,
      locationPoint.longitude,
      speed,
      locationPoint.bearing || null,
      nowIso,
      nowIso
    );

    tracker.lastPoint = { ...locationPoint, timestampMs: nowMs };

    return {
      id: tripId,
      userId,
      circleId,
      status: 'ACTIVE',
      distanceMeters: newDistance,
      durationSeconds,
      currentSpeed: speed,
      averageSpeed: newAvgSpeed,
      maxSpeed: newMaxSpeed,
    };
  },

  /**
   * Retrieves active in-progress trip for user.
   */
  async getActiveTrip(userId, circleId = null) {
    const db = getDb();
    let row;
    if (circleId) {
      assertCircleMember(circleId, userId);
      row = db.prepare(`
        SELECT id, user_id as userId, circle_id as circleId, started_at as startedAt,
               start_latitude as startLat, start_longitude as startLng,
               end_latitude as endLat, end_longitude as endLng,
               distance_meters as distanceMeters, duration_seconds as durationSeconds,
               average_speed as avgSpeed, max_speed as maxSpeed, status, created_at as createdAt
        FROM trips
        WHERE user_id = ? AND circle_id = ? AND status = 'ACTIVE'
        LIMIT 1
      `).get(userId, circleId);
    } else {
      row = db.prepare(`
        SELECT id, user_id as userId, circle_id as circleId, started_at as startedAt,
               start_latitude as startLat, start_longitude as startLng,
               end_latitude as endLat, end_longitude as endLng,
               distance_meters as distanceMeters, duration_seconds as durationSeconds,
               average_speed as avgSpeed, max_speed as maxSpeed, status, created_at as createdAt
        FROM trips
        WHERE user_id = ? AND status = 'ACTIVE'
        ORDER BY started_at DESC
        LIMIT 1
      `).get(userId);
    }

    if (!row) {
      return null;
    }

    return {
      ...row,
      isActive: true,
      distanceKm: Math.round((row.distanceMeters / 1000) * 10) / 10,
    };
  },

  /**
   * Retrieves trips list with filtering and circle authorization.
   */
  async getTrips(requesterId, options = {}) {
    const db = getDb();
    let circleIds = [];

    if (options.circleId) {
      assertCircleMember(options.circleId, requesterId);
      circleIds = [options.circleId];
    } else {
      const rows = db.prepare("SELECT circle_id as circleId FROM circle_members WHERE user_id = ? AND status = 'ACTIVE'").all(requesterId);
      circleIds = rows.map((r) => r.circleId);
    }

    if (circleIds.length === 0) {
      return { trips: [], count: 0 };
    }

    const targetUserId = options.userId || requesterId;
    if (targetUserId !== requesterId) {
      assertSharedActiveCircle(requesterId, targetUserId);
    }

    const placeholders = circleIds.map(() => '?').join(', ');
    const params = [targetUserId, ...circleIds];
    let whereClause = `user_id = ? AND circle_id IN (${placeholders})`;

    if (options.status) {
      whereClause += ' AND status = ?';
      params.push(options.status.toUpperCase());
    }

    if (options.from) {
      whereClause += ' AND started_at >= ?';
      params.push(new Date(options.from).toISOString());
    }

    if (options.to) {
      whereClause += ' AND started_at <= ?';
      params.push(new Date(options.to).toISOString());
    }

    const limit = Math.min(Math.max(1, parseInt(options.limit, 10) || 50), 100);
    params.push(limit);

    const trips = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, started_at as startedAt, ended_at as endedAt,
             start_latitude as startLat, start_longitude as startLng,
             end_latitude as endLat, end_longitude as endLng,
             distance_meters as distanceMeters, duration_seconds as durationSeconds,
             average_speed as avgSpeed, max_speed as maxSpeed, status, created_at as createdAt
      FROM trips
      WHERE ${whereClause}
      ORDER BY started_at DESC
      LIMIT ?
    `).all(...params);

    return {
      trips: trips.map((t) => ({
        ...t,
        isActive: t.status === 'ACTIVE',
        distanceKm: Math.round((t.distanceMeters / 1000) * 10) / 10,
        durationMinutes: Math.round(t.durationSeconds / 60),
      })),
      count: trips.length,
    };
  },

  /**
   * Retrieves single trip details including route waypoints and driving events.
   */
  async getTripById(requesterId, tripId) {
    const db = getDb();
    const trip = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, started_at as startedAt, ended_at as endedAt,
             start_latitude as startLat, start_longitude as startLng,
             end_latitude as endLat, end_longitude as endLng,
             distance_meters as distanceMeters, duration_seconds as durationSeconds,
             average_speed as avgSpeed, max_speed as maxSpeed, status, created_at as createdAt
      FROM trips
      WHERE id = ?
    `).get(tripId);

    if (!trip) {
      throw new NotFoundError('Trip not found');
    }

    // Authorize requester belongs to trip's circle
    assertCircleMember(trip.circleId, requesterId);

    // Fetch waypoints
    const waypoints = db.prepare(`
      SELECT latitude, longitude, speed, bearing, timestamp
      FROM trip_points
      WHERE trip_id = ?
      ORDER BY timestamp ASC
    `).all(tripId);

    // Fetch driving events
    const drivingEvents = db.prepare(`
      SELECT id, event_type as eventType, severity, latitude, longitude, speed, value, timestamp
      FROM driving_events
      WHERE trip_id = ?
      ORDER BY timestamp ASC
    `).all(tripId);

    return {
      trip: {
        ...trip,
        isActive: trip.status === 'ACTIVE',
        distanceKm: Math.round((trip.distanceMeters / 1000) * 10) / 10,
        waypoints,
        drivingEvents,
      },
    };
  },

  /**
   * Calculates Weekly Drive Report from actual persisted trips and events.
   */
  async getWeeklyReport(requesterId, options = {}) {
    const db = getDb();
    const targetUserId = options.userId || requesterId;
    if (targetUserId !== requesterId) {
      assertSharedActiveCircle(requesterId, targetUserId);
    }

    let circleIds = [];
    if (options.circleId) {
      assertCircleMember(options.circleId, requesterId);
      circleIds = [options.circleId];
    } else {
      const rows = db.prepare("SELECT circle_id as circleId FROM circle_members WHERE user_id = ? AND status = 'ACTIVE'").all(targetUserId);
      circleIds = rows.map((r) => r.circleId);
    }

    const weekOffset = Math.max(0, parseInt(options.weekOffset, 10) || 0);

    // Calculate start & end of selected week (Monday 00:00:00 to Sunday 23:59:59 UTC)
    const now = new Date();
    const currentDay = now.getUTCDay(); // 0 is Sunday, 1 is Monday...
    const diffToMonday = (currentDay === 0 ? -6 : 1) - currentDay;

    const startOfWeek = new Date(now);
    startOfWeek.setUTCDate(now.getUTCDate() + diffToMonday - (weekOffset * 7));
    startOfWeek.setUTCHours(0, 0, 0, 0);

    const endOfWeek = new Date(startOfWeek);
    endOfWeek.setUTCDate(startOfWeek.getUTCDate() + 6);
    endOfWeek.setUTCHours(23, 59, 59, 999);

    // Calculate previous week start & end for comparison
    const startOfPrevWeek = new Date(startOfWeek);
    startOfPrevWeek.setUTCDate(startOfWeek.getUTCDate() - 7);
    const endOfPrevWeek = new Date(startOfWeek);
    endOfPrevWeek.setUTCHours(0, 0, 0, -1);

    const startIso = startOfWeek.toISOString();
    const endIso = endOfWeek.toISOString();
    const prevStartIso = startOfPrevWeek.toISOString();
    const prevEndIso = endOfPrevWeek.toISOString();

    if (circleIds.length === 0) {
      return {
        status: 'INSUFFICIENT_DATA',
        weekOffset,
        startDate: startIso,
        endDate: endIso,
        totalDistanceKm: 0,
        totalDurationMinutes: 0,
        tripCount: 0,
        avgSpeedKmh: 0,
        events: { speeding: 0, harshAcceleration: 0, harshBraking: 0, sharpTurns: 0 },
        distractedDriving: {
          available: false,
          count: 0,
          status: 'UNAVAILABLE',
          note: 'Distracted driving detection requires hardware telematics / vehicle camera sensor input. Phone standalone sensors cannot reliably verify driver distraction.',
        },
        safetyScore: null,
        scoreTier: null,
        trends: [],
        comparison: { distanceDeltaKm: 0, tripsDelta: 0, scoreDelta: 0, prevWeekDistanceKm: 0, prevWeekTripCount: 0, prevWeekScore: null },
      };
    }

    const placeholders = circleIds.map(() => '?').join(', ');

    // Query trips for selected week
    const currentTrips = db.prepare(`
      SELECT id, distance_meters as distanceMeters, duration_seconds as durationSeconds,
             started_at as startedAt, status
      FROM trips
      WHERE user_id = ? AND circle_id IN (${placeholders})
        AND started_at >= ? AND started_at <= ?
    `).all(targetUserId, ...circleIds, startIso, endIso);

    // Query trips for previous week
    const prevTrips = db.prepare(`
      SELECT id, distance_meters as distanceMeters, duration_seconds as durationSeconds,
             started_at as startedAt, status
      FROM trips
      WHERE user_id = ? AND circle_id IN (${placeholders})
        AND started_at >= ? AND started_at <= ?
    `).all(targetUserId, ...circleIds, prevStartIso, prevEndIso);

    // Query driving events for selected week
    const currentEvents = db.prepare(`
      SELECT event_type as eventType, severity, timestamp
      FROM driving_events
      WHERE user_id = ? AND circle_id IN (${placeholders})
        AND timestamp >= ? AND timestamp <= ?
    `).all(targetUserId, ...circleIds, startIso, endIso);

    // Query driving events for previous week
    const prevEvents = db.prepare(`
      SELECT event_type as eventType, severity, timestamp
      FROM driving_events
      WHERE user_id = ? AND circle_id IN (${placeholders})
        AND timestamp >= ? AND timestamp <= ?
    `).all(targetUserId, ...circleIds, prevStartIso, prevEndIso);

    const totalDistanceMeters = currentTrips.reduce((acc, t) => acc + (t.distanceMeters || 0), 0);
    const totalDurationSeconds = currentTrips.reduce((acc, t) => acc + (t.durationSeconds || 0), 0);
    const totalDistanceKm = Math.round((totalDistanceMeters / 1000) * 10) / 10;
    const totalDurationMinutes = Math.round(totalDurationSeconds / 60);
    const tripCount = currentTrips.length;
    const avgSpeedKmh = totalDurationSeconds > 0 ? Math.round(((totalDistanceMeters / totalDurationSeconds) * 3.6) * 10) / 10 : 0;

    const prevDistanceMeters = prevTrips.reduce((acc, t) => acc + (t.distanceMeters || 0), 0);
    const prevDistanceKm = Math.round((prevDistanceMeters / 1000) * 10) / 10;
    const prevTripCount = prevTrips.length;

    // Categorize events
    let speeding = 0;
    let harshAcceleration = 0;
    let harshBraking = 0;
    let sharpTurns = 0;
    let penalty = 0;

    for (const ev of currentEvents) {
      const sev = (ev.severity || 'LOW').toUpperCase();
      if (ev.eventType === 'SPEEDING') {
        speeding++;
        penalty += (sev === 'HIGH' ? 10 : sev === 'MEDIUM' ? 6 : 3);
      } else if (ev.eventType === 'HARSH_ACCELERATION') {
        harshAcceleration++;
        penalty += (sev === 'HIGH' ? 6 : sev === 'MEDIUM' ? 4 : 2);
      } else if (ev.eventType === 'HARSH_BRAKING') {
        harshBraking++;
        penalty += (sev === 'HIGH' ? 8 : sev === 'MEDIUM' ? 5 : 3);
      } else if (ev.eventType === 'SHARP_TURN') {
        sharpTurns++;
        penalty += (sev === 'HIGH' ? 6 : sev === 'MEDIUM' ? 4 : 2);
      }
    }

    // Previous week penalty
    let prevPenalty = 0;
    for (const ev of prevEvents) {
      const sev = (ev.severity || 'LOW').toUpperCase();
      if (ev.eventType === 'SPEEDING') prevPenalty += (sev === 'HIGH' ? 10 : sev === 'MEDIUM' ? 6 : 3);
      else if (ev.eventType === 'HARSH_ACCELERATION') prevPenalty += (sev === 'HIGH' ? 6 : sev === 'MEDIUM' ? 4 : 2);
      else if (ev.eventType === 'HARSH_BRAKING') prevPenalty += (sev === 'HIGH' ? 8 : sev === 'MEDIUM' ? 5 : 3);
      else if (ev.eventType === 'SHARP_TURN') prevPenalty += (sev === 'HIGH' ? 6 : sev === 'MEDIUM' ? 4 : 2);
    }

    const hasEnoughData = tripCount > 0 && (totalDistanceMeters >= 500 || totalDurationSeconds >= 60);
    const safetyScore = hasEnoughData ? Math.max(0, Math.min(100, 100 - penalty)) : null;

    const prevHasEnough = prevTripCount > 0 && prevDistanceMeters >= 500;
    const prevSafetyScore = prevHasEnough ? Math.max(0, Math.min(100, 100 - prevPenalty)) : null;

    const scoreDelta = (safetyScore !== null && prevSafetyScore !== null) ? (safetyScore - prevSafetyScore) : 0;
    const distanceDeltaKm = Math.round((totalDistanceKm - prevDistanceKm) * 10) / 10;
    const tripsDelta = tripCount - prevTripCount;

    // Daily breakdown for trends
    const dayNames = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
    const trends = [];
    for (let i = 0; i < 7; i++) {
      const dayStart = new Date(startOfWeek);
      dayStart.setUTCDate(startOfWeek.getUTCDate() + i);
      const dayEnd = new Date(dayStart);
      dayEnd.setUTCHours(23, 59, 59, 999);

      const dayStartIso = dayStart.toISOString();
      const dayEndIso = dayEnd.toISOString();

      const dayTrips = currentTrips.filter((t) => t.startedAt >= dayStartIso && t.startedAt <= dayEndIso);
      const dayDistMeters = dayTrips.reduce((acc, t) => acc + (t.distanceMeters || 0), 0);

      trends.push({
        day: dayNames[i],
        date: dayStartIso.split('T')[0],
        trips: dayTrips.length,
        distanceKm: Math.round((dayDistMeters / 1000) * 10) / 10,
      });
    }

    return {
      status: hasEnoughData ? 'VALID' : 'INSUFFICIENT_DATA',
      weekOffset,
      startDate: startIso,
      endDate: endIso,
      totalDistanceKm,
      totalDurationMinutes,
      tripCount,
      avgSpeedKmh,
      events: {
        speeding,
        harshAcceleration,
        harshBraking,
        sharpTurns,
      },
      distractedDriving: {
        available: false,
        count: 0,
        status: 'UNAVAILABLE',
        note: 'Distracted driving detection requires hardware telematics / vehicle camera sensor input. Phone standalone sensors cannot reliably verify driver distraction.',
      },
      safetyScore,
      scoreTier: hasEnoughData ? (safetyScore >= 90 ? 'EXCELLENT' : safetyScore >= 75 ? 'GOOD' : safetyScore >= 60 ? 'FAIR' : 'NEEDS_ATTENTION') : null,
      trends,
      comparison: {
        distanceDeltaKm,
        tripsDelta,
        scoreDelta,
        prevWeekDistanceKm: prevDistanceKm,
        prevWeekTripCount: prevTripCount,
        prevWeekScore: prevSafetyScore,
      },
    };
  },
};
