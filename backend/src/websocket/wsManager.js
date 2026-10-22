import { WebSocketServer, WebSocket } from 'ws';
import url from 'url';
import { verifyAccessToken } from '../utils/jwt.js';
import { getDb } from '../config/database.js';
import { assertCircleMember } from '../middleware/circleAuthMiddleware.js';
import { locationService, setWsBroadcaster, setUserOnlineChecker } from '../services/locationService.js';
import { setGeofenceWsBroadcaster } from '../services/geofenceService.js';
import { setTripWsBroadcaster } from '../services/tripService.js';
import { setDrivingEventWsBroadcaster } from '../services/drivingEventService.js';
import { accidentService, setAccidentWsBroadcaster } from '../services/accidentService.js';
import { emergencyService, setEmergencyWsBroadcaster } from '../services/emergencyService.js';
import { setCircleWsBroadcaster } from '../services/circleService.js';
import { setPlaceWsBroadcaster } from '../services/placeService.js';
import { setNotificationWsBroadcaster } from '../services/notificationService.js';
import { setUserWsBroadcaster } from '../services/userService.js';
import { setTimelineWsBroadcaster } from '../services/timelineService.js';
import { setImpactWsBroadcaster } from '../services/impactService.js';

export class WebSocketManager {
  constructor(server) {
    this.server = server;
    this.wss = new WebSocketServer({ noServer: true });

    // circleId -> Set<WebSocket>
    this.circleSubscribers = new Map();

    // userId -> Set<WebSocket>
    this.userSockets = new Map();

    // Wire up user online checker for presence separation
    setUserOnlineChecker((userId) => this.isUserConnected(userId));

    // Attach upgrade handler to HTTP server
    this.server.on('upgrade', (request, socket, head) => {
      const parsedUrl = new URL(request.url, 'http://localhost');
      const pathname = parsedUrl.pathname;
      // Accept /ws and root / for client compatibility
      if (pathname === '/ws' || pathname === '/') {
        this.wss.handleUpgrade(request, socket, head, (ws) => {
          this.wss.emit('connection', ws, request);
        });
      }
    });

    this.wss.on('connection', (ws, request) => {
      this.handleConnection(ws, request);
    });

    // Setup broadcaster callback for locationService REST updates
    setWsBroadcaster((circleId, payload, senderUserId) => {
      this.broadcastToCircle(circleId, payload, senderUserId);
    });

    // Setup broadcaster callback for geofenceService events (Phase 11)
    setGeofenceWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for tripService events (Phase 12)
    setTripWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for drivingEventService events (Phase 14)
    setDrivingEventWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for accidentService events (Phase 16)
    setAccidentWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for impactService events
    setImpactWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for emergencyService events (Phases 17 & 18)
    setEmergencyWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for circleService events
    setCircleWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for placeService events
    setPlaceWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for notificationService events
    setNotificationWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for userService profile events
    setUserWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Setup broadcaster callback for timeline events
    setTimelineWsBroadcaster((circleId, payload) => {
      this.broadcastToCircle(circleId, payload);
    });

    // Heartbeat ping interval (every 30 seconds)
    this.heartbeatInterval = setInterval(() => {
      for (const ws of this.wss.clients) {
        if (ws.isAlive === false) {
          this.cleanupSocket(ws);
          ws.terminate();
          continue;
        }
        ws.isAlive = false;
        ws.ping();
      }
    }, 30000);

    this.wss.on('close', () => {
      clearInterval(this.heartbeatInterval);
    });
  }

  /**
   * Authenticates socket during connection or initial handshake.
   */
  authenticateRequest(request) {
    try {
      const parsedUrl = new URL(request.url, 'http://localhost');
      const queryToken = parsedUrl.searchParams.get('token') || parsedUrl.searchParams.get('accessToken');

      let token = queryToken;
      if (!token && request.headers.authorization) {
        const parts = request.headers.authorization.split(' ');
        if (parts.length === 2 && parts[0] === 'Bearer') {
          token = parts[1];
        }
      }

      if (!token) {
        return null;
      }

      const payload = verifyAccessToken(token);
      const db = getDb();
      const user = db
        .prepare('SELECT id, name, is_active FROM users WHERE id = ?')
        .get(payload.sub);

      if (!user || user.is_active !== 1) {
        return null;
      }

      return {
        id: user.id,
        name: user.name,
      };
    } catch {
      return null;
    }
  }

