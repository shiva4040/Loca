import { drivingEventService } from '../services/drivingEventService.js';

export const drivingEventController = {
  async getTripDrivingEvents(req, res, next) {
    try {
      const result = await drivingEventService.getTripDrivingEvents(req.user.id, req.params.tripId);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getUserDrivingEvents(req, res, next) {
    try {
      const targetUserId = req.params.userId;
      const options = {
        circleId: req.query.circleId,
        type: req.query.type,
        severity: req.query.severity,
        from: req.query.from,
        to: req.query.to,
        limit: req.query.limit,
      };
      const result = await drivingEventService.getUserDrivingEvents(req.user.id, targetUserId, options);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },
};
