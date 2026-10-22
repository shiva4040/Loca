import { AppError } from '../utils/errors.js';
import { config } from '../config/env.js';

export function notFoundHandler(req, res, next) {
  res.status(404).json({
    success: false,
    error: {
      code: 'NOT_FOUND',
      message: `Endpoint ${req.method} ${req.originalUrl} not found`,
    },
  });
}

export function errorMiddleware(err, req, res, next) {
  // Handle JSON parse errors from body parser
  if (err instanceof SyntaxError && err.status === 400 && 'body' in err) {
    return res.status(400).json({
      success: false,
      error: {
        code: 'VALIDATION_ERROR',
        message: 'Invalid JSON payload received',
      },
    });
  }

  // Handle known AppError instances
  if (err instanceof AppError) {
    return res.status(err.statusCode).json({
      success: false,
      error: {
        code: err.errorCode,
        message: err.message,
      },
    });
  }

  // Handle SQLite specific errors gracefully without leaking raw database info
  if (err.name === 'SqliteError') {
    if (err.message.includes('UNIQUE constraint failed: users.email')) {
      return res.status(409).json({
        success: false,
        error: {
          code: 'CONFLICT',
          message: 'An account with this email already exists',
        },
      });
    }

    if (err.message.includes('FOREIGN KEY constraint failed')) {
      return res.status(400).json({
        success: false,
        error: {
          code: 'INVALID_REFERENCE',
          message: 'Referenced entity does not exist',
        },
      });
    }

    if (config.nodeEnv !== 'test') {
      console.error('[Database Error]', err.message);
    }

    return res.status(500).json({
      success: false,
      error: {
        code: 'INTERNAL_SERVER_ERROR',
        message: 'A database error occurred',
      },
    });
  }

  // Unexpected / unhandled errors
  if (config.nodeEnv !== 'test') {
    console.error('[Server Error]', err);
  }

  return res.status(500).json({
    success: false,
    error: {
      code: 'INTERNAL_SERVER_ERROR',
      message: 'An internal server error occurred',
    },
  });
}
