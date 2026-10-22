import { Router } from 'express';
import { geofenceController } from '../controllers/geofenceController.js';
import { authMiddleware } from '../middleware/authMiddleware.js';

const router = Router();

router.use(authMiddleware);

router.post('/', geofenceController.createOrUpdate);
router.get('/visits', geofenceController.getPlaceVisits);
router.patch('/:id', geofenceController.updateGeofence);

export default router;
