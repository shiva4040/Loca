import { tripService } from '../services/tripService.js';

export const tripController = {
  async getTrips(req, res, next) {
    try {
      const options = {
        circleId: req.query.circleId,
        userId: req.query.userId,
        status: req.query.status,
        from: req.query.from,
        to: req.query.to,
        limit: req.query.limit,
      };
      const result = await tripService.getTrips(req.user.id, options);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getActiveTrip(req, res, next) {
    try {
      const circleId = req.query.circleId || null;
      const result = await tripService.getActiveTrip(req.user.id, circleId);
      res.status(200).json({ trip: result });
    } catch (err) {
      next(err);
    }
  },

  async getTripById(req, res, next) {
    try {
      const result = await tripService.getTripById(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getWeeklyReport(req, res, next) {
    try {
      const options = {
        circleId: req.query.circleId,
        userId: req.query.userId,
        weekOffset: req.query.weekOffset,
      };
      const result = await tripService.getWeeklyReport(req.user.id, options);
      res.status(200).json({ success: true, data: result });
    } catch (err) {
      next(err);
    }
  },
};
