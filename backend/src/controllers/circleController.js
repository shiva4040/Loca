import { circleService } from '../services/circleService.js';

export const circleController = {
  async createCircle(req, res, next) {
    try {
      const circle = await circleService.createCircle(req.user.id, req.body);
      res.status(201).json({
        success: true,
        data: {
          circle,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async getMyCircles(req, res, next) {
    try {
      const circles = await circleService.getMyCircles(req.user.id);
      res.status(200).json({
        success: true,
        data: {
          circles,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async getCircleById(req, res, next) {
    try {
      const circle = await circleService.getCircleById(req.user.id, req.params.circleId);
      res.status(200).json({
        success: true,
        data: {
          circle,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async updateCircle(req, res, next) {
    try {
      const circle = await circleService.updateCircle(req.user.id, req.params.circleId, req.body);
      res.status(200).json({
        success: true,
        data: {
          circle,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async deleteCircle(req, res, next) {
    try {
      await circleService.deleteCircle(req.user.id, req.params.circleId);
      res.status(200).json({
        success: true,
        data: {
          message: 'Circle deleted successfully',
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async getMembers(req, res, next) {
    try {
      const members = await circleService.getCircleMembers(req.user.id, req.params.circleId);
      res.status(200).json({
        success: true,
        data: {
          members,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async updateMemberRole(req, res, next) {
    try {
      const { role } = req.body;
      const member = await circleService.updateMemberRole(
        req.user.id,
        req.params.circleId,
        req.params.userId,
        role
      );
      res.status(200).json({
        success: true,
        data: {
          member,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async removeMember(req, res, next) {
    try {
      await circleService.removeMember(
        req.user.id,
        req.params.circleId,
        req.params.userId
      );
      res.status(200).json({
        success: true,
        data: {
          message: 'Member removed successfully',
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async createInvitation(req, res, next) {
    try {
      const invitation = await circleService.createInvitation(
        req.user.id,
        req.params.circleId,
        req.body
      );
      res.status(201).json({
        success: true,
        data: {
          invitation,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async acceptInvitation(req, res, next) {
    try {
      const result = await circleService.acceptInvitation(
        req.user.id,
        req.user.email,
        req.params.id
      );
      res.status(200).json({
        success: true,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  },

  async rejectInvitation(req, res, next) {
    try {
      await circleService.rejectInvitation(
        req.user.id,
        req.user.email,
        req.params.id
      );
      res.status(200).json({
        success: true,
        data: {
          message: 'Invitation rejected',
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async joinCircle(req, res, next) {
    try {
      const code = req.body.inviteCode || req.body.token || req.body.code;
      const autoApprove = req.query.autoApprove === 'true' || req.body.autoApprove === true;
      const result = await circleService.joinCircle(req.user.id, req.user.email, code, { autoApprove });
      res.status(200).json({
        success: true,
        data: result.id && !result.status ? { circle: result } : result,
      });
    } catch (err) {
      next(err);
    }
  },

  async getPendingInvitations(req, res, next) {
    try {
      const invitations = await circleService.getPendingInvitations(req.user.email);
      res.status(200).json({
        success: true,
        data: {
          invitations,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async getJoinCode(req, res, next) {
    try {
      const codeRecord = await circleService.getActiveJoinCode(req.params.circleId, req.user.id);
      res.status(200).json({
        success: true,
        data: {
          joinCode: codeRecord,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async regenerateJoinCode(req, res, next) {
    try {
      const { expiresInDays, maxUses } = req.body || {};
      const newCode = await circleService.regenerateJoinCode(req.params.circleId, req.user.id, { expiresInDays, maxUses });
      res.status(200).json({
        success: true,
        data: {
          joinCode: newCode,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async revokeJoinCode(req, res, next) {
    try {
      const result = await circleService.revokeJoinCode(req.params.circleId, req.user.id);
      res.status(200).json({
        success: true,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  },

  async getJoinRequests(req, res, next) {
    try {
      const requests = await circleService.getJoinRequests(req.params.circleId, req.user.id);
      res.status(200).json({
        success: true,
        data: {
          requests,
        },
      });
    } catch (err) {
      next(err);
    }
  },

  async approveJoinRequest(req, res, next) {
    try {
      const wsManager = req.app.get('wsManager');
      const result = await circleService.approveJoinRequest(req.params.circleId, req.user.id, req.params.requestId, wsManager);
      res.status(200).json({
        success: true,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  },

  async rejectJoinRequest(req, res, next) {
    try {
      const wsManager = req.app.get('wsManager');
      const result = await circleService.rejectJoinRequest(req.params.circleId, req.user.id, req.params.requestId, wsManager);
      res.status(200).json({
        success: true,
        data: result,
      });
    } catch (err) {
      next(err);
    }
  },

  async getMyJoinRequests(req, res, next) {
    try {
      const requests = await circleService.getMyPendingJoinRequests(req.user.id);
      res.status(200).json({
        success: true,
        data: {
          requests,
        },
      });
    } catch (err) {
      next(err);
    }
  },
};
