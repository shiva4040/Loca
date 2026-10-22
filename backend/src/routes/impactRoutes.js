import express from 'express';
import { authenticate } from '../middleware/authMiddleware.js';
import { impactController } from '../controllers/impactController.js';

const router = express.Router();

router.use(authenticate);

router.post('/events', impactController.record);
router.get('/events', impactController.getEvents);
router.get('/events/:id', impactController.getById);
router.post('/events/:id/respond', impactController.respond);

export default router;
