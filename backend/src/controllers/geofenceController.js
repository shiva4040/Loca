import { geofenceService } from '../services/geofenceService.js';

export const geofenceController = {
  async createOrUpdate(req, res, next) {
    try {
      const result = await geofenceService.createOrUpdateGeofence(req.user.id, req.body);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getCircleGeofences(req, res, next) {
    try {
      const result = await geofenceService.getCircleGeofences(req.user.id, req.params.circleId);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async updateGeofence(req, res, next) {
    try {
      const result = await geofenceService.updateGeofence(req.user.id, req.params.id, req.body);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getGeofenceEvents(req, res, next) {
    try {
      const result = await geofenceService.getGeofenceEvents(req.user.id, req.params.circleId, req.query.limit);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },

  async getPlaceVisits(req, res, next) {
    try {
      const circleId = req.params.circleId || req.query.circleId;
      const result = await geofenceService.getPlaceVisits(req.user.id, circleId, req.query);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },
};
