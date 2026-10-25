/**
 * Auto Keep-Alive Service for Free-Tier Cloud Deployments (Render, Fly.io, Railway)
 *
 * Render puts free web services to sleep after 15 minutes of HTTP inactivity.
 * This worker periodically self-pings the public /health endpoint every 10 minutes
 * to register active HTTP traffic and prevent the instance from sleeping.
 *
 * Uses environment variables automatically:
 * - RENDER_EXTERNAL_URL (Injected automatically by Render on deployment)
 * - BACKEND_URL / APP_URL / KEEP_ALIVE_URL (Custom environment variable in .env)
 * - No hardcoded URLs.
 */

let keepAliveInterval = null;

export function startKeepAlive() {
  const targetUrl =
    process.env.RENDER_EXTERNAL_URL ||
    process.env.BACKEND_URL ||
    process.env.APP_URL ||
    process.env.KEEP_ALIVE_URL;

  // In production or when explicitly configured via environment variable
  const isProduction = process.env.NODE_ENV === 'production';
  const explicitlyEnabled = Boolean(
    process.env.RENDER_EXTERNAL_URL ||
    process.env.BACKEND_URL ||
    process.env.APP_URL ||
    process.env.KEEP_ALIVE_URL
  );

  if (!explicitlyEnabled && !isProduction) {
    console.log('[Keep-Alive] Auto-ping skipped in local development.');
    return;
  }

  if (!targetUrl) {
    console.log(
      '[Keep-Alive] No public URL detected. Set BACKEND_URL or RENDER_EXTERNAL_URL to enable self-ping.'
    );
    return;
  }

  const pingUrl = `${targetUrl.replace(/\/+$/, '')}/health`;
  const INTERVAL_MS = 10 * 60 * 1000; // 10 minutes (safely under Render's 15-minute idle threshold)

  console.log(`[Keep-Alive] Initializing auto-ping service targeting: ${pingUrl} (interval: 10m)`);

  const ping = async () => {
    try {
      const response = await fetch(pingUrl, {
        method: 'GET',
        headers: { 'User-Agent': 'Loca-KeepAlive-Worker/1.0' },
      });
      if (response.ok) {
        console.log(`[Keep-Alive] Self-ping successful (status ${response.status}) at ${new Date().toISOString()}`);
      } else {
        console.warn(`[Keep-Alive] Self-ping returned non-200 status: ${response.status}`);
      }
    } catch (error) {
      console.warn(`[Keep-Alive] Self-ping note: ${error.message}`);
    }
  };

  // Initial ping after 45 seconds to let server finish initial startup
  setTimeout(ping, 45 * 1000);

  // Recurring ping every 10 minutes
  keepAliveInterval = setInterval(ping, INTERVAL_MS);
}

export function stopKeepAlive() {
  if (keepAliveInterval) {
    clearInterval(keepAliveInterval);
    keepAliveInterval = null;
    console.log('[Keep-Alive] Auto-ping service stopped.');
  }
}
