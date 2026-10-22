import { Router } from 'express';
import { authController } from '../controllers/authController.js';
import { authMiddleware, optionalAuthMiddleware } from '../middleware/authMiddleware.js';

const router = Router();

router.post('/register', authController.register);
router.post('/login', authController.login);
router.post('/refresh', authController.refresh);
router.post('/logout', optionalAuthMiddleware, authController.logout);
router.get('/me', authMiddleware, authController.getMe);

export default router;
