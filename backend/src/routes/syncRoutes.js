import express from 'express';
import { authenticate } from '../middleware/authMiddleware.js';
import { syncController } from '../controllers/syncController.js';

const router = express.Router();

router.use(authenticate);

router.post('/', syncController.syncBatch);

export default router;
