import { Router } from 'express';
import { userController } from '../controllers/userController.js';
import { locationController } from '../controllers/locationController.js';
import { telemetryController } from '../controllers/telemetryController.js';
import { drivingEventController } from '../controllers/drivingEventController.js';
import { safetyScoreController } from '../controllers/safetyScoreController.js';
import { authMiddleware } from '../middleware/authMiddleware.js';

const router = Router();

router.use(authMiddleware);

router.get('/me', userController.getMe);
router.patch('/me', userController.updateMe);
router.get('/:userId/location/history', locationController.getUserLocationHistory);
router.get('/:userId/location', locationController.getUserLocation);
router.get('/:userId/telemetry', telemetryController.getTelemetry);
router.get('/:userId/driving-events', drivingEventController.getUserDrivingEvents);
router.get('/:userId/safety-score', safetyScoreController.getUserSafetyScore);
router.get('/:userId', userController.getUserById);

export default router;
