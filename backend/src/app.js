import express from 'express';
import cors from 'cors';
import { config } from './config/env.js';
import { getDb } from './config/database.js';
import authRoutes from './routes/authRoutes.js';
import userRoutes from './routes/userRoutes.js';
import circleRoutes, { invitationRoutes } from './routes/circleRoutes.js';
import locationRoutes from './routes/locationRoutes.js';
import placeRoutes from './routes/placeRoutes.js';
import geofenceRoutes from './routes/geofenceRoutes.js';
import tripRoutes from './routes/tripRoutes.js';
import accidentRoutes from './routes/accidentRoutes.js';
import emergencyRoutes from './routes/emergencyRoutes.js';
import notificationRoutes from './routes/notificationRoutes.js';
import syncRoutes from './routes/syncRoutes.js';
import trackingSessionRoutes from './routes/trackingSessionRoutes.js';
import timelineRoutes from './routes/timelineRoutes.js';
import impactRoutes from './routes/impactRoutes.js';
import { errorMiddleware, notFoundHandler } from './middleware/errorMiddleware.js';

export function createApp() {
  const app = express();

  // Basic Security Headers
  app.use((req, res, next) => {
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('X-Frame-Options', 'DENY');
    res.setHeader('X-XSS-Protection', '1; mode=block');
    next();
  });

  // CORS Configuration
  app.use(
    cors({
      origin: config.corsOrigin === '*' ? true : config.corsOrigin,
      credentials: true,
      methods: ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS'],
      allowedHeaders: ['Content-Type', 'Authorization'],
    })
  );

  // JSON request parsing
  app.use(express.json({ limit: '1mb' }));

  // Health Check Endpoint
  const healthCheckHandler = (req, res) => {
    let dbStatus = 'disconnected';
    try {
      const db = getDb();
      const test = db.prepare('SELECT 1 as alive').get();
      if (test && test.alive === 1) {
        dbStatus = 'connected';
      }
    } catch {
      dbStatus = 'error';
    }

    res.status(200).json({
      success: true,
      message: 'Loca backend is running',
      data: {
        service: 'loca-backend',
        database: dbStatus,
      },
    });
  };

  app.get('/api/health', healthCheckHandler);
  app.get('/health', healthCheckHandler); // Root alias

  // API Routes
  app.use('/api/auth', authRoutes);
  app.use('/api/users', userRoutes);
  app.use('/api/circles', circleRoutes);
  app.use('/api/invitations', invitationRoutes);
  app.use('/api/v1/locations', locationRoutes);
  app.use('/api/locations', locationRoutes);
  app.use('/api/places', placeRoutes);
  app.use('/api/geofences', geofenceRoutes);
  app.use('/api/trips', tripRoutes);
  app.use('/api/v1/accidents', accidentRoutes);
  app.use('/api/accidents', accidentRoutes);
  app.use('/api/v1/emergency', emergencyRoutes);
  app.use('/api/emergency', emergencyRoutes);
  app.use('/api/v1/notifications', notificationRoutes);
  app.use('/api/notifications', notificationRoutes);
  app.use('/api/v1/sync', syncRoutes);
  app.use('/api/sync', syncRoutes);
  app.use('/api/tracking/sessions', trackingSessionRoutes);
  app.use('/api', timelineRoutes);
  app.use('/api/v1/impact', impactRoutes);
  app.use('/api/impact', impactRoutes);

  // 404 Handler
  app.use(notFoundHandler);

  // Centralized Error Middleware
  app.use(errorMiddleware);

  return app;
}
