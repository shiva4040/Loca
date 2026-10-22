import { accidentService } from '../services/accidentService.js';

export const accidentController = {
  async detect(req, res, next) {
    try {
      const result = await accidentService.detectAccident(req.user.id, req.body);
      const statusCode = result.isExisting ? 200 : 201;
      res.status(statusCode).json(result);
    } catch (err) {
      next(err);
    }
  },

  async cancel(req, res, next) {
    try {
      const result = await accidentService.cancelAccident(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async activate(req, res, next) {
    try {
      const result = await accidentService.activateAccident(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async acknowledge(req, res, next) {
    try {
      const result = await accidentService.acknowledgeAccident(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async resolve(req, res, next) {
    try {
      const result = await accidentService.resolveAccident(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getById(req, res, next) {
    try {
      const result = await accidentService.getAccidentById(req.user.id, req.params.id);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getHistory(req, res, next) {
    try {
      const options = {
        circleId: req.query.circleId,
        status: req.query.status,
        from: req.query.from,
        to: req.query.to,
        limit: req.query.limit,
      };
      const result = await accidentService.getAccidentHistory(req.user.id, options);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },
};
