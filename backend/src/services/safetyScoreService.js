import crypto from 'crypto';
import { getDb } from '../config/database.js';
import { assertCircleMember, assertSharedActiveCircle } from '../middleware/circleAuthMiddleware.js';
import { NotFoundError, ValidationError } from '../utils/errors.js';

const DISCLAIMER = 'Loca heuristic safety score. Application analytics indicator only; not scientifically, medically, or legally validated.';

/**
 * Maps numeric score to standard Loca safety score tier.
 * 90–100: EXCELLENT
 * 75–89: GOOD
 * 60–74: FAIR
 * Below 60: NEEDS_ATTENTION
 */
export function getScoreTier(score) {
  if (score === null || score === undefined) return null;
  if (score >= 90) return 'EXCELLENT';
  if (score >= 75) return 'GOOD';
  if (score >= 60) return 'FAIR';
  return 'NEEDS_ATTENTION';
}

/**
 * Computes event penalties based on event type and severity.
 */
function calculateDeductions(events) {
  let harshBrakingPenalty = 0;
  let harshAccelerationPenalty = 0;
  let sharpTurnsPenalty = 0;
  let speedingPenalty = 0;

  let harshBrakingCount = 0;
  let harshAccelerationCount = 0;
  let sharpTurnsCount = 0;
  let speedingCount = 0;

  for (const ev of events) {
    const sev = (ev.severity || 'LOW').toUpperCase();
    switch (ev.event_type || ev.eventType) {
      case 'HARSH_BRAKING': {
        harshBrakingCount++;
        const p = sev === 'HIGH' ? 8 : sev === 'MEDIUM' ? 5 : 3;
        harshBrakingPenalty += p;
        break;
      }
      case 'HARSH_ACCELERATION': {
        harshAccelerationCount++;
        const p = sev === 'HIGH' ? 6 : sev === 'MEDIUM' ? 4 : 2;
        harshAccelerationPenalty += p;
        break;
      }
      case 'SHARP_TURN': {
        sharpTurnsCount++;
        const p = sev === 'HIGH' ? 6 : sev === 'MEDIUM' ? 4 : 2;
        sharpTurnsPenalty += p;
        break;
      }
      case 'SPEEDING': {
        speedingCount++;
        const p = sev === 'HIGH' ? 10 : sev === 'MEDIUM' ? 6 : 3;
        speedingPenalty += p;
        break;
      }
      default:
        break;
    }
  }

  return {
    penalties: {
      harshBraking: harshBrakingPenalty,
      harshAcceleration: harshAccelerationPenalty,
      sharpTurns: sharpTurnsPenalty,
      speeding: speedingPenalty,
    },
    counts: {
      harshBraking: harshBrakingCount,
      harshAcceleration: harshAccelerationCount,
      sharpTurns: sharpTurnsCount,
      speeding: speedingCount,
    },
    totalPenalty: harshBrakingPenalty + harshAccelerationPenalty + sharpTurnsPenalty + speedingPenalty,
  };
}