  handleConnection(ws, request) {
    ws.isAlive = true;
    ws.subscribedCircles = new Set();

    ws.on('pong', () => {
      ws.isAlive = true;
    });

    // Attempt handshake auth
    const authUser = this.authenticateRequest(request);
    if (authUser) {
      ws.userId = authUser.id;
      ws.userName = authUser.name;
      ws.isAuthenticated = true;
      this.registerUserSocket(authUser.id, ws);
      this.sendJson(ws, {
        type: 'AUTH_SUCCESS',
        userId: authUser.id,
      });
    } else {
      ws.isAuthenticated = false;
      // Allow 5 seconds for client to send AUTH message if token wasn't in handshake URL
      ws.authTimeout = setTimeout(() => {
        if (!ws.isAuthenticated) {
          this.sendJson(ws, {
            type: 'ERROR',
            code: 'UNAUTHORIZED',
            message: 'Authentication required. Connection closed.',
          });
          ws.close(4401, 'Unauthorized');
        }
      }, 5000);
    }

    ws.on('message', async (data) => {
      try {
        const message = JSON.parse(data.toString());
        await this.handleMessage(ws, message);
      } catch (err) {
        this.sendJson(ws, {
          type: 'ERROR',
          code: 'INVALID_MESSAGE',
          message: err.message || 'Failed to process message',
        });
      }
    });

    ws.on('close', () => {
      this.cleanupSocket(ws);
    });

    ws.on('error', () => {
      this.cleanupSocket(ws);
    });
  }

  async handleMessage(ws, message) {
    if (!message || typeof message !== 'object') {
      return;
    }

    // Handle inline AUTH event
    if (message.type === 'AUTH') {
      const token = message.token;
      if (!token) {
        this.sendJson(ws, {
          type: 'ERROR',
          code: 'UNAUTHORIZED',
          message: 'Token required for authentication',
        });
        return;
      }
      try {
        const payload = verifyAccessToken(token);
        const db = getDb();
        const user = db
          .prepare('SELECT id, name, is_active FROM users WHERE id = ?')
          .get(payload.sub);

        if (!user || user.is_active !== 1) {
          throw new Error('User not found or inactive');
        }

        ws.userId = user.id;
        ws.userName = user.name;
        ws.isAuthenticated = true;
        this.registerUserSocket(user.id, ws);
        if (ws.authTimeout) clearTimeout(ws.authTimeout);

        this.sendJson(ws, {
          type: 'AUTH_SUCCESS',
          userId: user.id,
        });
      } catch (err) {
        this.sendJson(ws, {
          type: 'ERROR',
          code: 'UNAUTHORIZED',
          message: 'Invalid or expired token',
        });
      }
      return;
    }

    // All subsequent events require an authenticated socket
    if (!ws.isAuthenticated || !ws.userId) {
      this.sendJson(ws, {
        type: 'ERROR',
        code: 'UNAUTHORIZED',
        message: 'Socket not authenticated. Send AUTH message with valid token first.',
      });
      return;
    }

    switch (message.type) {
      case 'PING':
      case 'HEARTBEAT': {
        if (ws.userId) {
          const circleId = message.circleId || (ws.subscribedCircles && ws.subscribedCircles.size > 0 ? [...ws.subscribedCircles][0] : null);
          locationService.recordHeartbeat(ws.userId, circleId, message.battery).catch((err) => {
            console.error('[Heartbeat Error]', err.message);
          });
        }
        this.sendJson(ws, { type: 'PONG', timestamp: Date.now() });
        break;
      }

      case 'SUBSCRIBE_CIRCLE':
        await this.handleSubscribeCircle(ws, message);
        break;

      case 'UNSUBSCRIBE_CIRCLE':
        this.handleUnsubscribeCircle(ws, message);
        break;

      case 'LOCATION_UPDATE':
        await this.handleLocationUpdate(ws, message);
        break;

      case 'EMERGENCY_SOS':
        await this.handleEmergencySos(ws, message);
        break;

      case 'ACCIDENT_DETECTED':
        await this.handleAccidentDetected(ws, message);
        break;

      default:
        this.sendJson(ws, {
          type: 'ERROR',
          code: 'UNKNOWN_EVENT',
          message: `Event type '${message.type}' is not supported`,
        });
        break;
    }
  }

