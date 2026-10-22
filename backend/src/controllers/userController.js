import { userService } from '../services/userService.js';

export const userController = {
  async getMe(req, res, next) {
    try {
      const user = await userService.getMe(req.user.id);
      res.status(200).json({
        success: true,
        data: {
          user,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async updateMe(req, res, next) {
    try {
      const user = await userService.updateMe(req.user.id, req.body);
      res.status(200).json({
        success: true,
        data: {
          user,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async getUserById(req, res, next) {
    try {
      const user = await userService.getUserById(req.user.id, req.params.userId);
      res.status(200).json({
        success: true,
        data: {
          user,
        },
      });
    } catch (err) {
      next(err);
    }
  },
};
