import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember } from '../middleware/circleAuthMiddleware.js';
import { validateCoordinates, validateRadius } from '../utils/validation.js';
import { NotFoundError, ForbiddenError, ValidationError } from '../utils/errors.js';

let wsBroadcaster = null;

export function setGeofenceWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

/**
 * Calculates geographic distance in meters between two lat/lng coordinates using Haversine formula.
 */
export function haversineDistanceMeters(lat1, lon1, lat2, lon2) {
  const R = 6371000; // Earth's radius in meters
  const toRad = (deg) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return R * c;
}

export const geofenceService = {
  /**
   * Configures or creates a geofence for a place.
   */
  async createOrUpdateGeofence(userId, { placeId, circleId, radius, enabled = 1 }) {
    if (!placeId) throw new ValidationError('placeId is required');
    if (!circleId) throw new ValidationError('circleId is required');

    assertCircleMember(circleId, userId);

    const db = getDb();
    const place = db.prepare('SELECT id, circle_id, radius FROM places WHERE id = ?').get(placeId);
    if (!place) {
      throw new NotFoundError('Place not found');
    }
    if (place.circle_id !== circleId) {
      throw new ForbiddenError('Place does not belong to the specified circle');
    }

    const validRadius = radius !== undefined ? validateRadius(radius) : place.radius;
    const isEnabled = enabled === 1 || enabled === true ? 1 : 0;
    const nowIso = new Date().toISOString();

    const existing = db.prepare('SELECT id FROM geofences WHERE place_id = ?').get(placeId);
    let geofenceId;

    if (existing) {
      geofenceId = existing.id;
      db.prepare(`
        UPDATE geofences
        SET radius = ?, enabled = ?, updated_at = ?
        WHERE id = ?
      `).run(validRadius, isEnabled, nowIso, geofenceId);
    } else {
      geofenceId = crypto.randomUUID();
      db.prepare(`
        INSERT INTO geofences (id, place_id, circle_id, enabled, radius, created_at, updated_at)
        VALUES (?, ?, ?, ?, ?, ?, ?)
      `).run(geofenceId, placeId, circleId, isEnabled, validRadius, nowIso, nowIso);
    }

    return {
      id: geofenceId,
      placeId,
      circleId,
      enabled: isEnabled === 1,
      radius: validRadius,
      updatedAt: nowIso,
    };
  },

  /**
   * Retrieves all geofences for a circle.
   */
  async getCircleGeofences(userId, circleId) {
    assertCircleMember(circleId, userId);

    const db = getDb();
    const rows = db.prepare(`
      SELECT g.id, g.place_id as placeId, g.circle_id as circleId, g.enabled, g.radius,
             p.name as placeName, p.type as placeType, p.latitude, p.longitude, p.address,
             gs.state as userState, gs.last_evaluated_at as lastEvaluatedAt
      FROM geofences g
      JOIN places p ON g.place_id = p.id
      LEFT JOIN geofence_states gs ON g.id = gs.geofence_id AND gs.user_id = ?
      WHERE g.circle_id = ?
      ORDER BY g.created_at DESC
    `).all(userId, circleId);

    return {
      circleId,
      geofences: rows.map((r) => ({
        id: r.id,
        placeId: r.placeId,
        circleId: r.circleId,
        placeName: r.placeName,
        placeType: r.placeType,
        latitude: r.latitude,
        longitude: r.longitude,
        address: r.address,
        radius: r.radius,
        radiusMeters: r.radius,
        enabled: r.enabled === 1,
        currentState: r.userState || 'UNKNOWN',
        lastEvaluatedAt: r.lastEvaluatedAt,
      })),
    };
  },

  /**
   * Toggles or updates a geofence.
   */
  async updateGeofence(userId, geofenceId, updates) {
    const db = getDb();
    const geofence = db.prepare('SELECT id, circle_id, place_id, radius, enabled FROM geofences WHERE id = ?').get(geofenceId);
    if (!geofence) {
      throw new NotFoundError('Geofence not found');
    }

    assertCircleMember(geofence.circle_id, userId);

    const setClauses = [];
    const values = [];

    if ('enabled' in updates) {
      const isEnabled = updates.enabled === 1 || updates.enabled === true ? 1 : 0;
      setClauses.push('enabled = ?');
      values.push(isEnabled);
    }

    if ('radius' in updates) {
      const validRadius = validateRadius(updates.radius);
      setClauses.push('radius = ?');
      values.push(validRadius);
      // Also update place radius to maintain single authoritative radius
      db.prepare('UPDATE places SET radius = ? WHERE id = ?').run(validRadius, geofence.place_id);
    }

    if (setClauses.length === 0) {
      throw new ValidationError('No valid update fields provided');
    }

    const nowIso = new Date().toISOString();
    setClauses.push('updated_at = ?');
    values.push(nowIso);
    values.push(geofenceId);

    db.prepare(`UPDATE geofences SET ${setClauses.join(', ')} WHERE id = ?`).run(...values);

    const updated = db.prepare('SELECT id, place_id as placeId, circle_id as circleId, enabled, radius, updated_at as updatedAt FROM geofences WHERE id = ?').get(geofenceId);
    return {
      ...updated,
      enabled: updated.enabled === 1,
      radiusMeters: updated.radius,
    };
  },

  /**
   * Evaluates geofences for a location point and generates transition events.
   * Employs hysteresis boundary margin and GPS accuracy protection to prevent jitter.
   */
  async evaluateLocation(userId, circleId, locationPoint) {
    if (!locationPoint || locationPoint.latitude === null || locationPoint.longitude === null) {
      return [];
    }

    const db = getDb();

    // Query active geofences for this circle joined with places
    const geofences = db.prepare(`
      SELECT g.id as geofenceId, g.radius, g.place_id as placeId,
             p.name as placeName, p.latitude, p.longitude,
             gs.state as previousState, gs.id as stateId
      FROM geofences g
      JOIN places p ON g.place_id = p.id
      LEFT JOIN geofence_states gs ON g.id = gs.geofence_id AND gs.user_id = ?
      WHERE g.circle_id = ? AND g.enabled = 1
    `).all(userId, circleId);

    const generatedEvents = [];
    const nowIso = new Date().toISOString();

    for (const gf of geofences) {
      const distance = haversineDistanceMeters(
        locationPoint.latitude,
        locationPoint.longitude,
        gf.latitude,
        gf.longitude
      );

      // GPS Accuracy guard: If uncertainty is excessively large compared to radius, avoid false triggering
      if (locationPoint.accuracy && locationPoint.accuracy > 100 && locationPoint.accuracy > gf.radius) {
        continue;
      }

      // Hysteresis boundary margin: 10% of radius or 15 meters, whichever is smaller
      const margin = Math.min(15, gf.radius * 0.1);
      const prevState = gf.previousState || 'UNKNOWN';

      let nextState = prevState;
      let eventType = null;

      if (prevState === 'UNKNOWN') {
        // First observation: establish baseline without generating false enter event
        nextState = distance <= gf.radius ? 'INSIDE' : 'OUTSIDE';
      } else if (prevState === 'OUTSIDE') {
        // Entering requires crossing inside radius - margin
        if (distance <= gf.radius - margin) {
          nextState = 'INSIDE';
          eventType = 'PLACE_ENTER';
        }
      } else if (prevState === 'INSIDE') {
        // Exiting requires crossing outside radius + margin
        if (distance > gf.radius + margin) {
          nextState = 'OUTSIDE';
          eventType = 'PLACE_EXIT';
        }
      }

      // Record state update if state changed or was unknown
      if (nextState !== prevState || !gf.stateId) {
        db.prepare(`
          INSERT INTO geofence_states (id, geofence_id, user_id, circle_id, state, last_evaluated_at)
          VALUES (?, ?, ?, ?, ?, ?)
          ON CONFLICT(geofence_id, user_id) DO UPDATE SET
            state = excluded.state,
            last_evaluated_at = excluded.last_evaluated_at
        `).run(
          gf.stateId || crypto.randomUUID(),
          gf.geofenceId,
          userId,
          circleId,
          nextState,
          nowIso
        );
      }

        // Record event and broadcast if boundary transition occurred
      if (eventType) {
        const eventId = crypto.randomUUID();
        db.prepare(`
          INSERT INTO geofence_events (
            id, geofence_id, place_id, circle_id, user_id,
            event_type, latitude, longitude, distance, accuracy, timestamp, created_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        `).run(
          eventId,
          gf.geofenceId,
          gf.placeId,
          circleId,
          userId,
          eventType,
          locationPoint.latitude,
          locationPoint.longitude,
          Math.round(distance),
          locationPoint.accuracy || null,
          locationPoint.timestamp || nowIso,
          nowIso
        );

        // Manage place visit lifecycle
        let activeVisitId = null;
        if (eventType === 'PLACE_ENTER') {
          const existingActiveVisit = db.prepare(`
            SELECT id FROM place_visits
            WHERE place_id = ? AND user_id = ? AND visit_status = 'ACTIVE'
          `).get(gf.placeId, userId);

          if (!existingActiveVisit) {
            activeVisitId = crypto.randomUUID();
            const evidence = JSON.stringify({
              latitude: locationPoint.latitude,
              longitude: locationPoint.longitude,
              accuracy: locationPoint.accuracy || null,
              distance: Math.round(distance),
            });
            db.prepare(`
              INSERT INTO place_visits (
                id, place_id, circle_id, user_id, arrival_at,
                entry_confidence, location_evidence, event_source, visit_status, created_at, updated_at
              ) VALUES (?, ?, ?, ?, ?, ?, ?, 'GPS', 'ACTIVE', ?, ?)
            `).run(
              activeVisitId,
              gf.placeId,
              circleId,
              userId,
              locationPoint.timestamp || nowIso,
              0.95,
              evidence,
              nowIso,
              nowIso
            );
          } else {
            activeVisitId = existingActiveVisit.id;
          }
        } else if (eventType === 'PLACE_EXIT') {
          const activeVisit = db.prepare(`
            SELECT id, arrival_at FROM place_visits
            WHERE place_id = ? AND user_id = ? AND visit_status = 'ACTIVE'
            ORDER BY arrival_at DESC LIMIT 1
          `).get(gf.placeId, userId);

          if (activeVisit) {
            activeVisitId = activeVisit.id;
            const arrivalMs = new Date(activeVisit.arrival_at).getTime();
            const departureTime = locationPoint.timestamp || nowIso;
            const departureMs = new Date(departureTime).getTime();
            const rawDiffSec = (departureMs - arrivalMs) / 1000;
            const durationSec = Math.max(0, Math.round(rawDiffSec));

            let visitStatus = 'COMPLETED';
            let exitConfidence = 0.95;
            let trackingGapMinutes = 0;

            if (rawDiffSec < 0) {
              // Out-of-order timestamp or clock anomaly: mark as UNCERTAIN
              visitStatus = 'UNCERTAIN';
              exitConfidence = 0.50;
            } else if (rawDiffSec > 12 * 3600) {
              // Prolonged tracking gap (> 12 hours without active observation)
              visitStatus = 'INTERRUPTED';
              exitConfidence = 0.60;
              trackingGapMinutes = Math.round(rawDiffSec / 60);
            }

            db.prepare(`
              UPDATE place_visits
              SET departure_at = ?, duration_seconds = ?, exit_confidence = ?,
                  tracking_gap_minutes = ?, visit_status = ?, updated_at = ?
              WHERE id = ?
            `).run(departureTime, durationSec, exitConfidence, trackingGapMinutes, visitStatus, nowIso, activeVisit.id);
          }
        }

        const eventData = {
          id: eventId,
          geofenceId: gf.geofenceId,
          placeId: gf.placeId,
          placeName: gf.placeName,
          circleId,
          userId,
          eventType,
          distance: Math.round(distance),
          latitude: locationPoint.latitude,
          longitude: locationPoint.longitude,
          accuracy: locationPoint.accuracy || null,
          timestamp: locationPoint.timestamp || nowIso,
          visitId: activeVisitId,
        };

        generatedEvents.push(eventData);

        // Broadcast over WebSocket if available
        if (wsBroadcaster) {
          wsBroadcaster(circleId, {
            type: 'PLACE_ALERT',
            event: eventType,
            ...eventData,
          });
        }
      }
    }

    return generatedEvents;
  },

  /**
   * Retrieves recent geofence events for a circle.
   */
  async getGeofenceEvents(userId, circleId, limit = 50) {
    assertCircleMember(circleId, userId);

    const safeLimit = Math.min(Math.max(1, parseInt(limit, 10) || 50), 200);
    const db = getDb();
    const rows = db.prepare(`
      SELECT ge.id, ge.geofence_id as geofenceId, ge.place_id as placeId,
             ge.circle_id as circleId, ge.user_id as userId, u.name as userName,
             p.name as placeName, ge.event_type as eventType,
             ge.latitude, ge.longitude, ge.distance, ge.accuracy, ge.timestamp, ge.created_at as createdAt
      FROM geofence_events ge
      JOIN places p ON ge.place_id = p.id
      JOIN users u ON ge.user_id = u.id
      WHERE ge.circle_id = ?
      ORDER BY ge.timestamp DESC
      LIMIT ?
    `).all(circleId, safeLimit);

    return { circleId, events: rows };
  },

  /**
   * Retrieves recorded visits and dwell durations for a circle with optional member/place filtering.
   */
  async getPlaceVisits(userId, circleId, options = {}) {
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }
    assertCircleMember(circleId, userId);

    const safeLimit = Math.min(Math.max(1, parseInt(options.limit, 10) || 50), 200);
    const safeOffset = Math.max(0, parseInt(options.offset, 10) || 0);
    const db = getDb();

    let query = `
      SELECT pv.id, pv.place_id as placeId, pv.circle_id as circleId, pv.user_id as userId,
             u.name as userName, p.name as placeName, p.type as placeType,
             pv.arrival_at as arrivalAt, pv.departure_at as departureAt,
             pv.duration_seconds as durationSeconds, pv.entry_confidence as entryConfidence,
             pv.exit_confidence as exitConfidence, pv.location_evidence as locationEvidence,
             pv.tracking_gap_minutes as trackingGapMinutes, pv.visit_status as visitStatus,
             pv.created_at as createdAt
      FROM place_visits pv
      JOIN places p ON pv.place_id = p.id
      JOIN users u ON pv.user_id = u.id
      WHERE pv.circle_id = ?
    `;
    const params = [circleId];

    if (options.memberId || options.userId) {
      query += ` AND pv.user_id = ?`;
      params.push(options.memberId || options.userId);
    }
    if (options.placeId) {
      query += ` AND pv.place_id = ?`;
      params.push(options.placeId);
    }
    if (options.status) {
      const normalizedStatus = String(options.status).toUpperCase();
      const validStatuses = ['ACTIVE', 'COMPLETED', 'INTERRUPTED', 'UNCERTAIN'];
      if (!validStatuses.includes(normalizedStatus)) {
        throw new ValidationError(`Invalid status. Must be one of: ${validStatuses.join(', ')}`);
      }
      query += ` AND pv.visit_status = ?`;
      params.push(normalizedStatus);
    }
    if (options.from) {
      query += ` AND pv.arrival_at >= ?`;
      params.push(options.from);
    }
    if (options.to) {
      query += ` AND pv.arrival_at <= ?`;
      params.push(options.to);
    }

    query += ` ORDER BY pv.arrival_at DESC LIMIT ? OFFSET ?`;
    params.push(safeLimit, safeOffset);

    const visits = db.prepare(query).all(...params);
    return { circleId, count: visits.length, offset: safeOffset, limit: safeLimit, visits };
  },
};
