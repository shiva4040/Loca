import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember, assertSharedActiveCircle } from '../middleware/circleAuthMiddleware.js';
import {
  validateCoordinates,
  validateAccuracy,
  validateSpeed,
  validateBearing,
  validateBattery,
  validateTimestamp,
  validateMotionState,
} from '../utils/validation.js';
import { ValidationError } from '../utils/errors.js';
import { tripService } from './tripService.js';
import { drivingEventService } from './drivingEventService.js';

function validateSensorValue(val, maxRange = 200) {
  if (val === undefined || val === null) return null;
  const num = Number(val);
  if (isNaN(num) || !isFinite(num) || Math.abs(num) > maxRange) {
    throw new ValidationError(`Sensor reading must be a finite number within ±${maxRange}`);
  }
  return num;
}

export const telemetryService = {
  /**
   * Ingests real device telemetry (accelerometer, gyroscope, speed, location).
   */
  async ingestTelemetry(userId, data) {
    if (!data || typeof data !== 'object') {
      throw new ValidationError('Telemetry payload is required');
    }

    const { circleId } = data;
    if (!circleId || typeof circleId !== 'string') {
      throw new ValidationError('circleId is required');
    }

    // Authorize user is active member of circle
    assertCircleMember(circleId, userId);

    let coords = { latitude: null, longitude: null };
    if (data.latitude !== undefined && data.latitude !== null && data.longitude !== undefined && data.longitude !== null) {
      coords = validateCoordinates(data.latitude, data.longitude);
    }

    const timestamp = validateTimestamp(data.timestamp);
    const speed = validateSpeed(data.speed);
    const bearing = validateBearing(data.bearing);
    const accuracy = validateAccuracy(data.accuracy);
    const altitude = typeof data.altitude === 'number' && isFinite(data.altitude) ? data.altitude : null;
    const battery = validateBattery(data.battery);
    const motionState = validateMotionState(data.motionState || data.activity);

    const accel = data.accelerometer || {};
    const accelX = validateSensorValue(accel.x, 200);
    const accelY = validateSensorValue(accel.y, 200);
    const accelZ = validateSensorValue(accel.z, 200);

    const gyro = data.gyroscope || {};
    const gyroX = validateSensorValue(gyro.x, 100);
    const gyroY = validateSensorValue(gyro.y, 100);
    const gyroZ = validateSensorValue(gyro.z, 100);

    const recordId = crypto.randomUUID();
    const nowIso = new Date().toISOString();
    const db = getDb();

    db.prepare(`
      INSERT INTO telemetry_records (
        id, user_id, circle_id, timestamp, latitude, longitude,
        speed, bearing, accuracy, altitude,
        accelerometer_x, accelerometer_y, accelerometer_z,
        gyroscope_x, gyroscope_y, gyroscope_z,
        battery, motion_state, screen_state, device_orientation, created_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
    `).run(
      recordId,
      userId,
      circleId,
      timestamp,
      coords.latitude,
      coords.longitude,
      speed,
      bearing,
      accuracy,
      altitude,
      accelX,
      accelY,
      accelZ,
      gyroX,
      gyroY,
      gyroZ,
      battery,
      motionState,
      data.screenState || null,
      data.deviceOrientation || null,
      nowIso
    );

    const telemetryPoint = {
      userId,
      circleId,
      timestamp,
      latitude: coords.latitude,
      longitude: coords.longitude,
      speed,
      bearing,
      accuracy,
      altitude,
      accelerometer: { x: accelX, y: accelY, z: accelZ },
      gyroscope: { x: gyroX, y: gyroY, z: gyroZ },
      battery,
      motionState,
    };

    // Feed telemetry to Trip Service and Driving Event Service
    if (coords.latitude !== null && coords.longitude !== null) {
      await tripService.processLocationForTrips(userId, circleId, telemetryPoint);
      await drivingEventService.processTelemetryPoint(userId, circleId, telemetryPoint);
    }

    return {
      id: recordId,
      circleId,
      userId,
      timestamp,
      speed,
      motionState,
      battery,
    };
  },

  /**
   * Retrieves historical telemetry records for an authorized user.
   */
  async getTelemetry(requesterId, targetUserId, options = {}) {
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
      return { telemetry: [], count: 0 };
    }

    const limit = Math.min(Math.max(1, parseInt(options.limit, 10) || 50), 500);
    const placeholders = circleIds.map(() => '?').join(', ');
    const params = [targetUserId, ...circleIds];
    let whereClause = `user_id = ? AND circle_id IN (${placeholders})`;

    if (options.from) {
      whereClause += ' AND timestamp >= ?';
      params.push(new Date(options.from).toISOString());
    }

    if (options.to) {
      whereClause += ' AND timestamp <= ?';
      params.push(new Date(options.to).toISOString());
    }

    params.push(limit);

    const rows = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, timestamp,
             latitude, longitude, speed, bearing, accuracy, altitude,
             accelerometer_x as accelX, accelerometer_y as accelY, accelerometer_z as accelZ,
             gyroscope_x as gyroX, gyroscope_y as gyroY, gyroscope_z as gyroZ,
             battery, motion_state as motionState, created_at as createdAt
      FROM telemetry_records
      WHERE ${whereClause}
      ORDER BY timestamp DESC
      LIMIT ?
    `).all(...params);

    return {
      userId: targetUserId,
      telemetry: rows,
      count: rows.length,
      limit,
    };
  },
};
