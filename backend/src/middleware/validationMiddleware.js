import { ValidationError } from '../utils/errors.js';

/**
 * Creates a middleware that runs a validation function on req.body.
 * @param {Function} validatorFn - Function receiving req.body and throwing ValidationError if invalid
 */
export function validateBody(validatorFn) {
  return (req, res, next) => {
    try {
      if (!req.body || typeof req.body !== 'object') {
        throw new ValidationError('Request body must be a JSON object');
      }
      req.body = validatorFn(req.body);
      next();
    } catch (err) {
      next(err);
    }
  };
}

/**
 * Middleware ensuring request body is not empty.
 */
export function requireBody(req, res, next) {
  if (!req.body || Object.keys(req.body).length === 0) {
    return next(new ValidationError('Request body cannot be empty'));
  }
  next();
}
