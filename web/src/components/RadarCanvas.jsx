import { useEffect, useRef } from 'react';

/**
 * Clean, product-grade live route & telemetry canvas:
 * subtle street grid, smooth moving GPS route, and geofence pulse.
 */
export default function RadarCanvas({ subtle = false }) {
  const canvasRef = useRef(null);

  useEffect(() => {
    const prefersReduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    const canvas = canvasRef.current;
    if (!canvas || prefersReduced) return;

    const ctx = canvas.getContext('2d');
    let w = 0;
    let h = 0;
    let t = 0;
    let rafId = 0;

    const resize = () => {
      w = canvas.width = canvas.offsetWidth * window.devicePixelRatio;
      h = canvas.height = canvas.offsetHeight * window.devicePixelRatio;
    };
    resize();
    window.addEventListener('resize', resize);

    const draw = () => {
      t += 0.006;
      ctx.clearRect(0, 0, w, h);

      const dpr = window.devicePixelRatio;
      const step = 64 * dpr;

      // Subtle architectural grid
      ctx.strokeStyle = 'rgba(255, 255, 255, 0.03)';
      ctx.lineWidth = 1 * dpr;
      for (let x = 0; x < w; x += step) {
        ctx.beginPath();
        ctx.moveTo(x, 0);
        ctx.lineTo(x, h);
        ctx.stroke();
      }
      for (let y = 0; y < h; y += step) {
        ctx.beginPath();
        ctx.moveTo(0, y);
        ctx.lineTo(w, y);
        ctx.stroke();
      }

      // Smooth curved GPS route path
      const startX = w * 0.48;
      const startY = h * 0.78;
      const cp1X = w * 0.58;
      const cp1Y = h * 0.42;
      const cp2X = w * 0.78;
      const cp2Y = h * 0.58;
      const endX = w * 0.9;
      const endY = h * 0.22;

      ctx.strokeStyle = 'rgba(16, 185, 129, 0.22)';
      ctx.lineWidth = 2 * dpr;
      ctx.beginPath();
      ctx.moveTo(startX, startY);
      ctx.bezierCurveTo(cp1X, cp1Y, cp2X, cp2Y, endX, endY);
      ctx.stroke();

      // Animated vehicle position along cubic bezier
      const u = (Math.sin(t) + 1) / 2;
      const inv = 1 - u;
      const px =
        inv * inv * inv * startX +
        3 * inv * inv * u * cp1X +
        3 * inv * u * u * cp2X +
        u * u * u * endX;
      const py =
        inv * inv * inv * startY +
        3 * inv * inv * u * cp1Y +
        3 * inv * u * u * cp2Y +
        u * u * u * endY;

      // Geofence ring at destination
      const pulseR = (18 + ((t * 28) % 26)) * dpr;
      const alpha = Math.max(0, 0.35 - ((t * 28) % 26) / 75);
      ctx.strokeStyle = `rgba(16, 185, 129, ${alpha})`;
      ctx.lineWidth = 1.5 * dpr;
      ctx.beginPath();
      ctx.arc(endX, endY, pulseR, 0, Math.PI * 2);
      ctx.stroke();

      // Live tracker dot
      ctx.fillStyle = '#10B981';
      ctx.beginPath();
      ctx.arc(px, py, 5 * dpr, 0, Math.PI * 2);
      ctx.fill();

      ctx.fillStyle = 'rgba(16, 185, 129, 0.22)';
      ctx.beginPath();
      ctx.arc(px, py, 14 * dpr, 0, Math.PI * 2);
      ctx.fill();

      rafId = requestAnimationFrame(draw);
    };

    rafId = requestAnimationFrame(draw);
    return () => {
      cancelAnimationFrame(rafId);
      window.removeEventListener('resize', resize);
    };
  }, []);

  return <canvas ref={canvasRef} className={`hero-canvas${subtle ? ' subtle' : ''}`} aria-hidden="true" />;
}
