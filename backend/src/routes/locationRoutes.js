import { Router } from 'express';
import { locationController } from '../controllers/locationController.js';
import { telemetryController } from '../controllers/telemetryController.js';
import { authMiddleware } from '../middleware/authMiddleware.js';

const router = Router();

router.use(authMiddleware);

router.post('/update', locationController.updateLocation);
router.post('/heartbeat', locationController.heartbeat);
router.post('/checkin', locationController.updateLocation);
router.post('/batch', locationController.batchUpdate);
router.post('/telemetry', telemetryController.ingestTelemetry);
router.get('/circle/:circleId', locationController.getCircleLocations);
router.get('/user/:userId', locationController.getUserLocation);
router.get('/user/:userId/history', locationController.getUserLocationHistory);

export default router;
