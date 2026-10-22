import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember } from '../middleware/circleAuthMiddleware.js';
import { validateCoordinates, validateSpeed } from '../utils/validation.js';
import { NotFoundError, ValidationError, ForbiddenError } from '../utils/errors.js';
import { validateStateTransition, EmergencyStatus } from '../utils/stateMachine.js';
import { emergencyService } from './emergencyService.js';
import { notificationService } from './notificationService.js';

let wsBroadcaster = null;

export function setAccidentWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

export const accidentService = {
  /**
   * Ingests and validates an accident detection candidate (Phase 16).
   * Applies heuristic confidence check, idempotency/duplicate window, and initiates COUNTDOWN.
   */
  async detectAccident(userId, data) {
    if (!data || typeof data !== 'object') {
      throw new ValidationError('Accident payload is required');
    }

    const { circleId } = data;
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    assertCircleMember(circleId, userId);

    // Validate confidence
    const confidence = Number(data.confidence);
    if (isNaN(confidence) || !isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
      throw new ValidationError('Confidence must be a finite number between 0.00 and 1.00');
    }

    // Heuristic confidence threshold (>= 0.70)
    if (confidence < 0.70) {
      throw new ValidationError('Candidate confidence is below the heuristic crash threshold (0.70)');
    }

    // Validate coordinates
    let coords = { latitude: null, longitude: null };
    if (data.latitude !== null && data.latitude !== undefined && data.longitude !== null && data.longitude !== undefined) {
      coords = validateCoordinates(data.latitude, data.longitude);
    }

    const speed = data.speed !== null && data.speed !== undefined ? validateSpeed(data.speed) : null;
    const detectionType = data.detectionType || data.detection_type || 'IMPACT';
    const nowIso = new Date().toISOString();
    const detectedAt = data.timestamp ? new Date(data.timestamp).toISOString() : nowIso;
    const tripId = data.tripId || null;

    const sensorSummary = typeof data.sensorSummary === 'object' && data.sensorSummary !== null
      ? JSON.stringify(data.sensorSummary)
      : (data.sensorSummary || null);

    const db = getDb();

    // Verify tripId belongs to circle if provided
    if (tripId) {
      const trip = db.prepare('SELECT id, circle_id FROM trips WHERE id = ?').get(tripId);
      if (!trip || trip.circle_id !== circleId) {
        throw new ValidationError('Specified trip does not belong to the authorized Circle');
      }
    }

    // Duplicate protection: Check if an active/countdown accident exists for this user within 60 seconds
    const recentCutoff = new Date(Date.now() - 60000).toISOString();
    const existing = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, trip_id as tripId,
             detected_at as detectedAt, latitude, longitude, speed, confidence,
             detection_type as detectionType, sensor_summary as sensorSummary,
             status, countdown_started_at as countdownStartedAt
      FROM accident_events
      WHERE user_id = ? AND circle_id = ?
        AND status IN ('DETECTED', 'COUNTDOWN', 'ACTIVE')
        AND detected_at >= ?
      ORDER BY detected_at DESC
      LIMIT 1
    `).get(userId, circleId, recentCutoff);

    if (existing) {
      return {
        ...existing,
        isExisting: true,
        sensorSummary: existing.sensorSummary ? JSON.parse(existing.sensorSummary) : null,
      };
    }

    const accidentId = crypto.randomUUID();

    db.prepare(`
      INSERT INTO accident_events (
        id, user_id, circle_id, trip_id, detected_at, latitude, longitude,
        speed, confidence, detection_type, sensor_summary, status,
        countdown_started_at, created_at, updated_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'COUNTDOWN', ?, ?, ?)
    `).run(
      accidentId,
      userId,
      circleId,
      tripId,
      detectedAt,
      coords.latitude,
      coords.longitude,
      speed,
      confidence,
      detectionType,
      sensorSummary,
      nowIso,
      nowIso,
      nowIso
    );

    const user = db.prepare('SELECT name FROM users WHERE id = ?').get(userId);
    const userName = user ? user.name : 'A member';

    const accidentRecord = {
      id: accidentId,
      userId,
      userName,
      circleId,
      tripId,
      detectedAt,
      latitude: coords.latitude,
      longitude: coords.longitude,
      speed,
      confidence,
      detectionType,
      sensorSummary: sensorSummary ? JSON.parse(sensorSummary) : null,
      status: EmergencyStatus.COUNTDOWN,
      countdownStartedAt: nowIso,
      notice: 'Loca assistive heuristic crash detection. Not guaranteed or scientifically validated.',
    };

    // 1. Broadcast over WebSocket to authorized Circle subscribers
    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'ACCIDENT_DETECTED',
        accident: accidentRecord,
      });
    }

    // 2. Dispatch persistent notification
    await notificationService.createNotificationForCircle(circleId, {
      type: 'ACCIDENT_DETECTED',
      title: 'Possible Accident Detected',
      body: `Loca detected a possible impact for ${userName}. Emergency countdown started.`,
      entityType: 'accident',
      entityId: accidentId,
      metadata: accidentRecord,
      excludeUserId: userId,
    });

    return accidentRecord;
  },

  /**
   * User marks themselves safe ("I'M SAFE"). Cancels countdown.
   */
  async cancelAccident(userId, accidentId) {
    const db = getDb();
    const accident = db.prepare('SELECT id, user_id as userId, circle_id as circleId, status FROM accident_events WHERE id = ?').get(accidentId);

    if (!accident) {
      throw new NotFoundError('Accident event not found');
    }

    assertCircleMember(accident.circleId, userId);

    if (accident.userId !== userId) {
      throw new ForbiddenError('Only the user who experienced the accident event can confirm "I\'m Safe"');
    }

    validateStateTransition('ACCIDENT', accident.status, EmergencyStatus.CANCELLED);

    const nowIso = new Date().toISOString();
    db.prepare(`
      UPDATE accident_events
      SET status = 'CANCELLED', cancelled_at = ?, updated_at = ?
      WHERE id = ?
    `).run(nowIso, nowIso, accidentId);

    const result = {
      id: accidentId,
      status: EmergencyStatus.CANCELLED,
      cancelledAt: nowIso,
    };

    if (wsBroadcaster) {
      wsBroadcaster(accident.circleId, {
        type: 'ACCIDENT_CANCELLED',
        accidentId,
        userId,
        status: EmergencyStatus.CANCELLED,
      });
    }

    return result;
  },

  /**
   * Countdown expires without cancellation -> Transitions to ACTIVE and triggers Circle emergency.
   */
  async activateAccident(userId, accidentId) {
    const db = getDb();
    const accident = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, trip_id as tripId,
             detected_at as detectedAt, latitude, longitude, speed, status
      FROM accident_events
      WHERE id = ?
    `).get(accidentId);

    if (!accident) {
      throw new NotFoundError('Accident event not found');
    }

    assertCircleMember(accident.circleId, userId);
    validateStateTransition('ACCIDENT', accident.status, EmergencyStatus.ACTIVE);

    const nowIso = new Date().toISOString();
    db.prepare(`
      UPDATE accident_events
      SET status = 'ACTIVE', activated_at = ?, updated_at = ?
      WHERE id = ?
    `).run(nowIso, nowIso, accidentId);

    // Link into emergency system (Phase 18)
    const emergencyRecord = await emergencyService.activateAccidentEmergency(accident.userId, {
      accidentId,
      circleId: accident.circleId,
      latitude: accident.latitude,
      longitude: accident.longitude,
      speed: accident.speed,
      detectedAt: accident.detectedAt,
      tripId: accident.tripId,
    });

    const result = {
      id: accidentId,
      status: EmergencyStatus.ACTIVE,
      activatedAt: nowIso,
      emergencyId: emergencyRecord.id,
    };

    if (wsBroadcaster) {
      wsBroadcaster(accident.circleId, {
        type: 'ACCIDENT_ACTIVATED',
        accidentId,
        emergencyId: emergencyRecord.id,
        status: EmergencyStatus.ACTIVE,
      });
    }

    return result;
  },

  /**
   * Acknowledges an active accident event.
   */
  async acknowledgeAccident(userId, accidentId) {
    const db = getDb();
    const accident = db.prepare('SELECT id, circle_id as circleId, status FROM accident_events WHERE id = ?').get(accidentId);

    if (!accident) {
      throw new NotFoundError('Accident event not found');
    }

    assertCircleMember(accident.circleId, userId);
    validateStateTransition('ACCIDENT', accident.status, EmergencyStatus.ACKNOWLEDGED);

    const nowIso = new Date().toISOString();
    db.prepare(`
      UPDATE accident_events
      SET status = 'ACKNOWLEDGED', updated_at = ?
      WHERE id = ?
    `).run(nowIso, accidentId);

    return {
      id: accidentId,
      status: EmergencyStatus.ACKNOWLEDGED,
      acknowledgedBy: userId,
      updatedAt: nowIso,
    };
  },

  /**
   * Resolves an accident event.
   */
  async resolveAccident(userId, accidentId) {
    const db = getDb();
    const accident = db.prepare('SELECT id, user_id as userId, circle_id as circleId, status FROM accident_events WHERE id = ?').get(accidentId);

    if (!accident) {
      throw new NotFoundError('Accident event not found');
    }

    const membership = assertCircleMember(accident.circleId, userId);

    if (accident.userId !== userId && !['OWNER', 'ADMIN'].includes(membership.role)) {
      throw new ForbiddenError('Only the accident owner or Circle admins can resolve this accident event');
    }

    validateStateTransition('ACCIDENT', accident.status, EmergencyStatus.RESOLVED);

    const nowIso = new Date().toISOString();
    db.prepare(`
      UPDATE accident_events
      SET status = 'RESOLVED', resolved_at = ?, updated_at = ?
      WHERE id = ?
    `).run(nowIso, nowIso, accidentId);

    // Also resolve linked emergency if present
    const linkedEmergency = db.prepare("SELECT id FROM emergency_events WHERE json_extract(metadata, '$.accidentId') = ? AND status != 'RESOLVED'").get(accidentId);
    if (linkedEmergency) {
      await emergencyService.resolveEmergency(userId, linkedEmergency.id);
    }

    return {
      id: accidentId,
      status: EmergencyStatus.RESOLVED,
      resolvedBy: userId,
      resolvedAt: nowIso,
    };
  },

  /**
   * Retrieves single accident details with Circle authorization.
   */
  async getAccidentById(userId, accidentId) {
    const db = getDb();
    const row = db.prepare(`
      SELECT ae.id, ae.user_id as userId, u.name as userName,
             ae.circle_id as circleId, ae.trip_id as tripId,
             ae.detected_at as detectedAt, ae.latitude, ae.longitude, ae.speed,
             ae.confidence, ae.detection_type as detectionType,
             ae.sensor_summary as sensorSummary, ae.status,
             ae.countdown_started_at as countdownStartedAt,
             ae.activated_at as activatedAt, ae.cancelled_at as cancelledAt,
             ae.resolved_at as resolvedAt, ae.created_at as createdAt
      FROM accident_events ae
      JOIN users u ON ae.user_id = u.id
      WHERE ae.id = ?
    `).get(accidentId);

    if (!row) {
      throw new NotFoundError('Accident event not found');
    }

    assertCircleMember(row.circleId, userId);

    return {
      ...row,
      sensorSummary: row.sensorSummary ? JSON.parse(row.sensorSummary) : null,
    };
  },

  /**
   * Retrieves bounded history of accident events for authorized circle.
   */
  async getAccidentHistory(userId, options = {}) {
    const { circleId } = options;
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    assertCircleMember(circleId, userId);

    const db = getDb();
    let whereClauses = ['ae.circle_id = ?'];
    const params = [circleId];

    if (options.status) {
      whereClauses.push('ae.status = ?');
      params.push(options.status.toUpperCase());
    }

    if (options.from) {
      whereClauses.push('ae.detected_at >= ?');
      params.push(new Date(options.from).toISOString());
    }

    if (options.to) {
      whereClauses.push('ae.detected_at <= ?');
      params.push(new Date(options.to).toISOString());
    }

    const limit = Math.min(Math.max(1, parseInt(options.limit, 10) || 50), 100);
    params.push(limit);

    const rows = db.prepare(`
      SELECT ae.id, ae.user_id as userId, u.name as userName,
             ae.circle_id as circleId, ae.trip_id as tripId,
             ae.detected_at as detectedAt, ae.latitude, ae.longitude, ae.speed,
             ae.confidence, ae.detection_type as detectionType,
             ae.sensor_summary as sensorSummary, ae.status,
             ae.countdown_started_at as countdownStartedAt,
             ae.activated_at as activatedAt, ae.cancelled_at as cancelledAt,
             ae.resolved_at as resolvedAt, ae.created_at as createdAt
      FROM accident_events ae
      JOIN users u ON ae.user_id = u.id
      WHERE ${whereClauses.join(' AND ')}
      ORDER BY ae.detected_at DESC
      LIMIT ?
    `).all(...params);

    return {
      circleId,
      accidents: rows.map((r) => ({
        ...r,
        sensorSummary: r.sensorSummary ? JSON.parse(r.sensorSummary) : null,
      })),
      count: rows.length,
    };
  },
};
