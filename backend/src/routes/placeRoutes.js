import { Router } from 'express';
import { placeController } from '../controllers/placeController.js';
import { authMiddleware } from '../middleware/authMiddleware.js';

const router = Router();

router.use(authMiddleware);

router.post('/', placeController.createPlace);
router.get('/', placeController.getPlaces);
router.patch('/:id', placeController.updatePlace);
router.delete('/:id', placeController.deletePlace);

export default router;