  async handleSubscribeCircle(ws, message) {
    const { circleId } = message;
    if (!circleId || typeof circleId !== 'string') {
      this.sendJson(ws, {
        type: 'ERROR',
        code: 'VALIDATION_ERROR',
        message: 'circleId is required to subscribe',
      });
      return;
    }

    try {
      // Phase 6 Authorization: Verify user is an ACTIVE member of this circle
      assertCircleMember(circleId, ws.userId);

      // Register socket in subscribers map
      if (!this.circleSubscribers.has(circleId)) {
        this.circleSubscribers.set(circleId, new Set());
      }
      this.circleSubscribers.get(circleId).add(ws);
      ws.subscribedCircles.add(circleId);

      this.sendJson(ws, {
        type: 'SUBSCRIBED',
        circleId,
      });

      // Phase 8.8: Send initial CIRCLE_MEMBERS_SYNC with latest member locations
      const { members } = await locationService.getCircleLocations(ws.userId, circleId);
      this.sendJson(ws, {
        type: 'CIRCLE_MEMBERS_SYNC',
        circleId,
        members: members.map((m) => ({
          id: m.userId,
          userId: m.userId,
          name: m.name,
          role: m.role,
          latitude: m.latitude,
          longitude: m.longitude,
          accuracy: m.accuracy,
          speed: m.speed,
          bearing: m.bearing,
          battery: m.battery,
          online: m.onlineState === 'LIVE',
          activity: m.motionState,
          locationState: m.locationState,
          lastUpdated: m.lastUpdated,
          timestamp: m.timestamp ? new Date(m.timestamp).getTime() : null,
          presenceTimestamp: m.presenceTimestamp,
        })),
      });
    } catch (err) {
      this.sendJson(ws, {
        type: 'ERROR',
        code: err.errorCode || 'FORBIDDEN',
        message: err.message || 'Failed to subscribe to circle',
      });
    }
  }

  handleUnsubscribeCircle(ws, message) {
    const { circleId } = message;
    if (circleId && this.circleSubscribers.has(circleId)) {
      this.circleSubscribers.get(circleId).delete(ws);
      ws.subscribedCircles.delete(circleId);
      this.sendJson(ws, {
        type: 'UNSUBSCRIBED',
        circleId,
      });
    }
  }

  async handleLocationUpdate(ws, message) {
    const circleId = message.circleId;
    if (!circleId) {
      this.sendJson(ws, {
        type: 'ERROR',
        code: 'VALIDATION_ERROR',
        message: 'circleId is required for LOCATION_UPDATE',
      });
      return;
    }

    // Location payload can be nested in message.location or flat in message
    const locData = message.location || message;

    try {
      // Phase 6: Authenticated user identity is strictly ws.userId
      const updatePayload = {
        circleId,
        latitude: locData.latitude,
        longitude: locData.longitude,
        accuracy: locData.accuracy,
        speed: locData.speed,
        bearing: locData.bearing,
        altitude: locData.altitude,
        battery: locData.battery,
        motionState: locData.motionState || locData.activity,
        onlineState: locData.onlineState || 'LIVE',
        timestamp: locData.timestamp,
      };

      // Persist to database (locations + location_history) and auto-broadcasts
      const saved = await locationService.updateLocation(ws.userId, updatePayload);

      this.sendJson(ws, {
        type: 'LOCATION_ACK',
        circleId,
        timestamp: saved.timestamp,
      });
    } catch (err) {
      this.sendJson(ws, {
        type: 'ERROR',
        code: err.errorCode || 'VALIDATION_ERROR',
        message: err.message || 'Failed to process location update',
      });
    }
  }

