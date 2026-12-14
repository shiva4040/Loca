import { useEffect, useRef } from 'react';

export default function RadarCanvas({ subtle = false }) {
  const canvasRef = useRef(null);

  useEffect(() => {
    const prefersReduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    const canvas = canvasRef.current;
    if (!canvas || prefersReduced) return;

    const ctx = canvas.getContext('2d');
    let w = 0;
    let h = 0;
    let sweep = 0;
    let rafId = 0;

    const nodes = Array.from({ length: 24 }, () => ({
      x: Math.random(),
      y: Math.random(),
      vx: (Math.random() - 0.5) * 0.00035,
      vy: (Math.random() - 0.5) * 0.00035,
      r: 1.5 + Math.random() * 2.2,
    }));

    const resize = () => {
      w = canvas.width = canvas.offsetWidth * window.devicePixelRatio;
      h = canvas.height = canvas.offsetHeight * window.devicePixelRatio;
    };
    resize();
    window.addEventListener('resize', resize);

    const draw = () => {
      ctx.clearRect(0, 0, w, h);
      const cx = w * 0.62;
      const cy = h * 0.48;
      const maxR = Math.min(w, h) * 0.44;

      ctx.strokeStyle = 'rgba(34, 211, 238, 0.08)';
      ctx.lineWidth = 1 * window.devicePixelRatio;
      for (let i = 1; i <= 4; i++) {
        ctx.beginPath();
        ctx.arc(cx, cy, (maxR / 4) * i, 0, Math.PI * 2);
        ctx.stroke();
      }

      sweep += 0.008;
      const grad = ctx.createRadialGradient(cx, cy, 0, cx, cy, maxR);
      grad.addColorStop(0, 'rgba(34, 211, 238, 0.14)');
      grad.addColorStop(1, 'rgba(34, 211, 238, 0)');
      ctx.fillStyle = grad;
      ctx.beginPath();
      ctx.moveTo(cx, cy);
      ctx.arc(cx, cy, maxR, sweep, sweep + 0.55);
      ctx.closePath();
      ctx.fill();

      nodes.forEach((n, idx) => {
        n.x = (n.x + n.vx + 1) % 1;
        n.y = (n.y + n.vy + 1) % 1;
        const px = n.x * w;
        const py = n.y * h;

        ctx.fillStyle = idx % 5 === 0 ? 'rgba(16, 185, 129, 0.65)' : 'rgba(34, 211, 238, 0.5)';
        ctx.beginPath();
        ctx.arc(px, py, n.r * window.devicePixelRatio, 0, Math.PI * 2);
        ctx.fill();

        for (let j = idx + 1; j < nodes.length; j++) {
          const o = nodes[j];
          const dx = px - o.x * w;
          const dy = py - o.y * h;
          const dist = Math.hypot(dx, dy);
          if (dist < 170 * window.devicePixelRatio) {
            ctx.strokeStyle = `rgba(34, 211, 238, ${(1 - dist / (170 * window.devicePixelRatio)) * 0.14})`;
            ctx.beginPath();
            ctx.moveTo(px, py);
            ctx.lineTo(o.x * w, o.y * h);
            ctx.stroke();
          }
        }
      });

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
