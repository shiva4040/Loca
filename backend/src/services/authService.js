import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { hashPassword, verifyPassword } from '../utils/password.js';
import {
  signAccessToken,
  generateRefreshToken,
  hashRefreshToken,
} from '../utils/jwt.js';
import {
  ValidationError,
  UnauthorizedError,
  ConflictError,
} from '../utils/errors.js';
import {
  normalizeEmail,
  validateName,
  validatePassword,
} from '../utils/validation.js';
import { generateMemberId } from '../utils/idGenerator.js';

export const authService = {
  /**
   * Registers a new user and issues auth tokens.
   */
  async register({ name, email, password }) {
    const validName = validateName(name);
    const validEmail = normalizeEmail(email);
    const validPassword = validatePassword(password);

    const db = getDb();

    // Check if email already registered
    const existing = db.prepare('SELECT id FROM users WHERE email = ?').get(validEmail);
    if (existing) {
      throw new ConflictError('An account with this email already exists');
    }

    const userId = crypto.randomUUID();
    const passwordHash = await hashPassword(validPassword);
    const now = new Date().toISOString();

    // Generate unique, non-sequential public member ID (LOC-XXXX-XXXX)
    let memberId = generateMemberId();
    for (let attempt = 0; attempt < 5; attempt++) {
      const exists = db.prepare('SELECT id FROM users WHERE member_id = ?').get(memberId);
      if (!exists) break;
      memberId = generateMemberId();
    }

    // Generate tokens
    const rawRefreshToken = generateRefreshToken();
    const tokenHash = hashRefreshToken(rawRefreshToken);
    const refreshTokenId = crypto.randomUUID();
    const sessionId = crypto.randomUUID();

    // 30 days expiration for refresh token
    const refreshExpiresAt = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString();

    // Execute user creation in transaction
    const createUserTx = db.transaction(() => {
      db.prepare(`
        INSERT INTO users (id, email, password_hash, name, member_id, created_at, updated_at, is_active)
        VALUES (?, ?, ?, ?, ?, ?, ?, 1)
      `).run(userId, validEmail, passwordHash, validName, memberId, now, now);

      db.prepare(`
        INSERT INTO refresh_tokens (id, user_id, token_hash, expires_at, created_at)
        VALUES (?, ?, ?, ?, ?)
      `).run(refreshTokenId, userId, tokenHash, refreshExpiresAt, now);

      db.prepare(`
        INSERT INTO sessions (id, user_id, refresh_token_id, created_at, last_seen_at, expires_at)
        VALUES (?, ?, ?, ?, ?, ?)
      `).run(sessionId, userId, refreshTokenId, now, now, refreshExpiresAt);
    });

    createUserTx();

    const accessToken = signAccessToken(userId);

    const user = {
      id: userId,
      memberId,
      name: validName,
      email: validEmail,
      phone: null,
      avatarUrl: null,
      createdAt: now,
      updatedAt: now,
    };

    return {
      user,
      accessToken,
      refreshToken: rawRefreshToken,
    };
  },

  /**
   * Authenticates user credentials and issues new auth tokens.
   */
  async login({ email, password }, deviceInfo = null, ipAddress = null) {
    if (!email || !password) {
      throw new UnauthorizedError('Invalid email or password.');
    }

    let normalized;
    try {
      normalized = normalizeEmail(email);
    } catch {
      throw new UnauthorizedError('Invalid email or password.');
    }

    const db = getDb();
    const user = db.prepare(`
      SELECT id, email, password_hash, name, member_id, phone, avatar_url, created_at, updated_at, is_active
      FROM users WHERE email = ?
    `).get(normalized);

    // Generic error if user not found or inactive
    if (!user || user.is_active !== 1) {
      throw new UnauthorizedError('Invalid email or password.');
    }

    // Verify password with scrypt
    const isPasswordValid = await verifyPassword(password, user.password_hash);
    if (!isPasswordValid) {
      throw new UnauthorizedError('Invalid email or password.');
    }

    const now = new Date().toISOString();
    const rawRefreshToken = generateRefreshToken();
    const tokenHash = hashRefreshToken(rawRefreshToken);
    const refreshTokenId = crypto.randomUUID();
    const sessionId = crypto.randomUUID();
    const refreshExpiresAt = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString();

    const loginTx = db.transaction(() => {
      db.prepare(`UPDATE users SET last_login_at = ? WHERE id = ?`).run(now, user.id);

      db.prepare(`
        INSERT INTO refresh_tokens (id, user_id, token_hash, expires_at, created_at, device_info, ip_address)
        VALUES (?, ?, ?, ?, ?, ?, ?)
      `).run(refreshTokenId, user.id, tokenHash, refreshExpiresAt, now, deviceInfo, ipAddress);

      db.prepare(`
        INSERT INTO sessions (id, user_id, refresh_token_id, created_at, last_seen_at, expires_at, device_info, ip_address)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
      `).run(sessionId, user.id, refreshTokenId, now, now, refreshExpiresAt, deviceInfo, ipAddress);
    });

    loginTx();

    const accessToken = signAccessToken(user.id);

    return {
      user: {
        id: user.id,
        memberId: user.member_id || '',
        name: user.name,
        email: user.email,
        phone: user.phone,
        avatarUrl: user.avatar_url,
        createdAt: user.created_at,
        updatedAt: user.updated_at,
      },
      accessToken,
      refreshToken: rawRefreshToken,
    };
  },

  /**
   * Refreshes access token and rotates refresh token.
   */
  async refresh(refreshToken) {
    if (!refreshToken || typeof refreshToken !== 'string') {
      throw new ValidationError('Refresh token is required');
    }

    const tokenHash = hashRefreshToken(refreshToken);
    const db = getDb();

    const storedToken = db.prepare(`
      SELECT id, user_id, token_hash, expires_at, revoked_at
      FROM refresh_tokens
      WHERE token_hash = ?
    `).get(tokenHash);

    if (!storedToken) {
      throw new UnauthorizedError('Invalid refresh token');
    }

    // Replay detection: If token was already revoked, revoke all tokens for this user
    if (storedToken.revoked_at) {
      db.prepare(`
        UPDATE refresh_tokens SET revoked_at = datetime('now') WHERE user_id = ? AND revoked_at IS NULL
      `).run(storedToken.user_id);
      throw new UnauthorizedError('Refresh token has already been revoked');
    }

    // Check expiration
    if (new Date(storedToken.expires_at) <= new Date()) {
      throw new UnauthorizedError('Refresh token has expired');
    }

    // Check user state
    const user = db.prepare(`SELECT id, is_active FROM users WHERE id = ?`).get(storedToken.user_id);
    if (!user || user.is_active !== 1) {
      throw new UnauthorizedError('User account is inactive or not found');
    }

    // Rotate refresh token
    const newRawRefreshToken = generateRefreshToken();
    const newTokenHash = hashRefreshToken(newRawRefreshToken);
    const newTokenId = crypto.randomUUID();
    const now = new Date().toISOString();
    const refreshExpiresAt = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString();

    const rotateTx = db.transaction(() => {
      // Insert new refresh token first so replaced_by_token_id FK exists
      db.prepare(`
        INSERT INTO refresh_tokens (id, user_id, token_hash, expires_at, created_at)
        VALUES (?, ?, ?, ?, ?)
      `).run(newTokenId, storedToken.user_id, newTokenHash, refreshExpiresAt, now);

      // Revoke old token and link to replacement
      db.prepare(`
        UPDATE refresh_tokens
        SET revoked_at = ?, replaced_by_token_id = ?
        WHERE id = ?
      `).run(now, newTokenId, storedToken.id);
    });

    rotateTx();

    const accessToken = signAccessToken(storedToken.user_id);

    return {
      accessToken,
      refreshToken: newRawRefreshToken,
    };
  },

  /**
   * Revokes refresh tokens for logout.
   */
  async logout(userId, refreshToken = null) {
    const db = getDb();
    const now = new Date().toISOString();

    if (refreshToken && typeof refreshToken === 'string') {
      const tokenHash = hashRefreshToken(refreshToken);
      const tokenRow = db.prepare('SELECT user_id FROM refresh_tokens WHERE token_hash = ?').get(tokenHash);
      const effectiveUserId = userId || tokenRow?.user_id;

      if (effectiveUserId) {
        const logoutTx = db.transaction(() => {
          db.prepare(`
            UPDATE refresh_tokens
            SET revoked_at = ?
            WHERE token_hash = ? AND revoked_at IS NULL
          `).run(now, tokenHash);

          db.prepare(`
            UPDATE sessions
            SET revoked_at = ?
            WHERE refresh_token_id IN (
              SELECT id FROM refresh_tokens WHERE token_hash = ?
            )
          `).run(now, tokenHash);
        });
        logoutTx();
      }
    } else if (userId) {
      // Revoke all active tokens/sessions for user
      const logoutAllTx = db.transaction(() => {
        db.prepare(`
          UPDATE refresh_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL
        `).run(now, userId);

        db.prepare(`
          UPDATE sessions SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL
        `).run(now, userId);
      });
      logoutAllTx();
    }

    return true;
  },

  /**
   * Retrieves profile of current user.
   */
  async getMe(userId) {
    const db = getDb();
    const user = db.prepare(`
      SELECT id, name, email, phone, avatar_url as avatarUrl, created_at as createdAt, updated_at as updatedAt
      FROM users
      WHERE id = ? AND is_active = 1
    `).get(userId);

    if (!user) {
      throw new UnauthorizedError('User not found');
    }

    return {
      id: user.id,
      name: user.name,
      email: user.email,
      phone: user.phone,
      avatarUrl: user.avatarUrl,
    };
  },
};
