import { AppError } from './errors.js';

export const EmergencyStatus = Object.freeze({
  DETECTED: 'DETECTED',
  COUNTDOWN: 'COUNTDOWN',
  CANCELLED: 'CANCELLED',
  ACTIVE: 'ACTIVE',
  ACKNOWLEDGED: 'ACKNOWLEDGED',
  RESOLVED: 'RESOLVED',
  FAILED: 'FAILED',
});

const ACCIDENT_TRANSITIONS = new Map([
  [EmergencyStatus.DETECTED, new Set([EmergencyStatus.COUNTDOWN, EmergencyStatus.CANCELLED])],
  [EmergencyStatus.COUNTDOWN, new Set([EmergencyStatus.CANCELLED, EmergencyStatus.ACTIVE])],
  [EmergencyStatus.ACTIVE, new Set([EmergencyStatus.ACKNOWLEDGED, EmergencyStatus.RESOLVED, EmergencyStatus.FAILED])],
  [EmergencyStatus.ACKNOWLEDGED, new Set([EmergencyStatus.RESOLVED, EmergencyStatus.FAILED])],
]);

const MANUAL_SOS_TRANSITIONS = new Map([
  [EmergencyStatus.ACTIVE, new Set([EmergencyStatus.ACKNOWLEDGED, EmergencyStatus.RESOLVED, EmergencyStatus.FAILED])],
  [EmergencyStatus.ACKNOWLEDGED, new Set([EmergencyStatus.RESOLVED, EmergencyStatus.FAILED])],
]);

/**
 * Validates state transition according to emergency type.
 * Throws 409 STATE_CONFLICT on invalid transition.
 */
export function validateStateTransition(type, currentStatus, targetStatus) {
  if (currentStatus === targetStatus) {
    return true; // Idempotent same-state
  }

  const allowedMap = type === 'MANUAL_SOS' ? MANUAL_SOS_TRANSITIONS : ACCIDENT_TRANSITIONS;
  const allowedNext = allowedMap.get(currentStatus);

  if (!allowedNext || !allowedNext.has(targetStatus)) {
    throw new AppError(
      `Invalid state transition for ${type} from ${currentStatus} to ${targetStatus}`,
      409,
      'STATE_CONFLICT'
    );
  }

  return true;
}
