import http from 'http';
import { config, validateEnv } from './config/env.js';
import { initDatabase, closeDb } from './config/database.js';
import { createApp } from './app.js';
import { WebSocketManager } from './websocket/wsManager.js';
import { startKeepAlive, stopKeepAlive } from './utils/keepAlive.js';

let serverInstance = null;
let wsManagerInstance = null;
let isShuttingDown = false;
let shutdownTimer = null;
let activeConnectionsDrainTimer = null;

const SHUTDOWN_GRACE_PERIOD_MS = 5000;
const SHUTDOWN_TIMEOUT_MS = 10000;

export async function startServer() {
  try {
    // 1 & 2. Validate configuration
    validateEnv();

    // 3 & 4. Initialize SQLite and run migrations
    console.log('[Startup] Initializing SQLite database...');
    initDatabase();
    console.log('[Startup] Database initialized and migrations verified.');

    // 5. Create Express app
    const app = createApp();

    // 6. Start HTTP server and attach WebSocket Manager
    const server = http.createServer(app);
    serverInstance = server;

    server.on('error', (err) => {
      if (err.code === 'EADDRINUSE') {
        console.error(`[Startup Error] Port ${config.port} is already in use by another process.`);
      } else {
        console.error('[Startup Error] HTTP Server error:', err.message);
      }
      process.exit(1);
    });

    const wsManager = new WebSocketManager(server);
    wsManagerInstance = wsManager;
    app.set('wsManager', wsManager);

    server.listen(config.port, () => {
      console.log(`[Loca Backend] Server listening on port ${config.port} (Environment: ${config.nodeEnv})`);
      console.log(`[Loca Backend] Health endpoint: http://localhost:${config.port}/api/health`);
      console.log(`[Loca Backend] WebSocket endpoint: ws://localhost:${config.port}/ws`);

      // Start auto keep-alive worker for cloud deployment
      startKeepAlive();
    });

    return { app, server, wsManager };
  } catch (error) {
    console.error('[Startup Error] Failed to start server:', error.message);
    process.exit(1);
  }
}

// Graceful shutdown handling
export function handleShutdown(signal) {
  // Prevent duplicate concurrent shutdown runs
  if (isShuttingDown) {
    return;
  }
  isShuttingDown = true;

  console.log(`\n[Shutdown] Received ${signal}. Closing server gracefully...`);

  // Stop auto keep-alive worker
  stopKeepAlive();

  // 1. Close active WebSocket connections and broadcasters
  if (wsManagerInstance) {
    try {
      wsManagerInstance.close();
    } catch (err) {
      console.error('[Shutdown Error] Error closing WebSocket manager:', err.message);
    }
  }

  // 2. Stop accepting new HTTP requests and drain connections
  if (serverInstance) {
    // Stop accepting new connections
    serverInstance.close(() => {
      if (shutdownTimer) {
        clearTimeout(shutdownTimer);
        shutdownTimer = null;
      }
      if (activeConnectionsDrainTimer) {
        clearTimeout(activeConnectionsDrainTimer);
        activeConnectionsDrainTimer = null;
      }
      console.log('[Shutdown] HTTP server closed.');
      closeDb();
      process.exit(0);
    });

    // Close idle keep-alive sockets immediately
    if (typeof serverInstance.closeIdleConnections === 'function') {
      try {
        serverInstance.closeIdleConnections();
      } catch (_) {}
    }

    // After a grace period, drain any stubborn active connections so server.close() completes
    activeConnectionsDrainTimer = setTimeout(() => {
      if (typeof serverInstance.closeAllConnections === 'function') {
        try {
          serverInstance.closeAllConnections();
        } catch (_) {}
      }
    }, SHUTDOWN_GRACE_PERIOD_MS).unref();

    // Fallback timer: only fires if server.close() completely hangs
    shutdownTimer = setTimeout(() => {
      console.error('[Shutdown] Forcefully shutting down after timeout.');
      if (typeof serverInstance.closeAllConnections === 'function') {
        try {
          serverInstance.closeAllConnections();
        } catch (_) {}
      }
      closeDb();
      process.exit(1);
    }, SHUTDOWN_TIMEOUT_MS).unref();
  } else {
    closeDb();
    process.exit(0);
  }
}

process.on('SIGINT', () => handleShutdown('SIGINT'));
process.on('SIGTERM', () => handleShutdown('SIGTERM'));
process.on('SIGHUP', () => handleShutdown('SIGHUP'));
process.on('SIGBREAK', () => handleShutdown('SIGBREAK'));

// Auto-start server if executed directly
if (process.argv[1] && process.argv[1].endsWith('server.js')) {
  startServer();
}
