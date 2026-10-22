import express from 'express';
import { authenticate } from '../middleware/authMiddleware.js';
import { accidentController } from '../controllers/accidentController.js';

const router = express.Router();

router.use(authenticate);

router.post('/detect', accidentController.detect);
router.get('/history', accidentController.getHistory);
router.get('/:id', accidentController.getById);
router.post('/:id/cancel', accidentController.cancel);
router.post('/:id/activate', accidentController.activate);
router.post('/:id/acknowledge', accidentController.acknowledge);
router.post('/:id/resolve', accidentController.resolve);

export default router;
