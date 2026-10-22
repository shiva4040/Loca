import { Router } from 'express';
import { tripController } from '../controllers/tripController.js';
import { drivingEventController } from '../controllers/drivingEventController.js';
import { safetyScoreController } from '../controllers/safetyScoreController.js';
import { authMiddleware } from '../middleware/authMiddleware.js';

const router = Router();

router.use(authMiddleware);

router.get('/', tripController.getTrips);
router.get('/active', tripController.getActiveTrip);
router.get('/weekly-report', tripController.getWeeklyReport);
router.get('/:id', tripController.getTripById);
router.get('/:tripId/driving-events', drivingEventController.getTripDrivingEvents);
router.get('/:tripId/safety-score', safetyScoreController.getTripSafetyScore);

export default router;
