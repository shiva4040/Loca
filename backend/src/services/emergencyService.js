import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember } from '../middleware/circleAuthMiddleware.js';
import { validateCoordinates, validateAccuracy } from '../utils/validation.js';
import { NotFoundError, ValidationError, ForbiddenError } from '../utils/errors.js';
import { validateStateTransition, EmergencyStatus } from '../utils/stateMachine.js';
import { notificationService } from './notificationService.js';

let wsBroadcaster = null;

export function setEmergencyWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

export const emergencyService = {
  /**
   * Triggers manual SOS emergency (Phase 17).
   * Direct activation to ACTIVE status; includes idempotency against rapid double taps.
   */
  async triggerManualSos(userId, { circleId, latitude = null, longitude = null, accuracy = null, timestamp = null, message = null }) {
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    assertCircleMember(circleId, userId);

    let coords = { latitude: null, longitude: null };
    if (latitude !== null && latitude !== undefined && longitude !== null && longitude !== undefined) {
      coords = validateCoordinates(latitude, longitude);
    }
    const safeAccuracy = accuracy !== null && accuracy !== undefined ? validateAccuracy(accuracy) : null;
    const nowIso = new Date().toISOString();
    const eventTime = timestamp ? new Date(timestamp).toISOString() : nowIso;

    const db = getDb();

    // Idempotency check: Look for recent active manual SOS within 60 seconds
    const recentCutoff = new Date(Date.now() - 60000).toISOString();
    const existing = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, type, status,
             latitude, longitude, accuracy, triggered_at as triggeredAt,
             acknowledged_at as acknowledgedAt, resolved_at as resolvedAt, metadata
      FROM emergency_events
      WHERE user_id = ? AND circle_id = ? AND type = 'MANUAL_SOS'
        AND status IN ('ACTIVE', 'ACKNOWLEDGED')
        AND triggered_at >= ?
      ORDER BY triggered_at DESC
      LIMIT 1
    `).get(userId, circleId, recentCutoff);

    if (existing) {
      return {
        ...existing,
        isExisting: true,
      };
    }

    const emergencyId = crypto.randomUUID();
    const metadataObj = {
      message: message || 'Manual SOS triggered by member',
      source: 'MANUAL_BUTTON',
    };

    db.prepare(`
      INSERT INTO emergency_events (
        id, user_id, circle_id, type, status, latitude, longitude,
        accuracy, triggered_at, metadata, created_at, updated_at
      ) VALUES (?, ?, ?, 'MANUAL_SOS', 'ACTIVE', ?, ?, ?, ?, ?, ?, ?)
    `).run(
      emergencyId,
      userId,
      circleId,
      coords.latitude,
      coords.longitude,
      safeAccuracy,
      eventTime,
      JSON.stringify(metadataObj),
      nowIso,
      nowIso
    );

    const user = db.prepare('SELECT name FROM users WHERE id = ?').get(userId);
    const userName = user ? user.name : 'A member';

    const emergencyRecord = {
      id: emergencyId,
      userId,
      userName,
      circleId,
      type: 'MANUAL_SOS',
      status: EmergencyStatus.ACTIVE,
      latitude: coords.latitude,
      longitude: coords.longitude,
      accuracy: safeAccuracy,
      triggeredAt: eventTime,
      metadata: metadataObj,
    };

    // 1. Broadcast over WebSocket to authorized Circle subscribers
    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'EMERGENCY_ALERT',
        event: 'MANUAL_SOS',
        emergency: emergencyRecord,
      });
    }

    // 2. Dispatch persistent notifications to active Circle members
    const deviceName = metadataObj.deviceName || 'Mobile Device';
    const locText = coords.latitude && coords.longitude ? `${coords.latitude.toFixed(4)}, ${coords.longitude.toFixed(4)}` : 'Location pending';
    const accText = safeAccuracy ? `±${Math.round(safeAccuracy)}m` : 'Not available';
    const formattedBody = `Member: ${userName}\nDevice: ${deviceName}\nEvent: Manual Emergency SOS\nStatus: SOS Active\nLocation: ${locText} (${accText})\nAction: Open LOCA to respond.`;

    await notificationService.createNotificationForCircle(circleId, {
      type: 'EMERGENCY_ALERT',
      title: '🚨 SOS ALERT — Emergency Triggered',
      body: formattedBody,
      entityType: 'emergency',
      entityId: emergencyId,
      metadata: emergencyRecord,
      excludeUserId: userId,
    });

    return emergencyRecord;
  },

  /**
   * Activates an emergency generated from an accident countdown expiration (Phases 16 & 18).
   */
  async activateAccidentEmergency(userId, { accidentId, circleId, latitude = null, longitude = null, accuracy = null, speed = null, detectedAt = null, tripId = null }) {
    assertCircleMember(circleId, userId);

    const db = getDb();
    const nowIso = new Date().toISOString();

    // Check if an emergency for this accident already exists
    const existing = db.prepare(`
      SELECT id, status FROM emergency_events
      WHERE circle_id = ? AND json_extract(metadata, '$.accidentId') = ?
      LIMIT 1
    `).get(circleId, accidentId);

    if (existing) {
      return existing;
    }

    const emergencyId = crypto.randomUUID();
    const metadataObj = {
      accidentId,
      tripId: tripId || null,
      speed: speed || null,
      source: 'AUTOMATIC_ACCIDENT_DETECTION',
      notice: 'Loca assistive heuristic crash detection. Not guaranteed or scientifically validated.',
    };

    db.prepare(`
      INSERT INTO emergency_events (
        id, user_id, circle_id, type, status, latitude, longitude,
        accuracy, triggered_at, metadata, created_at, updated_at
      ) VALUES (?, ?, ?, 'ACCIDENT', 'ACTIVE', ?, ?, ?, ?, ?, ?, ?)
    `).run(
      emergencyId,
      userId,
      circleId,
      latitude,
      longitude,
      accuracy,
      detectedAt || nowIso,
      JSON.stringify(metadataObj),
      nowIso,
      nowIso
    );

    const user = db.prepare('SELECT name FROM users WHERE id = ?').get(userId);
    const userName = user ? user.name : 'A member';

    const emergencyRecord = {
      id: emergencyId,
      userId,
      userName,
      circleId,
      type: 'ACCIDENT',
      status: EmergencyStatus.ACTIVE,
      latitude,
      longitude,
      accuracy,
      triggeredAt: detectedAt || nowIso,
      metadata: metadataObj,
    };

    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'EMERGENCY_ALERT',
        event: 'ACCIDENT_ACTIVATED',
        emergency: emergencyRecord,
      });
    }

    const locText = latitude && longitude ? `${latitude.toFixed(4)}, ${longitude.toFixed(4)}` : 'Location pending';
    const accText = accuracy ? `±${Math.round(accuracy)}m` : 'Not available';
    const formattedBody = `Member: ${userName}\nEvent: Possible accident detected\nStatus: SOS Escalated\nLocation: ${locText} (${accText})\nAction: Open LOCA to view map and assist.`;

    await notificationService.createNotificationForCircle(circleId, {
      type: 'EMERGENCY_ALERT',
      title: '🚨 SOS ALERT — Possible Accident Detected',
      body: formattedBody,
      entityType: 'emergency',
      entityId: emergencyId,
      metadata: emergencyRecord,
      excludeUserId: userId,
    });

    return emergencyRecord;
  },

  /**
   * Acknowledges an active emergency. Any active Circle member may acknowledge.
   */
  async acknowledgeEmergency(userId, emergencyId) {
    const db = getDb();
    const emergency = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, type, status, metadata
      FROM emergency_events
      WHERE id = ?
    `).get(emergencyId);

    if (!emergency) {
      throw new NotFoundError('Emergency event not found');
    }

    assertCircleMember(emergency.circleId, userId);
    validateStateTransition(emergency.type, emergency.status, EmergencyStatus.ACKNOWLEDGED);

    const nowIso = new Date().toISOString();
    db.prepare(`
      UPDATE emergency_events
      SET status = 'ACKNOWLEDGED', acknowledged_at = ?, updated_at = ?
      WHERE id = ?
    `).run(nowIso, nowIso, emergencyId);

    const result = {
      id: emergencyId,
      status: EmergencyStatus.ACKNOWLEDGED,
      acknowledgedBy: userId,
      acknowledgedAt: nowIso,
    };

    if (wsBroadcaster) {
      wsBroadcaster(emergency.circleId, {
        type: 'EMERGENCY_ALERT',
        event: 'EMERGENCY_ACKNOWLEDGED',
        emergencyId,
        acknowledgedBy: userId,
        status: EmergencyStatus.ACKNOWLEDGED,
      });
    }

    return result;
  },

  /**
   * Resolves an emergency. Initiator or Circle owner/admin can resolve.
   */
  async resolveEmergency(userId, emergencyId) {
    const db = getDb();
    const emergency = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, type, status, metadata
      FROM emergency_events
      WHERE id = ?
    `).get(emergencyId);

    if (!emergency) {
      throw new NotFoundError('Emergency event not found');
    }

    const membership = assertCircleMember(emergency.circleId, userId);

    // Permission check: Initiator, or Owner/Admin of Circle can resolve
    if (emergency.userId !== userId && !['OWNER', 'ADMIN'].includes(membership.role)) {
      throw new ForbiddenError('Only the emergency initiator or Circle admins can resolve this emergency');
    }

    validateStateTransition(emergency.type, emergency.status, EmergencyStatus.RESOLVED);

    const nowIso = new Date().toISOString();
    db.prepare(`
      UPDATE emergency_events
      SET status = 'RESOLVED', resolved_at = ?, updated_at = ?
      WHERE id = ?
    `).run(nowIso, nowIso, emergencyId);

    const result = {
      id: emergencyId,
      status: EmergencyStatus.RESOLVED,
      resolvedBy: userId,
      resolvedAt: nowIso,
    };

    if (wsBroadcaster) {
      wsBroadcaster(emergency.circleId, {
        type: 'EMERGENCY_RESOLVED',
        emergencyId,
        resolvedBy: userId,
        status: EmergencyStatus.RESOLVED,
      });
    }

    await notificationService.createNotificationForCircle(emergency.circleId, {
      type: 'EMERGENCY_RESOLVED',
      title: 'Emergency Resolved',
      body: 'The active emergency has been marked resolved.',
      entityType: 'emergency',
      entityId: emergencyId,
    });

    return result;
  },

  /**
   * Marks an emergency as FAILED if backend/delivery fails.
   */
  async failEmergency(userId, emergencyId, reason = 'Operation failed') {
    const db = getDb();
    const emergency = db.prepare('SELECT id, user_id as userId, circle_id as circleId, type, status FROM emergency_events WHERE id = ?').get(emergencyId);

    if (!emergency) {
      throw new NotFoundError('Emergency event not found');
    }

    assertCircleMember(emergency.circleId, userId);
    validateStateTransition(emergency.type, emergency.status, EmergencyStatus.FAILED);

    const nowIso = new Date().toISOString();
    db.prepare(`
      UPDATE emergency_events
      SET status = 'FAILED', failure_reason = ?, updated_at = ?
      WHERE id = ?
    `).run(reason, nowIso, emergencyId);

    return {
      id: emergencyId,
      status: EmergencyStatus.FAILED,
      failureReason: reason,
      updatedAt: nowIso,
    };
  },

  /**
   * Retrieves single emergency record with circle authorization.
   */
  async getEmergencyById(userId, emergencyId) {
    const db = getDb();
    const row = db.prepare(`
      SELECT ee.id, ee.user_id as userId, u.name as userName,
             ee.circle_id as circleId, ee.type, ee.status,
             ee.latitude, ee.longitude, ee.accuracy,
             ee.triggered_at as triggeredAt, ee.acknowledged_at as acknowledgedAt,
             ee.resolved_at as resolvedAt, ee.failure_reason as failureReason,
             ee.metadata, ee.created_at as createdAt
      FROM emergency_events ee
      JOIN users u ON ee.user_id = u.id
      WHERE ee.id = ?
    `).get(emergencyId);

    if (!row) {
      throw new NotFoundError('Emergency event not found');
    }

    assertCircleMember(row.circleId, userId);

    return {
      ...row,
      metadata: row.metadata ? JSON.parse(row.metadata) : null,
    };
  },

  /**
   * Retrieves bounded history of emergencies for authorized circle.
   */
  async getEmergencyHistory(userId, options = {}) {
    const { circleId } = options;
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    assertCircleMember(circleId, userId);

    const db = getDb();
    let whereClauses = ['ee.circle_id = ?'];
    const params = [circleId];

    if (options.status) {
      whereClauses.push('ee.status = ?');
      params.push(options.status.toUpperCase());
    }

    if (options.type) {
      whereClauses.push('ee.type = ?');
      params.push(options.type.toUpperCase());
    }

    if (options.from) {
      whereClauses.push('ee.triggered_at >= ?');
      params.push(new Date(options.from).toISOString());
    }

    if (options.to) {
      whereClauses.push('ee.triggered_at <= ?');
      params.push(new Date(options.to).toISOString());
    }

    const limit = Math.min(Math.max(1, parseInt(options.limit, 10) || 50), 100);
    params.push(limit);

    const rows = db.prepare(`
      SELECT ee.id, ee.user_id as userId, u.name as userName,
             ee.circle_id as circleId, ee.type, ee.status,
             ee.latitude, ee.longitude, ee.accuracy,
             ee.triggered_at as triggeredAt, ee.acknowledged_at as acknowledgedAt,
             ee.resolved_at as resolvedAt, ee.failure_reason as failureReason,
             ee.metadata, ee.created_at as createdAt
      FROM emergency_events ee
      JOIN users u ON ee.user_id = u.id
      WHERE ${whereClauses.join(' AND ')}
      ORDER BY ee.triggered_at DESC
      LIMIT ?
    `).all(...params);

    return {
      circleId,
      emergencies: rows.map((r) => ({
        ...r,
        metadata: r.metadata ? JSON.parse(r.metadata) : null,
      })),
      count: rows.length,
    };
  },
};
