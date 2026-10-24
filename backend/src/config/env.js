import dotenv from 'dotenv';
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

// Load .env from backend root or current working directory
dotenv.config({ path: path.resolve(__dirname, '../../.env') });

const requiredVars = ['JWT_ACCESS_SECRET', 'JWT_REFRESH_SECRET'];

export function validateEnv() {
  const missing = [];
  for (const varName of requiredVars) {
    if (!process.env[varName] || process.env[varName].trim() === '') {
      missing.push(varName);
    }
  }

  if (missing.length > 0) {
    throw new Error(
      `[Config Error] Missing required environment variables: ${missing.join(', ')}. Please check your .env file.`
    );
  }
}

// Perform validation on import
validateEnv();

export const config = {
  port: parseInt(process.env.PORT, 10) || 4000,
  nodeEnv: process.env.NODE_ENV || 'development',
  databasePath: process.env.DATABASE_PATH
    ? path.resolve(__dirname, '../../', process.env.DATABASE_PATH)
    : (fs.existsSync(path.resolve(__dirname, '../../../database/loca.db'))
        ? path.resolve(__dirname, '../../../database/loca.db')
        : path.resolve(__dirname, '../../database/loca.db')),
  jwt: {
    accessSecret: process.env.JWT_ACCESS_SECRET,
    refreshSecret: process.env.JWT_REFRESH_SECRET,
    get accessExpiresIn() {
      return process.env.JWT_ACCESS_EXPIRES_IN || '15m';
    },
    get refreshExpiresIn() {
      return process.env.JWT_REFRESH_EXPIRES_IN || '30d';
    },
  },
  turso: {
    databaseUrl: process.env.TURSO_DATABASE_URL || '',
    authToken: process.env.TURSO_AUTH_TOKEN || '',
  },
  corsOrigin: process.env.CORS_ORIGIN || '*',
};
