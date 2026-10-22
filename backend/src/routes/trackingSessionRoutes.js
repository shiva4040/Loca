import { Router } from 'express';
import { trackingSessionController } from '../controllers/trackingSessionController.js';
import { authMiddleware } from '../middleware/authMiddleware.js';

const router = Router();
router.use(authMiddleware);

router.post('/', trackingSessionController.startSession);
router.get('/', trackingSessionController.getSessions);
router.post('/:sessionId/events', trackingSessionController.recordEvent);
router.post('/:sessionId/stop', trackingSessionController.stopSession);

export default router;
