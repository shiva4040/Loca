import { safetyScoreService } from '../services/safetyScoreService.js';

export const safetyScoreController = {
  async getUserSafetyScore(req, res, next) {
    try {
      const targetUserId = req.params.userId;
      const options = {
        circleId: req.query.circleId,
        from: req.query.from,
        to: req.query.to,
      };
      const result = await safetyScoreService.getUserSafetyScore(req.user.id, targetUserId, options);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getCircleSafetyScore(req, res, next) {
    try {
      const circleId = req.params.circleId;
      const options = {
        from: req.query.from,
        to: req.query.to,
      };
      const result = await safetyScoreService.getCircleSafetyScore(req.user.id, circleId, options);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getTripSafetyScore(req, res, next) {
    try {
      const tripId = req.params.tripId;
      const result = await safetyScoreService.getTripSafetyScore(req.user.id, tripId);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },
};
