import { ValidationError } from './errors.js';

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_REGEX = /^\+?[0-9\s\-()]{7,25}$/;

export function normalizeEmail(email) {
  if (!email || typeof email !== 'string') {
    throw new ValidationError('Email is required');
  }
  const normalized = email.trim().toLowerCase();
  if (!EMAIL_REGEX.test(normalized) || normalized.length > 255) {
    throw new ValidationError('Invalid email format');
  }
  return normalized;
}

export function validateName(name) {
  if (!name || typeof name !== 'string') {
    throw new ValidationError('Name is required');
  }
  const trimmed = name.trim();
  if (trimmed.length < 2 || trimmed.length > 100) {
    throw new ValidationError('Name must be between 2 and 100 characters');
  }
  return trimmed;
}

export function validatePassword(password) {
  if (!password || typeof password !== 'string') {
    throw new ValidationError('Password is required');
  }
  if (password.length < 8) {
    throw new ValidationError('Password must be at least 8 characters long');
  }
  if (password.length > 128) {
    throw new ValidationError('Password must be at most 128 characters long');
  }
  return password;
}

export function validatePhone(phone) {
  if (phone === null || phone === undefined || phone === '') {
    return null;
  }
  if (typeof phone !== 'string') {
    throw new ValidationError('Phone must be a string');
  }
  const trimmed = phone.trim();
  if (!PHONE_REGEX.test(trimmed)) {
    throw new ValidationError('Invalid phone number format');
  }
  return trimmed;
}

export function validateAvatarUrl(url) {
  if (url === null || url === undefined || url === '') {
    return null;
  }
  if (typeof url !== 'string') {
    throw new ValidationError('Avatar URL must be a string');
  }
  const trimmed = url.trim();
  if (trimmed.length > 2048) {
    throw new ValidationError('Avatar URL is too long');
  }
  try {
    new URL(trimmed);
  } catch {
    throw new ValidationError('Invalid avatar URL format');
  }
  return trimmed;
}

export function validateCircleName(name) {
  if (!name || typeof name !== 'string') {
    throw new ValidationError('Circle name is required');
  }
  const trimmed = name.trim();
  if (trimmed.length < 2 || trimmed.length > 100) {
    throw new ValidationError('Circle name must be between 2 and 100 characters');
  }
  return trimmed;
}

export function validateCoordinates(latitude, longitude) {
  if (latitude === undefined || latitude === null || typeof latitude !== 'number' || isNaN(latitude)) {
    throw new ValidationError('Latitude must be a valid number');
  }
  if (longitude === undefined || longitude === null || typeof longitude !== 'number' || isNaN(longitude)) {
    throw new ValidationError('Longitude must be a valid number');
  }
  if (latitude < -90 || latitude > 90) {
    throw new ValidationError('Latitude must be between -90 and 90');
  }
  if (longitude < -180 || longitude > 180) {
    throw new ValidationError('Longitude must be between -180 and 180');
  }
  return { latitude, longitude };
}

export function validateAccuracy(accuracy) {
  if (accuracy === undefined || accuracy === null) return null;
  const num = Number(accuracy);
  if (isNaN(num) || num < 0) {
    throw new ValidationError('Accuracy must be greater than or equal to 0');
  }
  return num;
}

export function validateSpeed(speed) {
  if (speed === undefined || speed === null) return null;
  const num = Number(speed);
  if (isNaN(num) || num < 0) {
    throw new ValidationError('Speed must be greater than or equal to 0');
  }
  return num;
}

export function validateBearing(bearing) {
  if (bearing === undefined || bearing === null) return null;
  const num = Number(bearing);
  if (isNaN(num) || num < 0 || num > 360) {
    throw new ValidationError('Bearing must be between 0 and 360');
  }
  return num;
}

export function validateBattery(battery) {
  if (battery === undefined || battery === null) return null;
  const num = Number(battery);
  if (isNaN(num) || num < 0 || num > 100 || !Number.isInteger(num)) {
    throw new ValidationError('Battery must be an integer between 0 and 100');
  }
  return num;
}

export function validateTimestamp(timestamp) {
  if (timestamp === undefined || timestamp === null) {
    return new Date().toISOString();
  }
  let date;
  if (typeof timestamp === 'number') {
    date = new Date(timestamp);
  } else if (typeof timestamp === 'string') {
    date = new Date(timestamp);
  } else {
    throw new ValidationError('Timestamp must be a valid ISO string or epoch number');
  }

  if (isNaN(date.getTime())) {
    throw new ValidationError('Invalid timestamp');
  }

  const now = Date.now();
  // Prevent timestamps more than 24 hours in the future
  if (date.getTime() > now + 24 * 60 * 60 * 1000) {
    throw new ValidationError('Timestamp cannot be in the future');
  }
  // Prevent timestamps older than 365 days
  if (date.getTime() < now - 365 * 24 * 60 * 60 * 1000) {
    throw new ValidationError('Timestamp is too old');
  }

  return date.toISOString();
}

const ALLOWED_MOTION_STATES = ['STATIONARY', 'WALKING', 'RUNNING', 'CYCLING', 'DRIVING', 'UNKNOWN'];

export function validateMotionState(state) {
  if (!state || typeof state !== 'string') return 'STATIONARY';
  const upper = state.trim().toUpperCase();
  if (!ALLOWED_MOTION_STATES.includes(upper)) {
    return 'STATIONARY';
  }
  return upper;
}

const ALLOWED_ONLINE_STATES = ['LIVE', 'OFFLINE', 'BACKGROUND'];

export function validateOnlineState(state) {
  if (!state || typeof state !== 'string') return 'LIVE';
  const upper = state.trim().toUpperCase();
  if (!ALLOWED_ONLINE_STATES.includes(upper)) {
    return 'LIVE';
  }
  return upper;
}

export function validatePlaceName(name) {
  if (!name || typeof name !== 'string') {
    throw new ValidationError('Place name is required');
  }
  const trimmed = name.trim();
  if (trimmed.length < 1 || trimmed.length > 100) {
    throw new ValidationError('Place name must be between 1 and 100 characters');
  }
  return trimmed;
}

export function validateRadius(radius) {
  if (radius === undefined || radius === null) {
    throw new ValidationError('Radius is required');
  }
  const num = Number(radius);
  if (isNaN(num) || num <= 0 || num > 10000) {
    throw new ValidationError('Radius must be a positive number up to 10000 meters');
  }
  return num;
}

const ALLOWED_PLACE_TYPES = ['HOME', 'WORK', 'SCHOOL', 'HOSPITAL', 'GYM', 'BUBBLE', 'CUSTOM', 'OTHER'];

export function validatePlaceType(type) {
  if (type === undefined || type === null || type === '') return 'OTHER';
  if (typeof type !== 'string') {
    throw new ValidationError('Place type must be a string');
  }
  const upper = type.trim().toUpperCase();
  if (!ALLOWED_PLACE_TYPES.includes(upper)) {
    throw new ValidationError(`Invalid place type. Allowed types: ${ALLOWED_PLACE_TYPES.join(', ')}`);
  }
  return upper;
}

export function validateAddress(address) {
  if (address === null || address === undefined || address === '') return '';
  if (typeof address !== 'string') {
    throw new ValidationError('Address must be a string');
  }
  const trimmed = address.trim();
  if (trimmed.length > 500) {
    throw new ValidationError('Address must be at most 500 characters');
  }
  return trimmed;
}

