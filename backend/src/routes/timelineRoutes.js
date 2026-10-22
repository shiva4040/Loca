import { Router } from 'express';
import { timelineController } from '../controllers/timelineController.js';
import { authMiddleware } from '../middleware/authMiddleware.js';

const router = Router();

router.post('/circles/:circleId/timeline', authMiddleware, timelineController.recordEvent);
router.get('/circles/:circleId/timeline', authMiddleware, timelineController.getTimeline);


export default router;
