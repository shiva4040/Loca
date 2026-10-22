import jwt from 'jsonwebtoken';
import crypto from 'crypto';
import { config } from '../config/env.js';
import { UnauthorizedError } from './errors.js';

/**
 * Signs a short-lived JWT access token.
 * Payload contains only necessary claims: sub (userId) and type ('access').
 * @param {string} userId
 * @returns {string} Signed JWT
 */
export function signAccessToken(userId) {
  return jwt.sign(
    {
      sub: userId,
      type: 'access',
    },
    config.jwt.accessSecret,
    {
      expiresIn: config.jwt.accessExpiresIn,
    }
  );
}

/**
 * Verifies a JWT access token.
 * @param {string} token
 * @returns {object} Decoded payload
 */
export function verifyAccessToken(token) {
  try {
    const payload = jwt.verify(token, config.jwt.accessSecret);
    if (payload.type !== 'access') {
      throw new UnauthorizedError('Invalid token type');
    }
    return payload;
  } catch (err) {
    if (err.name === 'TokenExpiredError') {
      throw new UnauthorizedError('Access token has expired');
    }
    throw new UnauthorizedError('Invalid access token');
  }
}

/**
 * Generates a cryptographically random refresh token.
 * @returns {string} Raw refresh token string
 */
export function generateRefreshToken() {
  return crypto.randomBytes(40).toString('hex');
}

/**
 * Computes SHA-256 hash of a refresh token for secure database storage.
 * @param {string} token
 * @returns {string} Hex hash
 */
export function hashRefreshToken(token) {
  return crypto.createHash('sha256').update(token).digest('hex');
}
