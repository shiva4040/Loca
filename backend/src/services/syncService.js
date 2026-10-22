import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember } from '../middleware/circleAuthMiddleware.js';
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
import { accidentService } from './accidentService.js';
import { emergencyService } from './emergencyService.js';
import { telemetryService } from './telemetryService.js';

export const syncService = {
  /**
   * Processes a batch of queued offline events with idempotency and ordering guarantees.
   * Maximum batch size: 100 items.
   */
  async processBatch(userId, items) {
    if (!Array.isArray(items)) {
      throw new ValidationError('Items must be an array');
    }

    if (items.length === 0) {
      return { success: true, processedCount: 0, results: [] };
    }

    if (items.length > 100) {
      throw new ValidationError('Batch exceeds maximum limit of 100 items');
    }

    const db = getDb();
    const results = [];

    for (const item of items) {
      const { localId, idempotencyKey, eventType, payload } = item;

      if (!idempotencyKey || typeof idempotencyKey !== 'string') {
        results.push({
          localId,
          idempotencyKey: idempotencyKey || null,
          status: 'FAILED',
          error: 'idempotencyKey is required for each sync item',
        });
        continue;
      }

      if (!eventType || typeof eventType !== 'string') {
        results.push({
          localId,
          idempotencyKey,
          status: 'FAILED',
          error: 'eventType is required',
        });
        continue;
      }

      // Check if this idempotency key was already processed
      const existing = db.prepare(`
        SELECT idempotency_key as idempotencyKey, resource_type as resourceType,
               resource_id as resourceId, response_body as responseBody
        FROM processed_idempotency_keys
        WHERE idempotency_key = ?
      `).get(idempotencyKey);

      if (existing) {
        let cachedData = null;
        try {
          cachedData = existing.responseBody ? JSON.parse(existing.responseBody) : null;
        } catch {
          cachedData = existing.responseBody;
        }
        results.push({
          localId,
          idempotencyKey,
          status: 'ALREADY_PROCESSED',
          data: cachedData,
        });
        continue;
      }

      try {
        let itemResult = null;
        let resourceType = eventType;
        let resourceId = null;

        switch (eventType) {
          case 'LOCATION': {
            itemResult = await this._processSyncLocation(userId, payload);
            resourceId = itemResult.id;
            break;
          }

          case 'TELEMETRY': {
            itemResult = await telemetryService.ingestTelemetry(userId, payload);
            resourceId = itemResult.id;
            break;
          }

          case 'ACCIDENT': {
            itemResult = await accidentService.detectAccident(userId, payload);
            resourceId = itemResult.id;
            break;
          }

          case 'SOS': {
            itemResult = await emergencyService.triggerManualSos(userId, payload);
            resourceId = itemResult.id;
            break;
          }

          case 'EMERGENCY_ACTION': {
            itemResult = await this._processEmergencyAction(userId, payload);
            resourceId = itemResult.id;
            break;
          }

          default:
            throw new ValidationError(`Unsupported sync eventType: ${eventType}`);
        }

        // Store idempotency record
        const nowIso = new Date().toISOString();
        const responseJson = JSON.stringify(itemResult);
        db.prepare(`
          INSERT INTO processed_idempotency_keys (
            idempotency_key, user_id, resource_type, resource_id, response_body, created_at
          ) VALUES (?, ?, ?, ?, ?, ?)
        `).run(idempotencyKey, userId, resourceType, resourceId, responseJson, nowIso);

        results.push({
          localId,
          idempotencyKey,
          status: 'PROCESSED',
          data: itemResult,
        });
      } catch (err) {
        results.push({
          localId,
          idempotencyKey,
          status: 'FAILED',
          error: err.message || 'Error processing sync item',
        });
      }
    }

    const processedCount = results.filter((r) => r.status === 'PROCESSED' || r.status === 'ALREADY_PROCESSED').length;

    return {
      success: true,
      processedCount,
      totalCount: items.length,
      results,
    };
  },

  /**
   * Internal processor for queued offline location fixes.
   * Guarantees that stale offline observations never overwrite newer locations in the active locations table.
   */
  async _processSyncLocation(userId, payload) {
    if (!payload || typeof payload !== 'object') {
      throw new ValidationError('Location payload is required');
    }

    const { circleId } = payload;
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    assertCircleMember(circleId, userId);

    const { latitude, longitude } = validateCoordinates(payload.latitude, payload.longitude);
    const accuracy = validateAccuracy(payload.accuracy);
    const speed = validateSpeed(payload.speed);
    const bearing = validateBearing(payload.bearing);
    const battery = validateBattery(payload.battery);
    const altitude = typeof payload.altitude === 'number' && isFinite(payload.altitude) ? payload.altitude : null;
    const observationTimestamp = validateTimestamp(payload.timestamp);
    const motionState = validateMotionState(payload.motionState || payload.activity);
    const onlineState = validateOnlineState(payload.onlineState || 'ONLINE');

    const db = getDb();
    const historyId = crypto.randomUUID();
    const nowIso = new Date().toISOString();

    // 1. Insert into location_history to preserve full observation trail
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
      observationTimestamp,
      speed,
      bearing,
      altitude,
      battery,
      motionState,
      nowIso
    );

    // 2. Ordering rule: Check stored latest location for this user in this circle.
    // Only update locations (the active map fix) if observationTimestamp is newer than or equal to current.
    const currentLoc = db.prepare(`
      SELECT id, timestamp FROM locations
      WHERE user_id = ? AND circle_id = ?
    `).get(userId, circleId);

    let updatedLatest = false;
    if (!currentLoc) {
      const locationId = crypto.randomUUID();
      db.prepare(`
        INSERT INTO locations (
          id, user_id, circle_id, latitude, longitude, accuracy,
          timestamp, speed, bearing, altitude, battery,
          motion_state, online_state, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      `).run(
        locationId,
        userId,
        circleId,
        latitude,
        longitude,
        accuracy,
        observationTimestamp,
        speed,
        bearing,
        altitude,
        battery,
        motionState,
        onlineState,
        nowIso,
        nowIso
      );
      updatedLatest = true;
    } else {
      const storedTime = new Date(currentLoc.timestamp).getTime();
      const incomingTime = new Date(observationTimestamp).getTime();

      if (incomingTime >= storedTime) {
        db.prepare(`
          UPDATE locations
          SET latitude = ?, longitude = ?, accuracy = ?, timestamp = ?,
              speed = ?, bearing = ?, altitude = ?, battery = ?,
              motion_state = ?, online_state = ?, updated_at = ?
          WHERE id = ?
        `).run(
          latitude,
          longitude,
          accuracy,
          observationTimestamp,
          speed,
          bearing,
          altitude,
          battery,
          motionState,
          onlineState,
          nowIso,
          currentLoc.id
        );
        updatedLatest = true;
      }
    }

    return {
      id: historyId,
      userId,
      circleId,
      latitude,
      longitude,
      accuracy,
      timestamp: observationTimestamp,
      receivedAt: nowIso,
      updatedLatest,
    };
  },

  /**
   * Internal processor for emergency actions queued while offline.
   */
  async _processEmergencyAction(userId, payload) {
    if (!payload || typeof payload !== 'object') {
      throw new ValidationError('Emergency action payload is required');
    }

    const { action } = payload;
    switch (action) {
      case 'CANCEL_ACCIDENT': {
        if (!payload.accidentId) throw new ValidationError('accidentId is required');
        return await accidentService.cancelAccident(userId, payload.accidentId);
      }
      case 'ACTIVATE_ACCIDENT': {
        if (!payload.accidentId) throw new ValidationError('accidentId is required');
        return await accidentService.activateAccident(userId, payload.accidentId);
      }
      case 'ACKNOWLEDGE_EMERGENCY': {
        if (!payload.emergencyId) throw new ValidationError('emergencyId is required');
        return await emergencyService.acknowledgeEmergency(userId, payload.emergencyId);
      }
      case 'RESOLVE_EMERGENCY': {
        if (!payload.emergencyId) throw new ValidationError('emergencyId is required');
        return await emergencyService.resolveEmergency(userId, payload.emergencyId);
      }
      default:
        throw new ValidationError(`Unknown emergency action: ${action}`);
    }
  },
};
