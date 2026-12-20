import { useState } from 'react';
import RadarCanvas from '../components/RadarCanvas.jsx';

const SIM_MODES = {
  map: {
    cls: '',
    status: 'LIVE SYNC',
    alert: false,
    title: 'Live Telemetry Active',
    desc: 'WebSocket stream connected · Street View ready',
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
    setTilt(`perspective(900px) rotateY(${x * 8}deg) rotateX(${-y * 8}deg)`);
  };

  return (
    <>
      <section className="hero">
        <RadarCanvas />
        <div className="hero-vignette" aria-hidden="true" />

        <div className="container hero-grid">
          <div className="hero-copy">
            <div className="pill-badge">
              <span className="dot-live" />
              <span>LOCA v2.6.0 · MULTI-PLATFORM SAFETY</span>
            </div>

            <h1 className="hero-title">
              Stay connected.<br />
              <span className="accent-text">Know when it matters.</span>
            </h1>

            <p className="hero-subtitle">
              Built with Native Kotlin for Android, React for the web, Python FastAPI for real-time WebSockets, and SQL
              for reliable telemetry and emergency response.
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
                <span>Download v2.6.0 (All Platforms)</span>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2">
                  <path d="M5 12h14" />
                  <path d="m12 5 7 7-7 7" />
                </svg>
              </a>
              <a href="#guide" className="btn btn-ghost">
                <span>Setup Guide</span>
              </a>
            </div>

            <div className="hero-metrics">
              <div className="metric">
                <span className="metric-val">11</span>
                <span className="metric-label">Android Modules</span>
              </div>
              <div className="metric-sep" />
              <div className="metric">
                <span className="metric-val">17</span>
                <span className="metric-label">SQL Migrations</span>
              </div>
              <div className="metric-sep" />
              <div className="metric">
                <span className="metric-val">&lt;50ms</span>
                <span className="metric-label">Live Sync</span>
              </div>
            </div>
          </div>

          <div className="hero-device">
            <div
              className="device-frame"
              style={{ transform: tilt }}
              onPointerMove={handleTilt}
              onPointerLeave={() => setTilt('perspective(900px) rotateY(0deg) rotateX(0deg)')}
            >
              <div className="device-notch" />
              <div className="device-screen">
                <div className="sim-header">
                  <span className="sim-circle">Alpha Family</span>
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
      </section>

      <section className="section" id="features">
        <div className="container">
          <div className="section-head">
            <span className="eyebrow">Capabilities</span>
            <h2>Built for everyday family safety.</h2>
            <p>Low-latency location sharing, crash detection, and private circle controls without noise.</p>
          </div>

          <div className="bento-grid">
            <article className="bento-card span-2">
              <div className="card-icon">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M21 10c0 7-9 13-9 13s-9-6-9-13a9 9 0 0 1 18 0z" />
                  <circle cx="12" cy="10" r="3" />
                </svg>
              </div>
              <h3>Full-Screen Map &amp; Adaptive Street View</h3>
              <p>
                Persistent Google Maps view with live member avatars, speed &amp; battery status, and interactive Street
                View with adaptive radius lookup.
              </p>
              <div className="card-meta">Kotlin · Jetpack Compose · Maps SDK</div>
            </article>

            <article className="bento-card">
              <div className="card-icon">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <polyline points="22 12 18 12 15 21 9 3 6 12 2 12" />
                </svg>
              </div>
              <h3>Impact &amp; Crash Detection</h3>
              <p>
                G-force and delta-V classification separates harmless phone drops from vehicle collisions before raising
                an emergency countdown.
              </p>
              <div className="card-meta">Phase 14 Taxonomy · Zero False SOS</div>
            </article>

            <article className="bento-card">
              <div className="card-icon">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2" />
                  <circle cx="9" cy="7" r="4" />
                  <path d="M23 21v-2a4 4 0 0 0-3-3.87" />
                  <path d="M16 3.13a4 4 0 0 1 0 7.75" />
                </svg>
              </div>
              <h3>Circles &amp; Member IDs</h3>
              <p>
                Unique <code>LOC-XXXX-XXXX</code> identities, secure join codes, owner approval queues, and strict
                cross-circle isolation.
              </p>
              <div className="card-meta">Owner / Admin / Member Roles</div>
            </article>

            <article className="bento-card">
              <div className="card-icon">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <circle cx="12" cy="12" r="10" />
                  <circle cx="12" cy="12" r="4" />
                </svg>
              </div>
              <h3>Places &amp; Geofencing</h3>
              <p>
                Custom safe-zone radii with automatic arrival and departure alerts, place visit logs, and background
                monitoring.
              </p>
              <div className="card-meta">Real-time PLACE_UPDATED</div>
            </article>

            <article className="bento-card span-2">
              <div className="card-icon">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z" />
                  <line x1="12" y1="9" x2="12" y2="13" />
                  <line x1="12" y1="17" x2="12.01" y2="17" />
                </svg>
              </div>
              <h3>Emergency SOS &amp; Tracking Sessions</h3>
              <p>
                Instant SOS countdown with <em>&quot;I&apos;M SAFE&quot;</em> cancellation, siren &amp; vibration alerts,
                PAUSE/RESUME/STOP session duration tracking, and an offline SQLite sync queue.
              </p>
              <div className="card-meta">WebSocket + Offline Sync Queue</div>
            </article>
          </div>
        </div>
      </section>

      <section className="section section-alt" id="architecture">
        <div className="container">
          <div className="section-head">
            <span className="eyebrow">Architecture</span>
            <h2>Right technology for every layer.</h2>
            <p>
              Native Kotlin runs on Android, React runs the web portal, Python FastAPI powers the real-time server, and
              SQL anchors persistent storage.
            </p>
          </div>

          <div className="arch-pipeline">
            <div className="arch-node">
              <span className="arch-badge">CLIENT</span>
              <h3>Kotlin Android + React Web</h3>
              <ul>
                <li>100% Native Kotlin (Android)</li>
                <li>React 19 + Vite (Vercel Web)</li>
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
              <span className="arch-badge">BACKEND</span>
              <h3>Python FastAPI + WebSockets</h3>
              <ul>
                <li>FastAPI REST (<code>/api/v1</code>)</li>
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
              <span className="arch-badge">DATABASE</span>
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
          <div className="section-head">
            <span className="eyebrow">Setup Guide</span>
            <h2>Get started in minutes.</h2>
            <p>Step-by-step instructions for Android, Circles &amp; SOS, Python Backend, and Vercel.</p>
          </div>

          <div className="guide-shell">
            <div className="guide-tabs" role="tablist">
              {[
                ['android', '1. Kotlin Android'],
                ['circles', '2. Circles & Safety'],
                ['python', '3. Python Backend'],
                ['vercel', '4. Vercel Deploy'],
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
                <div className="guide-panel">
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
                      (Android 8.0 / API 26+).
                    </li>
                    <li>
                      <strong>Grant Permissions:</strong> Allow Precise Location (<em>Allow all the time</em>), Physical
                      Activity, and Notifications.
                    </li>
                    <li>
                      <strong>Build from Source:</strong> Open <code>android-app/</code> in Android Studio, add{' '}
                      <code>GOOGLE_MAPS_API_KEY</code> in <code>local.properties</code>, sync Gradle, and run.
                    </li>
                  </ol>
                </div>
              )}

              {guideTab === 'circles' && (
                <div className="guide-panel">
                  <h3>Circles, Join Codes &amp; Emergency SOS</h3>
                  <ol className="guide-steps">
                    <li>
                      <strong>Member ID:</strong> Every account gets a unique <code>LOC-XXXX-XXXX</code> ID on signup.
                    </li>
                    <li>
                      <strong>Invite Safely:</strong> Circle owners generate a join code; requests stay{' '}
                      <code>PENDING</code> until approved.
                    </li>
                    <li>
                      <strong>Impact &amp; SOS:</strong> On a high-confidence collision, a countdown opens with audio
                      and vibration. Tap <strong>&quot;I&apos;M SAFE&quot;</strong> to cancel, or notify your circle.
                    </li>
                  </ol>
                </div>
              )}

              {guideTab === 'python' && (
                <div className="guide-panel">
                  <h3>Running the Python FastAPI + SQL Backend</h3>
                  <pre className="code-block">
                    <code>{`cd backend-python
pip install -r requirements.txt
python -m pytest -q test_server.py
uvicorn main:app --host 0.0.0.0 --port 4000`}</code>
                  </pre>
                  <p className="guide-note">
                    Health: <code>GET /api/health</code> · WebSocket: <code>ws://&lt;host&gt;:4000/ws</code> · SQLite
                    DB: <code>database/loca.db</code>
                  </p>
                </div>
              )}

              {guideTab === 'vercel' && (
                <div className="guide-panel">
                  <h3>Deploying on Vercel &amp; Render</h3>
                  <ol className="guide-steps">
                    <li>
                      <strong>Vercel (React Web):</strong> Keep Root Directory as <code>./</code> (Repo Root) —{' '}
                      <code>vercel.json</code> automatically builds <code>web/</code> into <code>web/dist</code>.
                    </li>
                    <li>
                      <strong>Render (Python Backend):</strong> Set Root Directory to <code>backend-python</code>, Build
                      Command to <code>pip install -r requirements.txt</code>, and Start Command to{' '}
                      <code>uvicorn main:app --host 0.0.0.0 --port $PORT</code>.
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
          <div className="credits-card">
            <div className="credits-left">
              <span className="eyebrow">Credits</span>
              <h2>
                Built by <span className="accent-text">Shiva</span>
              </h2>
              <p className="credits-bio">
                Designed and engineered end-to-end — Native Kotlin Android client, React web portal, Python FastAPI
                real-time backend, and SQLite relational database.
              </p>
              <div className="credits-meta">
                <span className="chip">GitHub: @shiva4040</span>
                <span className="chip">shiva19503@gmail.com</span>
                <span className="chip">v2.4.0</span>
              </div>
            </div>

            <div className="credits-right">
              <div className="credit-row">
                <span>Android Client</span>
                <strong>Shiva (Native Kotlin)</strong>
              </div>
              <div className="credit-row">
                <span>Web Portal</span>
                <strong>React 19 · Vite · Vercel</strong>
              </div>
              <div className="credit-row">
                <span>Backend Server</span>
                <strong>Python FastAPI · WebSockets</strong>
              </div>
              <div className="credit-row">
                <span>Database</span>
                <strong>SQLite WAL · 17 SQL Files</strong>
              </div>
            </div>
          </div>
        </div>
      </section>
    </>
  );
}
