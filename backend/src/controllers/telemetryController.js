import { telemetryService } from '../services/telemetryService.js';

export const telemetryController = {
  async ingestTelemetry(req, res, next) {
    try {
      const result = await telemetryService.ingestTelemetry(req.user.id, req.body);
      res.status(201).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getTelemetry(req, res, next) {
    try {
      const targetUserId = req.params.userId;
      const options = {
        circleId: req.query.circleId,
        from: req.query.from,
        to: req.query.to,
        limit: req.query.limit,
      };
      const result = await telemetryService.getTelemetry(req.user.id, targetUserId, options);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },
};
