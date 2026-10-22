import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember } from '../middleware/circleAuthMiddleware.js';
import { ValidationError } from '../utils/errors.js';

let wsBroadcaster = null;
export function setTimelineWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

export const timelineService = {
  /**
   * Records an explicit timeline event and broadcasts to circle members.
   */
  async recordEvent(circleId, userId, data) {
    if (typeof circleId === 'object' && circleId !== null) {
      data = circleId;
      circleId = data.circleId;
      userId = data.userId;
    }
    if (!circleId || !userId) throw new ValidationError('circleId and userId are required');
    if (!data || !data.eventType || !data.title) throw new ValidationError('eventType and title are required');


    const db = getDb();
    const eventId = data.id || crypto.randomUUID();
    const nowIso = new Date().toISOString();
    const timestamp = data.timestamp || nowIso;
    const source = data.source || 'OBSERVED';
    const metadata = JSON.stringify(data.metadata || {});

    db.prepare(`
      INSERT INTO timeline_events (
        id, circle_id, user_id, event_type, title, description, timestamp, source, metadata, created_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(id) DO NOTHING
    `).run(eventId, circleId, userId, data.eventType, data.title, data.description || null, timestamp, source, metadata, nowIso);


    const event = {
      id: eventId,
      circleId,
      userId,
      eventType: data.eventType,
      title: data.title,
      description: data.description,
      timestamp,
      source,
      metadata: data.metadata || {},
    };

    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'TIMELINE_EVENT',
        event,
      });
    }

    return event;
  },

  /**
   * Retrieves unified chronological activity timeline for a circle.
   */
  async getTimeline(userId, circleId, options = {}) {
    if (!circleId) throw new ValidationError('circleId is required');
    assertCircleMember(circleId, userId);

    const db = getDb();
    const limit = Math.min(100, Math.max(1, parseInt(options.limit, 10) || 50));
    const offset = Math.max(0, parseInt(options.offset, 10) || 0);
    const filterUserId = options.userId || null;

    // 1. Fetch explicit timeline events
    let query = `
      SELECT te.id, te.circle_id as circleId, te.user_id as userId, u.name as userName,
             te.event_type as eventType, te.title, te.description, te.timestamp,
             te.source, te.metadata, te.created_at as createdAt
      FROM timeline_events te
      JOIN users u ON te.user_id = u.id
      WHERE te.circle_id = ?
    `;
    const params = [circleId];

    if (filterUserId) {
      query += ` AND te.user_id = ?`;
      params.push(filterUserId);
    }

    if (options.startDate) {
      query += ` AND te.timestamp >= ?`;
      params.push(options.startDate);
    }
    if (options.endDate) {
      query += ` AND te.timestamp <= ?`;
      params.push(options.endDate);
    }

    query += ` ORDER BY te.timestamp DESC LIMIT ? OFFSET ?`;
    params.push(limit, offset);

    const explicitRows = db.prepare(query).all(...params);

    // 2. Aggregate recent place visits as timeline items
    const placeVisits = db.prepare(`
      SELECT pv.id, pv.circle_id as circleId, pv.user_id as userId, u.name as userName,
             p.name as placeName, pv.arrival_at as arrivalAt, pv.departure_at as departureAt,
             pv.duration_seconds as durationSeconds, pv.visit_status as visitStatus
      FROM place_visits pv
      JOIN users u ON pv.user_id = u.id
      JOIN places p ON pv.place_id = p.id
      WHERE pv.circle_id = ? ${filterUserId ? 'AND pv.user_id = ?' : ''}
      ORDER BY pv.arrival_at DESC LIMIT ?
    `).all(...(filterUserId ? [circleId, filterUserId, limit] : [circleId, limit]));

    const synthesizedVisits = [];
    for (const v of placeVisits) {
      // Entry event
      synthesizedVisits.push({
        id: `visit-entry-${v.id}`,
        circleId: v.circleId,
        userId: v.userId,
        userName: v.userName,
        eventType: 'PLACE_ENTER',
        title: `${v.userName} arrived at ${v.placeName}`,
        description: `Checked in at ${v.placeName}`,
        timestamp: v.arrivalAt,
        source: 'OBSERVED',
        metadata: { placeName: v.placeName, visitId: v.id, status: v.visitStatus },
      });

      // Exit event if completed
      if (v.departureAt) {
        const mins = Math.max(1, Math.round((v.durationSeconds || 0) / 60));
        synthesizedVisits.push({
          id: `visit-exit-${v.id}`,
          circleId: v.circleId,
          userId: v.userId,
          userName: v.userName,
          eventType: 'PLACE_EXIT',
          title: `${v.userName} left ${v.placeName}`,
          description: `Spent ${mins} min at ${v.placeName}`,
          timestamp: v.departureAt,
          source: 'OBSERVED',
          metadata: { placeName: v.placeName, visitId: v.id, durationSeconds: v.durationSeconds },
        });
      }
    }

    // Combine and sort chronologically descending
    const combined = [...explicitRows.map(r => ({
      ...r,
      metadata: typeof r.metadata === 'string' ? JSON.parse(r.metadata || '{}') : r.metadata
    })), ...synthesizedVisits];

    combined.sort((a, b) => new Date(b.timestamp).getTime() - new Date(a.timestamp).getTime());

    const paged = combined.slice(0, limit);

    return {
      circleId,
      events: paged,
      total: combined.length,
      limit,
      offset,
    };
  },
};
