import { locationService } from '../services/locationService.js';

export const locationController = {
  async updateLocation(req, res, next) {
    try {
      const location = await locationService.updateLocation(req.user.id, req.body);
      res.status(200).json({
        success: true,
        data: {
          location,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async batchUpdate(req, res, next) {
    try {
      const result = await locationService.batchUpdate(req.user.id, req.body);
      res.status(200).json({
        success: true,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  },

  async getCircleLocations(req, res, next) {
    try {
      const { circleId } = req.params;
      const result = await locationService.getCircleLocations(req.user.id, circleId);
      res.status(200).json({
        success: true,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  },

  async getUserLocation(req, res, next) {
    try {
      const { userId } = req.params;
      const location = await locationService.getUserLocation(req.user.id, userId);
      res.status(200).json({
        success: true,
        data: {
          location,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async getUserLocationHistory(req, res, next) {
    try {
      const { userId } = req.params;
      const { from, to, limit, order, circleId } = req.query;
      const result = await locationService.getUserLocationHistory(req.user.id, userId, {
        from,
        to,
        limit,
        order,
        circleId,
      });
      res.status(200).json({
        success: true,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  },

  async heartbeat(req, res, next) {
    try {
      const { circleId, battery } = req.body || {};
      const result = await locationService.recordHeartbeat(req.user.id, circleId, battery);
      res.status(200).json({
        success: true,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  },
};
