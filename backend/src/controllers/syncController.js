import { syncService } from '../services/syncService.js';

export const syncController = {
  async syncBatch(req, res, next) {
    try {
      const items = req.body.items || req.body.events || req.body;
      const result = await syncService.processBatch(req.user.id, items);
      res.status(200).json(result);
    } catch (err) {
      next(err);
    }
  },
};
