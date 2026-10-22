import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember } from '../middleware/circleAuthMiddleware.js';
import { NotFoundError, ValidationError, ForbiddenError } from '../utils/errors.js';

let wsBroadcaster = null;
export function setNotificationWsBroadcaster(broadcaster) {
  wsBroadcaster = broadcaster;
}

export const notificationService = {
  /**
   * Dispatches and stores a persistent notification for a single user.
   * Includes deduplication on (userId, entityId, type).
   */
  async createNotification(userId, { circleId, type, title, body, entityType = null, entityId = null, metadata = null }) {
    if (!userId || !circleId || !type || !title || !body) {
      throw new ValidationError('Missing required notification fields');
    }

    const db = getDb();

    // Deduplication check: Do not duplicate identical notification for the same entity & user
    if (entityId) {
      const existing = db.prepare(`
        SELECT id FROM notifications
        WHERE user_id = ? AND entity_id = ? AND type = ?
        LIMIT 1
      `).get(userId, entityId, type);

      if (existing) {
        return existing;
      }
    }

    const id = crypto.randomUUID();
    const nowIso = new Date().toISOString();
    const metadataStr = typeof metadata === 'object' && metadata !== null ? JSON.stringify(metadata) : metadata;

    db.prepare(`
      INSERT INTO notifications (
        id, user_id, circle_id, type, title, body,
        entity_type, entity_id, is_read, delivery_status, metadata, created_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, 'DELIVERED', ?, ?)
    `).run(id, userId, circleId, type, title, body, entityType, entityId, metadataStr, nowIso);

    const result = {
      id,
      userId,
      circleId,
      type,
      title,
      body,
      entityType,
      entityId,
      isRead: false,
      createdAt: nowIso,
    };

    if (wsBroadcaster) {
      wsBroadcaster(circleId, {
        type: 'NOTIFICATION_CREATED',
        notification: result,
      });
    }

    return result;
  },

  /**
   * Creates persistent notifications for all active Circle members (optionally excluding one user).
   */
  async createNotificationForCircle(circleId, { type, title, body, entityType = null, entityId = null, metadata = null, excludeUserId = null }) {
    const db = getDb();
    const members = db.prepare(`
      SELECT user_id as userId FROM circle_members
      WHERE circle_id = ? AND status = 'ACTIVE'
    `).all(circleId);

    const created = [];
    for (const m of members) {
      if (excludeUserId && m.userId === excludeUserId) {
        continue;
      }
      try {
        const notif = await this.createNotification(m.userId, {
          circleId,
          type,
          title,
          body,
          entityType,
          entityId,
          metadata,
        });
        created.push(notif);
      } catch (err) {
        console.error(`[Notification Error] Failed to create notification for user ${m.userId}:`, err.message);
      }
    }

    return created;
  },

  /**
   * Retrieves persistent notifications for the authenticated user.
   */
  async getNotifications(userId, options = {}) {
    const db = getDb();
    let whereClauses = ['user_id = ?'];
    const params = [userId];

    if (options.circleId) {
      assertCircleMember(options.circleId, userId);
      whereClauses.push('circle_id = ?');
      params.push(options.circleId);
    }

    if (options.unreadOnly === true || options.unreadOnly === 'true') {
      whereClauses.push('is_read = 0');
    }

    const limit = Math.min(Math.max(1, parseInt(options.limit, 10) || 50), 100);
    const offset = Math.max(0, parseInt(options.offset, 10) || 0);

    const whereSql = whereClauses.join(' AND ');

    const rows = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, type, title, body,
             entity_type as entityType, entity_id as entityId,
             is_read as isRead, read_at as readAt, delivery_status as deliveryStatus,
             metadata, created_at as createdAt
      FROM notifications
      WHERE ${whereSql}
      ORDER BY created_at DESC
      LIMIT ? OFFSET ?
    `).all(...params, limit, offset);

    const unreadCountRow = db.prepare(`
      SELECT COUNT(*) as count FROM notifications
      WHERE user_id = ? AND is_read = 0
    `).get(userId);

    return {
      notifications: rows.map((r) => ({
        ...r,
        isRead: r.isRead === 1,
        metadata: r.metadata ? JSON.parse(r.metadata) : null,
      })),
      count: rows.length,
      unreadCount: unreadCountRow ? unreadCountRow.count : 0,
      limit,
      offset,
    };
  },

  /**
   * Marks a specific notification as read (idempotent).
   */
  async markAsRead(userId, notificationId) {
    const db = getDb();
    const notif = db.prepare('SELECT id, user_id as userId, is_read as isRead FROM notifications WHERE id = ?').get(notificationId);

    if (!notif) {
      throw new NotFoundError('Notification not found');
    }

    if (notif.userId !== userId) {
      throw new ForbiddenError('You can only modify your own notifications');
    }

    if (notif.isRead === 1) {
      return { id: notificationId, isRead: true };
    }

    const nowIso = new Date().toISOString();
    db.prepare('UPDATE notifications SET is_read = 1, read_at = ? WHERE id = ?').run(nowIso, notificationId);

    return {
      id: notificationId,
      isRead: true,
      readAt: nowIso,
    };
  },

  /**
   * Marks all notifications for a user as read.
   */
  async markAllAsRead(userId, circleId = null) {
    const db = getDb();
    const nowIso = new Date().toISOString();

    let sql = 'UPDATE notifications SET is_read = 1, read_at = ? WHERE user_id = ? AND is_read = 0';
    const params = [nowIso, userId];

    if (circleId) {
      assertCircleMember(circleId, userId);
      sql += ' AND circle_id = ?';
      params.push(circleId);
    }

    const info = db.prepare(sql).run(...params);
    return {
      success: true,
      markedCount: info.changes,
      updatedAt: nowIso,
    };
  },
};
