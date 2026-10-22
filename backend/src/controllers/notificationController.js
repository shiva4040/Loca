import { notificationService } from '../services/notificationService.js';

export const notificationController = {
  async getNotifications(req, res, next) {
    try {
      const options = {
        circleId: req.query.circleId,
        isRead: req.query.isRead,
        limit: req.query.limit,
        cursor: req.query.cursor,
      };
      const result = await notificationService.getNotifications(req.user.id, options);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async markAsRead(req, res, next) {
    try {
      const result = await notificationService.markAsRead(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async markAllAsRead(req, res, next) {
    try {
      const circleId = req.body.circleId || req.query.circleId || null;
      const result = await notificationService.markAllAsRead(req.user.id, circleId);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },
};
