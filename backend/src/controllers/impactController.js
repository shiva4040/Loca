import { impactService } from '../services/impactService.js';

export const impactController = {
  async record(req, res, next) {
    try {
      const result = await impactService.recordImpactEvent(req.user.id, req.body);
      const statusCode = result.isExisting ? 200 : 201;
      res.status(statusCode).json(result);
    } catch (err) {
      next(err);
    }
  },

  async respond(req, res, next) {
    try {
      const result = await impactService.respondToImpactEvent(req.user.id, req.params.id, req.body);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getById(req, res, next) {
    try {
      const result = await impactService.getImpactEventById(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getEvents(req, res, next) {
    try {
      const options = {
        circleId: req.query.circleId,
        eventType: req.query.eventType,
        severity: req.query.severity,
        userResponse: req.query.userResponse,
        from: req.query.from,
        to: req.query.to,
        limit: req.query.limit,
      };
      const result = await impactService.getImpactEvents(req.user.id, options);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },
};
