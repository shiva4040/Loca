import { placeService } from '../services/placeService.js';

export const placeController = {
  async createPlace(req, res, next) {
    try {
      const place = await placeService.createPlace(req.user.id, req.body);
      res.status(201).json({
        success: true,
        data: {
          place,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async getPlaces(req, res, next) {
    try {
      const { circleId } = req.query;
      const result = await placeService.getPlaces(req.user.id, circleId);
      res.status(200).json({
        success: true,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  },

  async updatePlace(req, res, next) {
    try {
      const { id } = req.params;
      const place = await placeService.updatePlace(req.user.id, id, req.body);
      res.status(200).json({
        success: true,
        data: {
          place,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async deletePlace(req, res, next) {
    try {
      const { id } = req.params;
      await placeService.deletePlace(req.user.id, id);
      res.status(200).json({
        success: true,
        data: {
          message: 'Place deleted successfully',
        },
      });
    } catch (err) {
      next(err);
    }
  },
};
