import { timelineService } from '../services/timelineService.js';

export const timelineController = {
  async recordEvent(req, res, next) {
    try {
      const circleId = req.params.circleId || req.body.circleId;
      const event = await timelineService.recordEvent(circleId, req.user.id, req.body);
      res.status(201).json({ status: 'success', data: event });
    } catch (err) {
      next(err);
    }
  },

  async getTimeline(req, res, next) {
    try {
      const circleId = req.params.circleId || req.query.circleId;
      const result = await timelineService.getTimeline(req.user.id, circleId, req.query);
      res.status(200).json({ status: 'success', data: result });
    } catch (err) {
      next(err);
    }
  },
};