export const safetyScoreService = {
  /**
   * Calculates heuristic safety score for an individual trip.
   */
  async getTripSafetyScore(requesterId, tripId) {
    const db = getDb();
    const trip = db.prepare(`
      SELECT id, user_id as userId, circle_id as circleId, started_at as startedAt, ended_at as endedAt,
             distance_meters as distanceMeters, duration_seconds as durationSeconds,
             status
      FROM trips
      WHERE id = ?
    `).get(tripId);

    if (!trip) {
      throw new NotFoundError('Trip not found');
    }

    assertCircleMember(trip.circleId, requesterId);

    // Minimum data requirement: at least 500 meters or 60 seconds of valid trip duration
    if ((trip.distanceMeters < 500 && trip.durationSeconds < 60) || trip.durationSeconds <= 0) {
      return {
        tripId,
        userId: trip.userId,
        circleId: trip.circleId,
        score: null,
        tier: null,
        status: 'INSUFFICIENT_DATA',
        dataQuality: 'INSUFFICIENT_DATA',
        message: 'Trip distance or duration is insufficient to calculate a reliable safety score',
        disclaimer: DISCLAIMER,
        breakdown: {
          harshBraking: 0,
          harshAcceleration: 0,
          sharpTurns: 0,
          speeding: 0,
        },
      };
    }

    const events = db.prepare(`
      SELECT event_type as eventType, severity
      FROM driving_events
      WHERE trip_id = ?
    `).all(tripId);

    const { penalties, counts, totalPenalty } = calculateDeductions(events);
    const score = Math.max(0, Math.min(100, 100 - totalPenalty));
    const tier = getScoreTier(score);
    const dataQuality = trip.distanceMeters >= 2000 ? 'GOOD' : 'LIMITED';

    return {
      tripId,
      userId: trip.userId,
      circleId: trip.circleId,
      score,
      tier,
      status: 'VALID',
      dataQuality,
      disclaimer: DISCLAIMER,
      metrics: {
        distanceMeters: Math.round(trip.distanceMeters),
        durationSeconds: trip.durationSeconds,
        eventsCount: events.length,
      },
      counts,
      breakdown: {
        harshBraking: penalties.harshBraking,
        harshAcceleration: penalties.harshAcceleration,
        sharpTurns: penalties.sharpTurns,
        speeding: penalties.speeding,
      },
    };
  },

  /**
   * Calculates overall safety score for a user across authorized circles.
   */
  async getUserSafetyScore(requesterId, targetUserId, options = {}) {
    const db = getDb();
    let circleIds = [];

    if (options.circleId) {
      assertCircleMember(options.circleId, requesterId);
      if (requesterId !== targetUserId) {
        assertCircleMember(options.circleId, targetUserId);
      }
      circleIds = [options.circleId];
    } else {
      if (requesterId === targetUserId) {
        const rows = db.prepare("SELECT circle_id as circleId FROM circle_members WHERE user_id = ? AND status = 'ACTIVE'").all(requesterId);
        circleIds = rows.map((r) => r.circleId);
      } else {
        circleIds = assertSharedActiveCircle(requesterId, targetUserId);
      }
    }

    if (circleIds.length === 0) {
      return {
        userId: targetUserId,
        score: null,
        tier: null,
        status: 'INSUFFICIENT_DATA',
        dataQuality: 'INSUFFICIENT_DATA',
        disclaimer: DISCLAIMER,
        message: 'No authorized circle data found for user',
      };
    }

    const placeholders = circleIds.map(() => '?').join(', ');
    const tripParams = [targetUserId, ...circleIds];
    let tripWhere = `user_id = ? AND circle_id IN (${placeholders})`;

    if (options.from) {
      tripWhere += ' AND started_at >= ?';
      tripParams.push(new Date(options.from).toISOString());
    }
    if (options.to) {
      tripWhere += ' AND started_at <= ?';
      tripParams.push(new Date(options.to).toISOString());
    }

    const trips = db.prepare(`
      SELECT id, distance_meters as distanceMeters, duration_seconds as durationSeconds
      FROM trips
      WHERE ${tripWhere}
    `).all(...tripParams);

    const totalDistance = trips.reduce((acc, t) => acc + (t.distanceMeters || 0), 0);
    const totalDuration = trips.reduce((acc, t) => acc + (t.durationSeconds || 0), 0);

    // If total distance < 500m or no trips, data is insufficient
    if (trips.length === 0 || (totalDistance < 500 && totalDuration < 60)) {
      return {
        userId: targetUserId,
        score: null,
        tier: null,
        status: 'INSUFFICIENT_DATA',
        dataQuality: 'INSUFFICIENT_DATA',
        disclaimer: DISCLAIMER,
        message: 'Insufficient driving distance or duration observed to compute safety score',
        metrics: {
          tripCount: trips.length,
          totalDistanceMeters: Math.round(totalDistance),
          totalDurationSeconds: totalDuration,
        },
        breakdown: {
          harshBraking: 0,
          harshAcceleration: 0,
          sharpTurns: 0,
          speeding: 0,
        },
      };
    }

    // Query all driving events for this user within the circle(s)
    const eventParams = [targetUserId, ...circleIds];
    let eventWhere = `user_id = ? AND circle_id IN (${placeholders})`;

    if (options.from) {
      eventWhere += ' AND timestamp >= ?';
      eventParams.push(new Date(options.from).toISOString());
    }
    if (options.to) {
      eventWhere += ' AND timestamp <= ?';
      eventParams.push(new Date(options.to).toISOString());
    }

    const events = db.prepare(`
      SELECT event_type as eventType, severity
      FROM driving_events
      WHERE ${eventWhere}
    `).all(...eventParams);

    const { penalties, counts, totalPenalty } = calculateDeductions(events);
    const score = Math.max(0, Math.min(100, 100 - totalPenalty));
    const tier = getScoreTier(score);
    const dataQuality = totalDistance >= 5000 ? 'GOOD' : 'LIMITED';

    return {
      userId: targetUserId,
      score,
      tier,
      status: 'VALID',
      dataQuality,
      disclaimer: DISCLAIMER,
      metrics: {
        tripCount: trips.length,
        totalDistanceMeters: Math.round(totalDistance),
        totalDistanceKm: Math.round((totalDistance / 1000) * 10) / 10,
        totalDurationSeconds: totalDuration,
        totalDurationMinutes: Math.round(totalDuration / 60),
        eventsCount: events.length,
      },
      counts,
      breakdown: {
        harshBraking: penalties.harshBraking,
        harshAcceleration: penalties.harshAcceleration,
        sharpTurns: penalties.sharpTurns,
        speeding: penalties.speeding,
      },
    };
  },

  /**
   * Calculates safety scores for all active members in a circle.
   */
  async getCircleSafetyScore(requesterId, circleId, options = {}) {
    assertCircleMember(circleId, requesterId);

    const db = getDb();
    const members = db.prepare(`
      SELECT u.id, u.name, u.avatar_url as avatarUrl, cm.role
      FROM circle_members cm
      JOIN users u ON cm.user_id = u.id
      WHERE cm.circle_id = ? AND cm.status = 'ACTIVE'
    `).all(circleId);

    const memberScores = [];
    let sumScore = 0;
    let scoredMemberCount = 0;

    for (const m of members) {
      const userScore = await this.getUserSafetyScore(requesterId, m.id, { ...options, circleId });
      memberScores.push({
        userId: m.id,
        name: m.name,
        role: m.role,
        score: userScore.score,
        tier: userScore.tier,
        status: userScore.status,
        dataQuality: userScore.dataQuality,
      });

      if (userScore.status === 'VALID' && userScore.score !== null) {
        sumScore += userScore.score;
        scoredMemberCount++;
      }
    }

    const circleAverage = scoredMemberCount > 0 ? Math.round(sumScore / scoredMemberCount) : null;

    return {
      circleId,
      averageScore: circleAverage,
      averageTier: getScoreTier(circleAverage),
      status: scoredMemberCount > 0 ? 'VALID' : 'INSUFFICIENT_DATA',
      disclaimer: DISCLAIMER,
      memberCount: members.length,
      scoredMembersCount: scoredMemberCount,
      members: memberScores,
    };
  },
};
