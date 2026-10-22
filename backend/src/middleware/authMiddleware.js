import { verifyAccessToken } from '../utils/jwt.js';
import { getDb } from '../config/database.js';
import { UnauthorizedError } from '../utils/errors.js';

export function authMiddleware(req, res, next) {
  try {
    const authHeader = req.headers.authorization;
    if (!authHeader) {
      throw new UnauthorizedError('Authorization header missing');
    }

    const parts = authHeader.split(' ');
    if (parts.length !== 2 || parts[0] !== 'Bearer') {
      throw new UnauthorizedError('Authorization header format must be: Bearer <token>');
    }

    const token = parts[1];
    const payload = verifyAccessToken(token);

    const db = getDb();
    const user = db
      .prepare(
        'SELECT id, email, name, phone, avatar_url as avatarUrl, is_active as isActive FROM users WHERE id = ?'
      )
      .get(payload.sub);

    if (!user) {
      throw new UnauthorizedError('User account not found');
    }

    if (user.isActive !== 1) {
      throw new UnauthorizedError('User account is deactivated');
    }

    req.user = {
      id: user.id,
      email: user.email,
      name: user.name,
      phone: user.phone,
      avatarUrl: user.avatarUrl,
    };

    next();
  } catch (error) {
    next(error);
  }
}

export const authenticate = authMiddleware;

export function optionalAuthMiddleware(req, res, next) {
  try {
    const authHeader = req.headers.authorization;
    if (!authHeader) {
      return next();
    }

    const parts = authHeader.split(' ');
    if (parts.length === 2 && parts[0] === 'Bearer') {
      try {
        const payload = verifyAccessToken(parts[1]);
        const db = getDb();
        const user = db
          .prepare(
            'SELECT id, email, name, phone, avatar_url as avatarUrl, is_active as isActive FROM users WHERE id = ?'
          )
          .get(payload.sub);

        if (user && user.isActive === 1) {
          req.user = {
            id: user.id,
            email: user.email,
            name: user.name,
            phone: user.phone,
            avatarUrl: user.avatarUrl,
          };
        }
      } catch (_) {
        // Token might be expired, but allow request to continue (e.g. for logout)
      }
    }
    next();
  } catch (error) {
    next(error);
  }
}

