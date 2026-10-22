import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember } from '../middleware/circleAuthMiddleware.js';
import { validateCoordinates } from '../utils/validation.js';
import { NotFoundError, ValidationError, ForbiddenError } from '../utils/errors.js';
import { notificationService } from './notificationService.js';
import { accidentService } from './accidentService.js';

let wsBroadcaster = null;

export function setImpactWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

const VALID_EVENT_TYPES = new Set([
  'NORMAL_MOTION',
  'MINOR_IMPACT',
  'POSSIBLE_PHONE_DROP',
  'POSSIBLE_DEVICE_DAMAGE',
  'POSSIBLE_VEHICLE_COLLISION',
  'POSSIBLE_FALL',
  'HARD_BRAKING',
  'INDETERMINATE',
]);

const VALID_USER_RESPONSES = new Set([
  'PENDING',
  'USER_SAFE',
  'NO_DAMAGE',
  'PHONE_DAMAGED',
  'NEED_HELP',
  'DISMISSED',
  'TIMEOUT',
]);

export const impactService = {
  /**
   * Records a validated phone impact or safety event (Phase 13 & 14).
   * Authenticates Circle membership, stores evidence summary, and enforces honest escalation policies.
   */
  async recordImpactEvent(userId, data) {
    if (!data || typeof data !== 'object') {
      throw new ValidationError('Impact payload is required');
    }

    const { circleId } = data;
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    assertCircleMember(circleId, userId);

    const eventType = (data.eventType || data.event_type || 'INDETERMINATE').toUpperCase();
    if (!VALID_EVENT_TYPES.has(eventType)) {
      throw new ValidationError(`Invalid eventType: ${eventType}`);
    }

    const confidenceScore = Number(data.confidenceScore ?? data.confidence ?? 0.5);
    if (isNaN(confidenceScore) || !isFinite(confidenceScore) || confidenceScore < 0.0 || confidenceScore > 1.0) {
      throw new ValidationError('Confidence score must be between 0.00 and 1.00');
    }

    const confidenceKind = (data.confidenceKind || 'HEURISTIC').toUpperCase();
    const severity = (data.severity || 'LOW').toUpperCase();
    const deviceId = data.deviceId || null;
    const nowIso = new Date().toISOString();
    const detectedAt = data.detectedAt ? new Date(data.detectedAt).toISOString() : nowIso;

    let coords = { latitude: null, longitude: null };
    if (data.latitude !== null && data.latitude !== undefined && data.longitude !== null && data.longitude !== undefined) {
      coords = validateCoordinates(data.latitude, data.longitude);
    }
    const accuracy = data.accuracy !== null && data.accuracy !== undefined ? Math.max(0, Number(data.accuracy)) : null;
    const locationTimestamp = data.locationTimestamp ? new Date(data.locationTimestamp).toISOString() : null;

    const evidenceSummary = typeof data.evidenceSummary === 'object' && data.evidenceSummary !== null
      ? JSON.stringify(data.evidenceSummary)
      : (data.evidenceSummary || null);

    const clientEventId = data.id || null;
    const db = getDb();

    // Idempotency check 1: Exact ID match if provided by client queue
    if (clientEventId) {
      const existing = db.prepare(`
        SELECT id, user_id as userId, circle_id as circleId, device_id as deviceId,
               event_type as eventType, detected_at as detectedAt, received_at as receivedAt,
               confidence_score as confidenceScore, confidence_kind as confidenceKind,
               severity, evidence_summary as evidenceSummary,
               location_latitude as latitude, location_longitude as longitude,
               location_accuracy_m as accuracy, location_timestamp as locationTimestamp,
               user_response as userResponse, escalation_status as escalationStatus,
               delivery_status as deliveryStatus
        FROM impact_events
        WHERE id = ?
      `).get(clientEventId);

      if (existing) {
        return {
          ...existing,
          isExisting: true,
          evidenceSummary: existing.evidenceSummary ? JSON.parse(existing.evidenceSummary) : null,
        };
      }
    }

    // Idempotency check 2: Deduplication window for identical event within 15 seconds
    const dedupCutoff = new Date(Date.now() - 15000).toISOString();
    const recentDuplicate = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, device_id as deviceId,
             event_type as eventType, detected_at as detectedAt, received_at as receivedAt,
             confidence_score as confidenceScore, confidence_kind as confidenceKind,
             severity, evidence_summary as evidenceSummary,
             location_latitude as latitude, location_longitude as longitude,
             location_accuracy_m as accuracy, location_timestamp as locationTimestamp,
             user_response as userResponse, escalation_status as escalationStatus,
             delivery_status as deliveryStatus
      FROM impact_events
      WHERE user_id = ? AND circle_id = ? AND event_type = ? AND detected_at >= ?
      ORDER BY detected_at DESC
      LIMIT 1
    `).get(userId, circleId, eventType, dedupCutoff);

    if (recentDuplicate) {
      return {
        ...recentDuplicate,
        isExisting: true,
        evidenceSummary: recentDuplicate.evidenceSummary ? JSON.parse(recentDuplicate.evidenceSummary) : null,
      };
    }

    const eventId = clientEventId || crypto.randomUUID();

    // Escalation policy: Drops & minor impacts do NOT trigger emergency SOS
    let initialEscalation = 'NONE';
    if (eventType === 'POSSIBLE_VEHICLE_COLLISION' && confidenceScore >= 0.70) {
      initialEscalation = 'COUNTDOWN';
    }

    db.prepare(`
      INSERT INTO impact_events (
        id, user_id, circle_id, device_id, event_type, detected_at, received_at,
        confidence_score, confidence_kind, severity, evidence_summary,
        location_latitude, location_longitude, location_accuracy_m, location_timestamp,
        user_response, escalation_status, delivery_status, created_at, updated_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, 'SYNCED', ?, ?)
    `).run(
      eventId,
      userId,
      circleId,
      deviceId,
      eventType,
      detectedAt,
      nowIso,
      confidenceScore,
      confidenceKind,
      severity,
      evidenceSummary,
      coords.latitude,
      coords.longitude,
      accuracy,
      locationTimestamp,
      initialEscalation,
      nowIso,
      nowIso
    );

    const user = db.prepare('SELECT name FROM users WHERE id = ?').get(userId);
    const userName = user ? user.name : 'A member';

    const record = {
      id: eventId,
      userId,
      userName,
      circleId,
      deviceId,
      eventType,
      detectedAt,
      receivedAt: nowIso,
      confidenceScore,
      confidenceKind,
      severity,
      evidenceSummary: evidenceSummary ? JSON.parse(evidenceSummary) : null,
      latitude: coords.latitude,
      longitude: coords.longitude,
      accuracy,
      locationTimestamp,
      userResponse: 'PENDING',
      escalationStatus: initialEscalation,
      deliveryStatus: 'SYNCED',
    };

    // WebSocket broadcast to authorized Circle
    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'IMPACT_EVENT_RECORDED',
        event: record,
      });
    }

    // Dispatch appropriate notification based on taxonomy
    if (eventType === 'POSSIBLE_VEHICLE_COLLISION') {
      await notificationService.createNotificationForCircle(circleId, {
        type: 'ACCIDENT_DETECTED',
        title: 'Possible Vehicle Collision Detected',
        body: `Loca detected sudden deceleration and impact evidence for ${userName}.`,
        entityType: 'accident',
        entityId: eventId,
        metadata: record,
        excludeUserId: userId,
      });
    } else if (eventType === 'POSSIBLE_PHONE_DROP') {
      // Gentle notification: phone drop recorded
      await notificationService.createNotificationForCircle(circleId, {
        type: 'DRIVING_EVENT',
        title: 'Phone Drop Recorded',
        body: `${userName}'s phone experienced a drop and impact.`,
        entityType: 'impact',
        entityId: eventId,
        metadata: record,
        excludeUserId: userId,
      });
    }

    return record;
  },

  /**
   * User provides confirmation/feedback on an impact event (e.g. "I'm Safe", "No Damage", "Phone Damaged").
   */
  async respondToImpactEvent(userId, eventId, responseData) {
    if (!responseData || typeof responseData !== 'object') {
      throw new ValidationError('Response payload is required');
    }

    const response = (responseData.response || responseData.userResponse || '').toUpperCase();
    if (!VALID_USER_RESPONSES.has(response)) {
      throw new ValidationError(`Invalid user response: ${response}`);
    }

    const db = getDb();
    const event = db.prepare('SELECT id, user_id as userId, circle_id as circleId, event_type as eventType, escalation_status as escalationStatus FROM impact_events WHERE id = ?').get(eventId);

    if (!event) {
      throw new NotFoundError('Impact event not found');
    }

    assertCircleMember(event.circleId, userId);

    if (event.userId !== userId) {
      throw new ForbiddenError('Only the user who experienced this event can submit safety feedback');
    }

    const nowIso = new Date().toISOString();
    let newEscalation = event.escalationStatus;
    let newEventType = event.eventType;

    if (response === 'USER_SAFE' || response === 'NO_DAMAGE' || response === 'DISMISSED') {
      newEscalation = 'CANCELLED';
    } else if (response === 'NEED_HELP') {
      newEscalation = 'ALERT_SENT';
    } else if (response === 'PHONE_DAMAGED') {
      newEventType = 'POSSIBLE_DEVICE_DAMAGE';
    }

    db.prepare(`
      UPDATE impact_events
      SET user_response = ?, escalation_status = ?, event_type = ?, updated_at = ?
      WHERE id = ?
    `).run(response, newEscalation, newEventType, nowIso, eventId);

    const updated = {
      id: eventId,
      userId,
      circleId: event.circleId,
      eventType: newEventType,
      userResponse: response,
      escalationStatus: newEscalation,
      updatedAt: nowIso,
    };

    if (wsBroadcaster) {
      wsBroadcaster(event.circleId, {
        type: 'IMPACT_EVENT_UPDATED',
        event: updated,
      });
    }

    return updated;
  },

  /**
   * Retrieves single impact event by ID with Circle authorization.
   */
  async getImpactEventById(userId, eventId) {
    const db = getDb();
    const row = db.prepare(`
      SELECT ie.id, ie.user_id as userId, u.name as userName,
             ie.circle_id as circleId, ie.device_id as deviceId,
             ie.event_type as eventType, ie.detected_at as detectedAt,
             ie.received_at as receivedAt, ie.confidence_score as confidenceScore,
             ie.confidence_kind as confidenceKind, ie.severity,
             ie.evidence_summary as evidenceSummary,
             ie.location_latitude as latitude, ie.location_longitude as longitude,
             ie.location_accuracy_m as accuracy, ie.location_timestamp as locationTimestamp,
             ie.user_response as userResponse, ie.escalation_status as escalationStatus,
             ie.delivery_status as deliveryStatus, ie.created_at as createdAt,
             ie.updated_at as updatedAt
      FROM impact_events ie
      JOIN users u ON ie.user_id = u.id
      WHERE ie.id = ?
    `).get(eventId);

    if (!row) {
      throw new NotFoundError('Impact event not found');
    }

    assertCircleMember(row.circleId, userId);

    return {
      ...row,
      evidenceSummary: row.evidenceSummary ? JSON.parse(row.evidenceSummary) : null,
    };
  },

  /**
   * Retrieves bounded history of impact events for authorized Circle.
   */
  async getImpactEvents(userId, options = {}) {
    const { circleId } = options;
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    assertCircleMember(circleId, userId);

    const db = getDb();
    const whereClauses = ['ie.circle_id = ?'];
    const params = [circleId];

    if (options.eventType) {
      whereClauses.push('ie.event_type = ?');
      params.push(options.eventType.toUpperCase());
    }

    if (options.severity) {
      whereClauses.push('ie.severity = ?');
      params.push(options.severity.toUpperCase());
    }

    if (options.userResponse) {
      whereClauses.push('ie.user_response = ?');
      params.push(options.userResponse.toUpperCase());
    }

    if (options.from) {
      whereClauses.push('ie.detected_at >= ?');
      params.push(new Date(options.from).toISOString());
    }

    if (options.to) {
      whereClauses.push('ie.detected_at <= ?');
      params.push(new Date(options.to).toISOString());
    }

    const limit = Math.min(Math.max(1, parseInt(options.limit, 10) || 50), 100);
    params.push(limit);

    const rows = db.prepare(`
      SELECT ie.id, ie.user_id as userId, u.name as userName,
             ie.circle_id as circleId, ie.device_id as deviceId,
             ie.event_type as eventType, ie.detected_at as detectedAt,
             ie.received_at as receivedAt, ie.confidence_score as confidenceScore,
             ie.confidence_kind as confidenceKind, ie.severity,
             ie.evidence_summary as evidenceSummary,
             ie.location_latitude as latitude, ie.location_longitude as longitude,
             ie.location_accuracy_m as accuracy, ie.location_timestamp as locationTimestamp,
             ie.user_response as userResponse, ie.escalation_status as escalationStatus,
             ie.delivery_status as deliveryStatus, ie.created_at as createdAt,
             ie.updated_at as updatedAt
      FROM impact_events ie
      JOIN users u ON ie.user_id = u.id
      WHERE ${whereClauses.join(' AND ')}
      ORDER BY ie.detected_at DESC
      LIMIT ?
    `).all(...params);

    return {
      circleId,
      events: rows.map((r) => ({
        ...r,
        evidenceSummary: r.evidenceSummary ? JSON.parse(r.evidenceSummary) : null,
      })),
      count: rows.length,
    };
  },
};
