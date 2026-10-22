import { emergencyService } from '../services/emergencyService.js';

export const emergencyController = {
  async triggerSos(req, res, next) {
    try {
      const { circleId, latitude, longitude, accuracy, timestamp, message } = req.body;
      const result = await emergencyService.triggerManualSos(req.user.id, {
        circleId,
        latitude,
        longitude,
        accuracy,
        timestamp,
        message,
      });
      const statusCode = result.isExisting ? 200 : 201;
      res.status(statusCode).json(result);
    } catch (err) {
      next(err);
    }
  },

  async acknowledge(req, res, next) {
    try {
      const result = await emergencyService.acknowledgeEmergency(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async resolve(req, res, next) {
    try {
      const result = await emergencyService.resolveEmergency(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getById(req, res, next) {
    try {
      const result = await emergencyService.getEmergencyById(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getHistory(req, res, next) {
    try {
      const options = {
        circleId: req.query.circleId,
        type: req.query.type,
        status: req.query.status,
        from: req.query.from,
        to: req.query.to,
        limit: req.query.limit,
      };
      const result = await emergencyService.getEmergencyHistory(req.user.id, options);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },
};
