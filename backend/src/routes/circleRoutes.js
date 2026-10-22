import { Router } from 'express';
import { circleController } from '../controllers/circleController.js';
import { locationController } from '../controllers/locationController.js';
import { geofenceController } from '../controllers/geofenceController.js';
import { safetyScoreController } from '../controllers/safetyScoreController.js';
import { authMiddleware } from '../middleware/authMiddleware.js';

// Router for /api/circles
const circleRouter = Router();

// Router for /api/invitations
const invitationRouter = Router();

// All circle routes require authentication
circleRouter.use(authMiddleware);
invitationRouter.use(authMiddleware);

// Circle CRUD
circleRouter.post('/', circleController.createCircle);
circleRouter.get('/', circleController.getMyCircles);
circleRouter.post('/join', circleController.joinCircle);
circleRouter.get('/join-requests/my', circleController.getMyJoinRequests);
circleRouter.get('/:circleId', circleController.getCircleById);
circleRouter.patch('/:circleId', circleController.updateCircle);
circleRouter.delete('/:circleId', circleController.deleteCircle);

// Circle Members & Locations
circleRouter.get('/:circleId/members', circleController.getMembers);
circleRouter.get('/:circleId/locations', locationController.getCircleLocations);
circleRouter.get('/:circleId/geofences', geofenceController.getCircleGeofences);
circleRouter.get('/:circleId/geofence-events', geofenceController.getGeofenceEvents);
circleRouter.get('/:circleId/visits', geofenceController.getPlaceVisits);
circleRouter.get('/:circleId/safety-score', safetyScoreController.getCircleSafetyScore);
circleRouter.patch('/:circleId/members/:userId', circleController.updateMemberRole);
circleRouter.delete('/:circleId/members/:userId', circleController.removeMember);

// Circle Join Codes & Requests
circleRouter.get('/:circleId/join-code', circleController.getJoinCode);
circleRouter.post('/:circleId/join-code/regenerate', circleController.regenerateJoinCode);
circleRouter.post('/:circleId/join-code/revoke', circleController.revokeJoinCode);
circleRouter.get('/:circleId/join-requests', circleController.getJoinRequests);
circleRouter.post('/:circleId/join-requests/:requestId/approve', circleController.approveJoinRequest);
circleRouter.post('/:circleId/join-requests/:requestId/reject', circleController.rejectJoinRequest);

// Circle Invitations
circleRouter.post('/:circleId/invitations', circleController.createInvitation);

// Invitation Accept/Reject & Listing endpoints (/api/invitations/...)
invitationRouter.get('/', circleController.getPendingInvitations);
invitationRouter.get('/my', circleController.getPendingInvitations);
invitationRouter.get('/join-requests/my', circleController.getMyJoinRequests);
invitationRouter.post('/:id/accept', circleController.acceptInvitation);
invitationRouter.post('/:id/reject', circleController.rejectInvitation);

export default circleRouter;
export { circleRouter, invitationRouter, invitationRouter as invitationRoutes };
