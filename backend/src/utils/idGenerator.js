import crypto from 'crypto';

const SAFE_ALPHABET = '23456789ABCDEFGHJKLMNPQRSTUVWXYZ';

/**
 * Generates a unique, non-sequential public Member ID.
 * Example format: LOC-A7K9-M2PX
 */
export function generateMemberId() {
  let part1 = '';
  let part2 = '';
  for (let i = 0; i < 4; i++) {
    part1 += SAFE_ALPHABET[crypto.randomInt(0, SAFE_ALPHABET.length)];
    part2 += SAFE_ALPHABET[crypto.randomInt(0, SAFE_ALPHABET.length)];
  }
  return `LOC-${part1}-${part2}`;
}

/**
 * Generates a unique, high-entropy Circle Join Code.
 * Example format: FAM-8Q4X-7N2K
 */
export function generateCircleJoinCode(circleName = '') {
  let prefix = circleName
    .replace(/[^A-Za-z]/g, '')
    .substring(0, 3)
    .toUpperCase();

  if (prefix.length < 3) {
    prefix = (prefix + 'LOC').substring(0, 3);
  }

  let part1 = '';
  let part2 = '';
  for (let i = 0; i < 4; i++) {
    part1 += SAFE_ALPHABET[crypto.randomInt(0, SAFE_ALPHABET.length)];
    part2 += SAFE_ALPHABET[crypto.randomInt(0, SAFE_ALPHABET.length)];
  }

  return `${prefix}-${part1}-${part2}`;
}

/**
 * Generates SHA-256 hash for secure storage and constant-time lookup.
 */
export function hashJoinCode(code) {
  if (!code || typeof code !== 'string') return '';
  const normalized = code.trim().toUpperCase();
  return crypto.createHash('sha256').update(normalized).digest('hex');
}
