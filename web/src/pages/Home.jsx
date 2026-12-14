import { useState } from 'react';
import RadarCanvas from '../components/RadarCanvas.jsx';

const SIM_MODES = {
  map: {
    cls: '',
    status: 'LIVE SYNC',
    alert: false,
    title: 'Live Telemetry Active',
    desc: 'WebSocket stream connected · Adaptive Street View ready',
  },
  street: {
    cls: 'mode-street',
    status: 'STREET VIEW',
    alert: false,
    title: 'Adaptive Panorama Locked',
    desc: 'Targeting Shiva · Radius 25m · Heading 142°',
  },
  impact: {
    cls: 'mode-impact',
    status: 'HEURISTIC',
    alert: false,
    title: 'Impact Classifier: Phone Drop',
    desc: '2.8G spike filtered · No false SOS triggered',
  },
  sos: {
    cls: 'mode-sos',
    status: 'SOS ACTIVE',
    alert: true,
    title: 'Emergency Broadcast (10s)',
    desc: 'Tap "I\'M SAFE" to cancel · Notifying Alpha Family',
  },
};

export default function Home({ navigate }) {
  const [simMode, setSimMode] = useState('map');
  const [guideTab, setGuideTab] = useState('android');
  const [tilt, setTilt] = useState('perspective(900px) rotateY(0deg) rotateX(0deg)');

  const activeSim = SIM_MODES[simMode];

  const handleTilt = (e) => {
    const r = e.currentTarget.getBoundingClientRect();
    const x = (e.clientX - r.left) / r.width - 0.5;
    const y = (e.clientY - r.top) / r.height - 0.5;
    setTilt(`perspective(900px) rotateY(${x * 10}deg) rotateX(${-y * 10}deg)`);
  };

  return (
    <>
      <section className="hero">
        <RadarCanvas />
        <div className="hero-vignette" aria-hidden="true" />

        <div className="container hero-grid">
          <div className="hero-copy reveal visible">
            <div className="pill-badge">
              <span className="dot-live" />
              <span>REAL-TIME SAFETY &amp; TELEMETRY PLATFORM</span>
            </div>

            <h1 className="hero-title">
              Stay connected.<br />
              <span className="gradient-text">Know when it matters.</span>
            </h1>

            <p className="hero-subtitle">
              A React, Python/Node.js, SQL, and Native Kotlin safety ecosystem combining full-screen live GPS circles,
              interactive Google Street View, G-force impact heuristics, and instant SOS response.
            </p>

            <div className="hero-actions">
              <a
                href="/downloads"
                className="btn btn-primary"
                onClick={(e) => {
                  e.preventDefault();
                  navigate('/downloads');
                }}
              >
                <span>Download v2.4.0 APK</span>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2">
                  <path d="M5 12h14" />
                  <path d="m12 5 7 7-7 7" />
                </svg>
              </a>
              <a href="#guide" className="btn btn-ghost">
                <span>Read Setup Guide</span>
              </a>
            </div>

            <div className="hero-metrics">
              <div className="metric">
                <span className="metric-val">11</span>
                <span className="metric-label">Core Modules</span>
              </div>
              <div className="metric-sep" />
              <div className="metric">
                <span className="metric-val">17</span>
                <span className="metric-label">SQL Migrations</span>
              </div>
              <div className="metric-sep" />
              <div className="metric">
                <span className="metric-val">&lt;50ms</span>
                <span className="metric-label">WS Broadcast</span>
              </div>
            </div>
          </div>

          <div className="hero-device reveal visible">
            <div
              className="device-frame"
              style={{ transform: tilt }}
              onPointerMove={handleTilt}
              onPointerLeave={() => setTilt('perspective(900px) rotateY(0deg) rotateX(0deg)')}
            >
              <div className="device-notch" />
              <div className="device-screen">
                <div className="sim-header">
                  <span className="sim-circle">● Alpha Family</span>
                  <span className={`sim-status${activeSim.alert ? ' alert' : ''}`}>{activeSim.status}</span>
                </div>

                <div className={`sim-stage ${activeSim.cls}`}>
                  <div className="sim-grid-bg" />
                  <div className="sim-node node-a">
                    <span className="node-ring" />
                    <span className="node-avatar">S</span>
                    <span className="node-tag">Shiva · 42 km/h</span>
                  </div>
                  <div className="sim-node node-b">
                    <span className="node-ring" />
                    <span className="node-avatar">A</span>
                    <span className="node-tag">Safe Home · 94%</span>
                  </div>
                  <div className="sim-overlay-card">
                    <div className="sim-card-title">{activeSim.title}</div>
                    <div className="sim-card-desc">{activeSim.desc}</div>
                  </div>
                </div>

                <div className="sim-controls">
                  {Object.entries({ map: 'Live Map', street: 'Street View', impact: 'Impact', sos: 'SOS' }).map(
                    ([key, label]) => (
                      <button
                        key={key}
                        type="button"
                        className={`sim-btn${simMode === key ? ' active' : ''}${key === 'sos' ? ' danger' : ''}`}
                        onClick={() => setSimMode(key)}
                      >
                        {label}
                      </button>
                    )
                  )}
                </div>
              </div>
            </div>
          </div>
        </div>

        <a href="#features" className="scroll-cue" aria-label="Scroll to features">
          <span className="scroll-line" />
        </a>
      </section>

      <section className="section" id="features">
        <div className="container">
          <div className="section-head reveal visible">
            <span className="eyebrow">01 / CAPABILITIES</span>
            <h2>Engineered for real-world safety.</h2>
            <p>Every subsystem is built natively for low latency, offline resilience, and zero-noise alerts.</p>
          </div>

          <div className="bento-grid">
            <article className="bento-card span-2 reveal visible">
              <div className="card-icon cyan">◎</div>
              <h3>Full-Screen Map &amp; Adaptive Street View</h3>
              <p>
                Persistent Google Maps foundation with custom member avatars, live speed &amp; battery telemetry, and
                interactive Street View with adaptive radius targeting.
              </p>
              <div className="card-meta">Kotlin · Jetpack Compose · Maps SDK 19.0</div>
            </article>

            <article className="bento-card reveal visible">
              <div className="card-icon rose">⚡</div>
              <h3>Impact &amp; Crash Heuristics</h3>
              <p>
                Accelerometer G-force &amp; delta-V classifier separates harmless phone drops from real vehicle
                collisions before triggering alerts.
              </p>
              <div className="card-meta">Phase 14 Taxonomy · Zero False SOS</div>
            </article>

            <article className="bento-card reveal visible">
              <div className="card-icon emerald">◈</div>
              <h3>Circles &amp; Member IDs</h3>
              <p>
                Unique <code>LOC-XXXX-XXXX</code> identities, high-entropy join codes, owner approval queues, and
                strict cross-circle privacy isolation.
              </p>
              <div className="card-meta">RBAC · Owner / Admin / Member</div>
            </article>

            <article className="bento-card reveal visible">
              <div className="card-icon amber">◉</div>
              <h3>Places &amp; Geofencing</h3>
              <p>
                Custom safe-zone radii with automatic arrival &amp; departure broadcasts, place visit history, and silent
                background monitoring.
              </p>
              <div className="card-meta">Real-time PLACE_UPDATED</div>
            </article>

            <article className="bento-card span-2 reveal visible">
              <div className="card-icon violet">⌘</div>
              <h3>Emergency SOS &amp; Tracking Sessions</h3>
              <p>
                Instant SOS countdown with <em>&quot;I&apos;M SAFE&quot;</em> cancellation, siren &amp; haptic alerts,
                plus PAUSE/RESUME/STOP session duration tracking and offline sync queue.
              </p>
              <div className="card-meta">WebSocket + Offline SQLite Queue</div>
            </article>
          </div>
        </div>
      </section>

      <section className="section section-alt" id="architecture">
        <div className="container">
          <div className="section-head reveal visible">
            <span className="eyebrow">02 / POLYGLOT 3-TIER ARCHITECTURE</span>
            <h2>Right tool for every layer.</h2>
            <p>
              React powers the Vercel web portal, Kotlin powers the native Android client, Python FastAPI (or Node.js)
              drives the real-time backend, and SQL anchors persistent storage.
            </p>
          </div>

          <div className="arch-pipeline reveal visible">
            <div className="arch-node">
              <span className="arch-badge">TIER 01 · CLIENTS</span>
              <h3>Kotlin Android + React Web</h3>
              <ul>
                <li>Native Kotlin &amp; Jetpack Compose</li>
                <li>React 19 + Vite Web Portal</li>
                <li>Coroutines &amp; StateFlow</li>
                <li>OfflineQueueDbHelper</li>
              </ul>
            </div>

            <div className="arch-connector" aria-hidden="true">
              <span className="packet p1" />
              <span className="packet p2" />
              <span className="conn-label">REST + WS</span>
            </div>

            <div className="arch-node active">
              <span className="arch-badge">TIER 02 · BACKEND</span>
              <h3>Python FastAPI + WebSockets</h3>
              <ul>
                <li>FastAPI REST (<code>/api/v1</code>) + Node Parity</li>
                <li>Async WebSocket Broadcaster</li>
                <li>JWT + scrypt Auth Security</li>
                <li>Impact Heuristic Engine</li>
              </ul>
            </div>

            <div className="arch-connector" aria-hidden="true">
              <span className="packet p1" />
              <span className="packet p2" />
              <span className="conn-label">SQL WAL</span>
            </div>

            <div className="arch-node">
              <span className="arch-badge">TIER 03 · DATABASE</span>
              <h3>SQLite / PostgreSQL (SQL)</h3>
              <ul>
                <li>17 Versioned SQL Migrations</li>
                <li>Foreign Keys + WAL Mode</li>
                <li>Idempotent Event Logs</li>
                <li>Circle-Isolated Queries</li>
              </ul>
            </div>
          </div>
        </div>
      </section>

      <section className="section" id="guide">
        <div className="container">
          <div className="section-head reveal visible">
            <span className="eyebrow">03 / COMPLETE GUIDE</span>
            <h2>From zero to live circle in minutes.</h2>
            <p>Interactive setup guide for users, Android builders, Python backend operators, and Vercel.</p>
          </div>

          <div className="guide-shell reveal visible">
            <div className="guide-tabs" role="tablist">
              {[
                ['android', '01. Kotlin Android'],
                ['circles', '02. Circles & Safety'],
                ['python', '03. Python Backend'],
                ['vercel', '04. React & Vercel'],
              ].map(([id, label]) => (
                <button
                  key={id}
                  type="button"
                  className={`guide-tab${guideTab === id ? ' active' : ''}`}
                  onClick={() => setGuideTab(id)}
                >
                  {label}
                </button>
              ))}
            </div>

            <div className="guide-panels">
              {guideTab === 'android' && (
                <div className="guide-panel active">
                  <h3>Installing &amp; Running the Kotlin Android App</h3>
                  <ol className="guide-steps">
                    <li>
                      <strong>Install APK:</strong> Download the latest <code>v2.4.0</code> APK from the{' '}
                      <a
                        href="/downloads"
                        onClick={(e) => {
                          e.preventDefault();
                          navigate('/downloads');
                        }}
                      >
                        Downloads page
                      </a>{' '}
                      (requires Android 8.0 / API 26+).
                    </li>
                    <li>
                      <strong>Grant Permissions:</strong> Allow Precise Location (<em>Allow all the time</em>), Physical
                      Activity, and Notifications.
                    </li>
                    <li>
                      <strong>Build from Source:</strong> Open <code>android-app/</code> in Android Studio, set{' '}
                      <code>GOOGLE_MAPS_API_KEY</code> in <code>local.properties</code>, sync Gradle, and run.
                    </li>
                  </ol>
                </div>
              )}

              {guideTab === 'circles' && (
                <div className="guide-panel active">
                  <h3>Creating Circles, Join Codes &amp; Emergency SOS</h3>
                  <ol className="guide-steps">
                    <li>
                      <strong>Member ID:</strong> Every account receives a tamper-proof <code>LOC-XXXX-XXXX</code> ID
                      upon registration.
                    </li>
                    <li>
                      <strong>Invite Safely:</strong> Circle owners generate a high-entropy join code. Incoming requests
                      stay <code>PENDING</code> until explicitly approved.
                    </li>
                    <li>
                      <strong>Impact &amp; SOS:</strong> If a collision is detected, a countdown opens with audio/haptic
                      alerts. Tap <strong>&quot;I&apos;M SAFE&quot;</strong> to cancel, or broadcast SOS to your circle.
                    </li>
                  </ol>
                </div>
              )}

              {guideTab === 'python' && (
                <div className="guide-panel active">
                  <h3>Running the Python FastAPI + SQL Backend</h3>
                  <pre className="code-block">
                    <code>{`cd backend-python
pip install -r requirements.txt
python test_server.py        # Runs SQL migration + API + WebSocket tests
uvicorn main:app --host 0.0.0.0 --port 4000`}</code>
                  </pre>
                  <p className="guide-note">
                    Health check: <code>GET /api/health</code> · WebSocket: <code>ws://&lt;host&gt;:4000/ws</code> ·
                    SQLite DB: <code>database/loca.db</code>
                  </p>
                </div>
              )}

              {guideTab === 'vercel' && (
                <div className="guide-panel active">
                  <h3>Deploying the React Portal on Vercel</h3>
                  <ol className="guide-steps">
                    <li>
                      <strong>Root Config:</strong> Root <code>vercel.json</code> builds <code>web/</code> with Vite and
                      serves <code>web/dist</code> with SPA routing for <code>/downloads</code>.
                    </li>
                    <li>
                      <strong>Backend Hosting Note:</strong> Deploy <code>backend-python/</code> (or{' '}
                      <code>backend/</code>) on a persistent host (Railway, Render, Fly.io, or VPS) for WebSockets and
                      SQLite WAL, then set its host in <code>NetworkConfig.kt</code>.
                    </li>
                  </ol>
                </div>
              )}
            </div>
          </div>
        </div>
      </section>

      <section className="section section-alt" id="credits">
        <div className="container">
          <div className="credits-card reveal visible">
            <div className="credits-left">
              <span className="eyebrow">04 / CREDITS &amp; AUTHORSHIP</span>
              <h2>
                Crafted by <span className="gradient-text">Shiva</span>
              </h2>
              <p className="credits-bio">
                Designed, architected, and engineered end-to-end — combining a React web portal, Python FastAPI &amp;
                Node.js real-time backends, SQL relational schemas, and a native Kotlin Android app.
              </p>
              <div className="credits-meta">
                <span className="chip">GitHub: @shiva4040</span>
                <span className="chip">shiva19503@gmail.com</span>
                <span className="chip">Release v2.4.0</span>
              </div>
            </div>

            <div className="credits-right">
              <div className="credit-row">
                <span>Architecture &amp; Android</span>
                <strong>Shiva (Kotlin · Compose)</strong>
              </div>
              <div className="credit-row">
                <span>Web Portal</span>
                <strong>React 19 · Vite · Vercel</strong>
              </div>
              <div className="credit-row">
                <span>Backend &amp; Heuristics</span>
                <strong>Python FastAPI · WebSockets</strong>
              </div>
              <div className="credit-row">
                <span>Database &amp; Migrations</span>
                <strong>SQLite WAL · 17 SQL Files</strong>
              </div>
            </div>
          </div>
        </div>
      </section>
    </>
  );
}
