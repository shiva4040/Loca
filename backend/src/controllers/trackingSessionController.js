import { trackingSessionService } from '../services/trackingSessionService.js';

export const trackingSessionController = {
  async startSession(req, res, next) {
    try {
      const session = await trackingSessionService.startSession(req.user.id, req.body);
      res.status(201).json({ status: 'success', data: session });
    } catch (err) {
      next(err);
    }
  },

  async recordEvent(req, res, next) {
    try {
      const event = await trackingSessionService.recordEvent(req.user.id, req.params.sessionId, req.body);
      res.status(200).json({ status: 'success', data: event });
    } catch (err) {
      next(err);
    }
  },

  async stopSession(req, res, next) {
    try {
      const session = await trackingSessionService.stopSession(req.user.id, req.params.sessionId, req.body);
      res.status(200).json({ status: 'success', data: session });
    } catch (err) {
      next(err);
    }
  },

  async getSessions(req, res, next) {
    try {
      const result = await trackingSessionService.getSessions(req.user.id, req.query);
      res.status(200).json({ status: 'success', data: result });
    } catch (err) {
      next(err);
    }
  },
};
