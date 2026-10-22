import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { ValidationError, NotFoundError, ForbiddenError } from '../utils/errors.js';

let wsBroadcaster = null;
export function setTrackingSessionWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

function toIso(ts) {
  if (!ts) return new Date().toISOString();
  if (typeof ts === 'number') return new Date(ts).toISOString();
  if (typeof ts === 'string') {
    const num = Number(ts);
    if (!isNaN(num) && num > 100000000000) return new Date(num).toISOString();
    const d = new Date(ts);
    if (!isNaN(d.getTime())) return d.toISOString();
  }
  return new Date().toISOString();
}

function toEpochMs(ts) {
  if (!ts) return Date.now();
  if (typeof ts === 'number') return ts;
  const num = Number(ts);
  if (!isNaN(num) && num > 100000000000) return num;
  const parsed = new Date(ts).getTime();
  return isNaN(parsed) ? Date.now() : parsed;
}

export const trackingSessionService = {
  /**
   * Starts a new tracking session for a user.
   * If an active session already exists, it is marked INTERRUPTED without fabricating a stop time.
   */
  async startSession(userId, data = {}) {
    if (!userId) throw new ValidationError('userId is required');

    const db = getDb();
    const nowIso = new Date().toISOString();
    const startTime = toIso(data.startTime);
    const sessionId = data.sessionId || crypto.randomUUID();

    const tx = db.transaction(() => {
      // 1. Check for any previous active or paused session that was left dangling
      const dangling = db.prepare(`
        SELECT id, start_time, last_gps_fix_time, last_upload_time, final_state
        FROM tracking_sessions
        WHERE user_id = ? AND final_state IN ('ACTIVE', 'PAUSED')
      `).all(userId);

      for (const prev of dangling) {
        const lastActivity = prev.last_gps_fix_time || prev.last_upload_time || prev.start_time;
        const dur = Math.max(0, Math.floor((toEpochMs(lastActivity) - toEpochMs(prev.start_time)) / 1000));
        db.prepare(`
          UPDATE tracking_sessions
          SET final_state = 'INTERRUPTED',
              stop_time = NULL,
              duration_seconds = ?,
              active_duration_seconds = ?,
              end_reason = 'INTERRUPTED',
              updated_at = ?
          WHERE id = ?
        `).run(dur, dur, nowIso, prev.id);
      }

      // 2. Insert new session
      db.prepare(`
        INSERT INTO tracking_sessions (
          id, user_id, start_time, last_gps_fix_time, last_upload_time,
          final_state, duration_seconds, paused_duration_seconds,
          active_duration_seconds, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, 'ACTIVE', 0, 0, 0, ?, ?)
      `).run(sessionId, userId, startTime, data.lastGpsFixTime ? toIso(data.lastGpsFixTime) : null, data.lastUploadTime ? toIso(data.lastUploadTime) : null, nowIso, nowIso);

      // 3. Insert START event
      const eventId = crypto.randomUUID();
      db.prepare(`
        INSERT INTO tracking_session_events (
          id, session_id, user_id, event_type, timestamp, metadata, created_at
        ) VALUES (?, ?, ?, 'START', ?, ?, ?)
      `).run(eventId, sessionId, userId, startTime, JSON.stringify(data.metadata || {}), nowIso);
    });

    tx();

    return {
      id: sessionId,
      sessionId,
      userId,
      startTime,
      finalState: 'ACTIVE',
      durationSeconds: 0,
      totalDurationSeconds: 0,
      createdAt: nowIso,
    };
  },

  /**
   * Records a tracking session event (PAUSE, RESUME, CONNECTION_LOST, CONNECTION_RESTORED, GPS_LOST, GPS_RESTORED).
   */
  async recordEvent(userId, sessionId, eventData) {
    if (!sessionId) throw new ValidationError('sessionId is required');
    const { eventType, timestamp, metadata } = eventData;
    if (!eventType) throw new ValidationError('eventType is required');

    const validTypes = ['START', 'PAUSE', 'RESUME', 'STOP', 'CONNECTION_LOST', 'CONNECTION_RESTORED', 'GPS_LOST', 'GPS_RESTORED'];
    if (!validTypes.includes(eventType)) {
      throw new ValidationError(`Invalid eventType: ${eventType}`);
    }

    const db = getDb();
    const session = db.prepare('SELECT * FROM tracking_sessions WHERE id = ?').get(sessionId);
    if (!session) throw new NotFoundError('Tracking session not found');
    if (session.user_id !== userId) throw new ForbiddenError('Unauthorized for this session');

    const nowIso = new Date().toISOString();
    const eventTime = toIso(timestamp);
    const eventId = crypto.randomUUID();

    const tx = db.transaction(() => {
      db.prepare(`
        INSERT INTO tracking_session_events (
          id, session_id, user_id, event_type, timestamp, metadata, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?)
      `).run(eventId, sessionId, userId, eventType, eventTime, JSON.stringify(metadata || {}), nowIso);

      const updates = [];
      const params = [];

      if (eventType === 'PAUSE') {
        updates.push("final_state = 'PAUSED'");
      } else if (eventType === 'RESUME') {
        updates.push("final_state = 'ACTIVE'");
        const lastPause = db.prepare(`
          SELECT timestamp FROM tracking_session_events
          WHERE session_id = ? AND event_type = 'PAUSE'
          ORDER BY timestamp DESC LIMIT 1
        `).get(sessionId);
        if (lastPause) {
          const pausedSec = Math.max(0, Math.floor((toEpochMs(eventTime) - toEpochMs(lastPause.timestamp)) / 1000));
          updates.push("paused_duration_seconds = paused_duration_seconds + ?");
          params.push(pausedSec);
        }
      }

      if (eventData.lastGpsFixTime !== undefined && eventData.lastGpsFixTime !== null) {
        updates.push("last_gps_fix_time = ?");
        params.push(toIso(eventData.lastGpsFixTime));
      }
      if (eventData.lastUploadTime !== undefined && eventData.lastUploadTime !== null) {
        updates.push("last_upload_time = ?");
        params.push(toIso(eventData.lastUploadTime));
      }

      updates.push("updated_at = ?");
      params.push(nowIso);
      params.push(sessionId);

      db.prepare(`
        UPDATE tracking_sessions
        SET ${updates.join(', ')}
        WHERE id = ?
      `).run(...params);
    });

    tx();

    return { id: eventId, sessionId, eventType, timestamp: eventTime };
  },

  /**
   * Explicitly stops a tracking session, calculating active and paused durations.
   */
  async stopSession(userId, sessionId, data = {}) {
    if (!sessionId) throw new ValidationError('sessionId is required');

    const db = getDb();
    const session = db.prepare('SELECT * FROM tracking_sessions WHERE id = ?').get(sessionId);
    if (!session) throw new NotFoundError('Tracking session not found');
    if (session.user_id !== userId) throw new ForbiddenError('Unauthorized for this session');

    const nowIso = new Date().toISOString();
    const stopTime = toIso(data.stopTime);
    const endReason = data.endReason || 'USER_STOP';

    // Retrieve all events for this session in order to calculate precise active and paused durations
    const events = db.prepare(`
      SELECT event_type, timestamp
      FROM tracking_session_events
      WHERE session_id = ?
      ORDER BY timestamp ASC
    `).all(sessionId);

    let totalDuration = Math.max(0, Math.floor((toEpochMs(stopTime) - toEpochMs(session.start_time)) / 1000));
    let pausedDuration = 0;
    let lastPauseTime = null;

    for (const ev of events) {
      if (ev.event_type === 'PAUSE') {
        lastPauseTime = toEpochMs(ev.timestamp);
      } else if (ev.event_type === 'RESUME' && lastPauseTime) {
        const resumeTime = toEpochMs(ev.timestamp);
        pausedDuration += Math.max(0, Math.floor((resumeTime - lastPauseTime) / 1000));
        lastPauseTime = null;
      }
    }

    if (lastPauseTime) {
      const currentStopMs = toEpochMs(stopTime);
      pausedDuration += Math.max(0, Math.floor((currentStopMs - lastPauseTime) / 1000));
    }

    const activeDuration = Math.max(0, totalDuration - pausedDuration);

    const tx = db.transaction(() => {
      // Record STOP event
      const eventId = crypto.randomUUID();
      db.prepare(`
        INSERT INTO tracking_session_events (
          id, session_id, user_id, event_type, timestamp, metadata, created_at
        ) VALUES (?, ?, ?, 'STOP', ?, ?, ?)
      `).run(eventId, sessionId, userId, stopTime, JSON.stringify(data.metadata || {}), nowIso);

      // Update session
      db.prepare(`
        UPDATE tracking_sessions
        SET stop_time = ?,
            final_state = 'STOPPED',
            duration_seconds = ?,
            paused_duration_seconds = ?,
            active_duration_seconds = ?,
            end_reason = ?,
            updated_at = ?
        WHERE id = ?
      `).run(stopTime, totalDuration, pausedDuration, activeDuration, endReason, nowIso, sessionId);
    });

    tx();

    return {
      id: sessionId,
      userId,
      startTime: session.start_time,
      stopTime,
      finalState: 'STOPPED',
      durationSeconds: totalDuration,
      totalDurationSeconds: totalDuration,
      pausedDurationSeconds: pausedDuration,
      activeDurationSeconds: activeDuration,
      endReason,
    };
  },

  /**
   * Retrieves user tracking sessions with pagination.
   */
  async getSessions(userId, options = {}) {
    const db = getDb();
    const limit = Math.min(100, Math.max(1, parseInt(options.limit, 10) || 20));
    const offset = Math.max(0, parseInt(options.offset, 10) || 0);

    const rows = db.prepare(`
      SELECT id, user_id as userId, start_time as startTime, stop_time as stopTime,
             last_gps_fix_time as lastGpsFixTime, last_upload_time as lastUploadTime,
             final_state as finalState, duration_seconds as durationSeconds,
             paused_duration_seconds as pausedDurationSeconds,
             active_duration_seconds as activeDurationSeconds,
             end_reason as endReason, created_at as createdAt, updated_at as updatedAt
      FROM tracking_sessions
      WHERE user_id = ?
      ORDER BY start_time DESC
      LIMIT ? OFFSET ?
    `).all(userId, limit, offset);

    const countRow = db.prepare('SELECT COUNT(*) as total FROM tracking_sessions WHERE user_id = ?').get(userId);

    return {
      sessions: rows,
      total: countRow ? countRow.total : 0,
      limit,
      offset,
    };
  },
};
