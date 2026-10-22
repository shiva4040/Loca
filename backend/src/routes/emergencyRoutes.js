import express from 'express';
import { authenticate } from '../middleware/authMiddleware.js';
import { emergencyController } from '../controllers/emergencyController.js';

const router = express.Router();

router.use(authenticate);

router.post('/sos', emergencyController.triggerSos);
router.get('/history', emergencyController.getHistory);
router.get('/:id', emergencyController.getById);
router.post('/:id/acknowledge', emergencyController.acknowledge);
router.post('/:id/resolve', emergencyController.resolve);

export default router;