  async handleEmergencySos(ws, message) {
    const circleId = message.circleId;
    if (!circleId) {
      this.sendJson(ws, {
        type: 'ERROR',
        code: 'VALIDATION_ERROR',
        message: 'circleId is required for EMERGENCY_SOS',
      });
      return;
    }

    try {
      const emergency = await emergencyService.triggerManualSos(ws.userId, {
        circleId,
        latitude: message.latitude,
        longitude: message.longitude,
        accuracy: message.accuracy,
        timestamp: message.timestamp,
        message: message.message,
      });

      this.sendJson(ws, {
        type: 'EMERGENCY_SOS_ACK',
        circleId,
        emergencyId: emergency.id,
        status: emergency.status,
      });
    } catch (err) {
      this.sendJson(ws, {
        type: 'ERROR',
        code: err.errorCode || 'EMERGENCY_ERROR',
        message: err.message || 'Failed to trigger SOS',
      });
    }
  }

  async handleAccidentDetected(ws, message) {
    const circleId = message.circleId;
    if (!circleId) {
      this.sendJson(ws, {
        type: 'ERROR',
        code: 'VALIDATION_ERROR',
        message: 'circleId is required for ACCIDENT_DETECTED',
      });
      return;
    }

    try {
      const candidate = await accidentService.detectAccident(ws.userId, message);
      this.sendJson(ws, {
        type: 'ACCIDENT_DETECTED_ACK',
        circleId,
        accidentId: candidate.id,
        status: candidate.status,
      });
    } catch (err) {
      this.sendJson(ws, {
        type: 'ERROR',
        code: err.errorCode || 'ACCIDENT_ERROR',
        message: err.message || 'Failed to process accident detection',
      });
    }
  }

  /**
   * Broadcasts real-time message strictly to authorized subscribers of circleId.
   */
  broadcastToCircle(circleId, payload, senderUserId = null) {
    const subscribers = this.circleSubscribers.get(circleId);
    if (!subscribers || subscribers.size === 0) {
      return;
    }

    const jsonString = JSON.stringify(payload);

    for (const client of subscribers) {
      if (client.readyState === WebSocket.OPEN) {
        // Broadcast to other members, or all subscribers
        client.send(jsonString);
      }
    }
  }

  registerUserSocket(userId, ws) {
    if (!userId) return;
    if (!this.userSockets.has(userId)) {
      this.userSockets.set(userId, new Set());
    }
    this.userSockets.get(userId).add(ws);
  }

  isUserConnected(userId) {
    const sockets = this.userSockets.get(userId);
    if (!sockets || sockets.size === 0) return false;
    for (const ws of sockets) {
      if (ws.readyState === WebSocket.OPEN) return true;
    }
    return false;
  }

  cleanupSocket(ws) {
    if (ws.authTimeout) {
      clearTimeout(ws.authTimeout);
    }
    if (ws.userId && this.userSockets.has(ws.userId)) {
      this.userSockets.get(ws.userId).delete(ws);
      if (this.userSockets.get(ws.userId).size === 0) {
        this.userSockets.delete(ws.userId);
      }
    }
    if (ws.subscribedCircles) {
      for (const circleId of ws.subscribedCircles) {
        if (this.circleSubscribers.has(circleId)) {
          this.circleSubscribers.get(circleId).delete(ws);
          if (this.circleSubscribers.get(circleId).size === 0) {
            this.circleSubscribers.delete(circleId);
          }
        }
      }
      ws.subscribedCircles.clear();
    }
  }

  sendJson(ws, data) {
    if (ws && ws.readyState === WebSocket.OPEN) {
      ws.send(JSON.stringify(data));
    }
  }

  close() {
    if (this.heartbeatInterval) {
      clearInterval(this.heartbeatInterval);
      this.heartbeatInterval = null;
    }
    for (const client of this.wss.clients) {
      try {
        if (client.readyState === WebSocket.OPEN || client.readyState === WebSocket.CONNECTING) {
          client.close(1001, 'Server shutting down');
        }
      } catch (_) {
        try { client.terminate(); } catch (_) {}
      }
    }
    setTimeout(() => {
      for (const client of this.wss.clients) {
        try { client.terminate(); } catch (_) {}
      }
    }, 1000).unref();

    this.wss.close();
  }
}

