import { useState } from 'react';
import RadarCanvas from '../components/RadarCanvas.jsx';

const VERSIONS = [
  {
    version: 'v2.5.6',
    tag: 'LATEST',
    tagClass: 'latest',
    commit: 'release',
    title: 'Multi-Platform Release (Android · Windows · Linux · iOS · Web)',
    tags: ['latest', 'safety', 'maps'],
    featured: true,
    downloadUrl: 'https://github.com/shiva4040/Loca/releases/latest/download/loca.apk',
    summary:
      'Unified v2.5.6 release with separate installers for Android (loca.apk), Windows (Loca-Windows.exe), Linux (Loca-Linux), iOS SwiftUI (Loca-iOS-SwiftUI.zip), and Web (Loca-Web-Portal.zip).',
    changelog: [
      'Clean light-mode Safety UI + real Free/Silver/Gold Membership tiers',
      'Silent background monitoring with no persistent notification drawer banner',
      'Separate Windows (.exe), Linux binary, iOS SwiftUI, Web bundle, and Android APK builds',
    ],
    meta: ['Android · Windows · Linux · iOS · Web', 'Files: loca.apk, Loca-Windows.exe, Loca-Linux'],
  },
  {
    version: 'v2.4.9',
    tag: 'STABLE',
    tagClass: 'stable',
    commit: 'release',
    title: 'Clean Modern Buttons & Full UI Polish (loca.apk)',
    tags: ['safety', 'maps'],
    featured: false,
    downloadUrl: 'https://github.com/shiva4040/Loca/releases/download/v2.4.9/loca.apk',
    summary:
      'Removes all legacy white gloss strips from SOS, Login, Pill, and Icon buttons for a crisp, modern Material 3 look.',
    changelog: [
      'Removed specular gloss strips from NeuButton, NeuIconButton, NeuPill, and SOS Orb',
      'Clean solid-tone elevated buttons and crisp hairline borders across all screens',
    ],
    meta: ['Target SDK: 34 · Min SDK: 26', 'File: loca.apk'],
  },
  {
    version: 'v2.4.6',
    tag: 'STABLE',
    tagClass: 'stable',
    commit: 'release',
    title: 'Full A-to-Z Modern UI Redesign & loca.apk',
    tags: ['safety', 'maps'],
    featured: false,
    downloadUrl: 'https://github.com/shiva4040/Loca/releases/download/v2.4.6/loca.apk',
    summary:
      'Complete modern visual polish across every Android screen, card, floating control, and button with crisp borders and high contrast.',
    changelog: [
      'Redesigned NeuSkeuoComponents & LocaColors to clean modern surfaces with hairline borders',
      'Updated HomeScreen map authorization prompt and bottom sheet polish',
      'Locked official Android release artifact filename to loca.apk',
    ],
    meta: ['Target SDK: 34 · Min SDK: 26', 'File: loca.apk'],
  },
  {
    version: 'v2.4.4',
    tag: 'STABLE',
    tagClass: 'stable',
    commit: 'release',
    title: 'Modern Loca Icon, Fixed Google & Demo Login, & loca.apk',
    tags: ['safety', 'maps'],
    featured: false,
    downloadUrl: 'https://github.com/shiva4040/Loca/releases/download/v2.4.4/loca.apk',
    summary:
      'Updates the Loca app icon, locks the official package filename to loca.apk, fixes 401 demo login, and adds Google Sign-In fallback.',
    changelog: [
      'Locked official Android release artifact filename to loca.apk',
      'Updated adaptive launcher icon to modern obsidian & emerald spatial pin',
      'Added GetSignInWithGoogleOption fallback & seeded demo@loca.app on backend',
    ],
    meta: ['Target SDK: 34 · Min SDK: 26', 'File: loca.apk'],
  },
  {
    version: 'v2.4.0',
    tag: 'STABLE',
    tagClass: 'stable',
    commit: 'commit d0905bf',
    title: 'Interactive Google Street View & Adaptive Radius',
    tags: ['maps'],
    featured: false,
    downloadUrl: 'https://github.com/shiva4040/Loca/releases/download/v2.4.3/app-debug.apk',
    summary:
      'Introduces interactive Google Street View overlay with adaptive radius lookup, member-targeted panorama positioning, and clean lifecycle management.',
    changelog: [
      'Added StreetViewOverlay.kt with adaptive radius fallback & web panorama deep-link',
      'Enhanced MemberDetailSheet.kt & HomeViewModel.kt for instant member targeting',
      'Added StreetViewIntegrationTest.kt verification suite',
    ],
    meta: ['Date: 2026-10-23', 'Target SDK: 34 · Min SDK: 26'],
    hasVariantFile: true,
  },
  {
    version: 'v2.3.0',
    tag: 'SAFETY ENGINE',
    tagClass: 'stable',
    commit: 'commit 1cd7d23',
    title: 'Impact Severity Classification & Alert Gating',
    tags: ['safety'],
    summary:
      'Refined impact severity taxonomy, strict alert gating to eliminate false alarms, and structured emergency notification formatting.',
    changelog: [
      'Updated ImpactClassificationModel.kt & ImpactEventTaxonomy.kt',
      'Upgraded LocaNotificationHelper.kt & EmergencyCountdownActivity.kt',
      'Added ImpactSeverityClassificationAndNotificationTest.kt',
    ],
    meta: ['Date: 2026-10-23', 'Backend Sync: RealImpactRepository'],
  },
  {
    version: 'v2.2.0',
    tag: 'RELIABILITY',
    tagClass: 'stable',
    commit: 'commit cdcc40b',
    title: 'Master Reliability Upgrade: Audio Siren, SOS Identity & Live Speed',
    tags: ['safety', 'maps'],
    summary:
      'Major reliability overhaul across notifications, impact accuracy, audio/haptic emergency alerts, GPS filtering, and server-side SOS identity sync.',
    changelog: [
      'Added LocaAlertAudioPlayer.kt, LocaAlertVibrator.kt & loca_alert_beep.wav',
      'Added LocaSafetyMonitoringService.kt & LocaBootReceiver.kt',
      'Upgraded backend emergencyService & GpsFilter.kt',
    ],
    meta: ['Date: 2026-10-23', 'Includes Backend + Android'],
  },
  {
    version: 'v2.0.0',
    tag: 'PRODUCTION',
    tagClass: '',
    commit: 'commit 6c635c7',
    title: 'Initial LOCA 3-Tier Production Architecture',
    tags: ['maps'],
    summary:
      'Full-stack release featuring native Kotlin/Jetpack Compose client, WebSocket real-time server, and 17 SQLite migrations.',
    changelog: [
      'Circle management with LOC-XXXX-XXXX member IDs & join code approval',
      'Places & geofencing, trip analytics, tracking sessions, and offline sync queue',
      'Automated backend test suites (Suites 0–10)',
    ],
    meta: ['Date: 2026-10-22', 'Author: Shiva (shiva4040)'],
  },
  {
    version: 'v1.0.0',
    tag: 'FOUNDATION',
    tagClass: '',
    commit: 'milestone',
    title: 'Core Location, Auth & Emergency Foundation',
    tags: ['safety'],
    summary:
      'Initial foundation with JWT + scrypt authentication, basic circle location sharing, and SOS broadcast prototype.',
    changelog: [],
    meta: ['Archive Baseline', 'Android 8.0+'],
  },
];

export default function Downloads({ navigate }) {
  const [filter, setFilter] = useState('all');
  const [variant, setVariant] = useState('release');
  const [modalVersion, setModalVersion] = useState(null);
  const [copiedCmd, setCopiedCmd] = useState(false);

  const visibleVersions = VERSIONS.filter((v) => filter === 'all' || v.tags.includes(filter));

  const copyCommand = async () => {
    const cmd = variant === 'release' ? './gradlew assembleRelease' : './gradlew assembleDebug';
    try {
      await navigator.clipboard.writeText(cmd);
      setCopiedCmd(cmd);
    } catch {
      setCopiedCmd(cmd);
    }
  };

  return (
    <>
      <section className="page-hero">
        <div className="container">
          <div className="hero-badge">
            <span className="dot" />
            <span>ALL PLATFORMS · v2.5.6</span>
          </div>
          <h1>Download LOCA for Your Device</h1>
          <p className="hero-subtitle">
            Choose your platform below—Android APK, Windows PC, Linux binary, iOS SwiftUI package, or Web Portal.
          </p>
          <div className="hero-actions" style={{ marginTop: 18, flexWrap: 'wrap', gap: 10 }}>
            <a className="btn btn-primary" href="https://github.com/shiva4040/Loca/releases/latest/download/loca.apk">
              Android (.apk)
            </a>
            <a className="btn btn-ghost" href="https://github.com/shiva4040/Loca/releases/latest/download/Loca-Windows.exe">
              Windows (.exe)
            </a>
            <a className="btn btn-ghost" href="https://github.com/shiva4040/Loca/releases/latest/download/Loca-Linux">
              Linux (Binary)
            </a>
            <a className="btn btn-ghost" href="https://github.com/shiva4040/Loca/releases/latest/download/Loca-iOS-SwiftUI.zip">
              iOS (SwiftUI .zip)
            </a>
            <a className="btn btn-ghost" href="https://github.com/shiva4040/Loca/releases/latest/download/Loca-Web-Portal.zip">
              Web Bundle (.zip)
            </a>
          </div>
        </div>
      </section>
      <main className="downloads-main">
        <RadarCanvas subtle />

        <div className="container">
          <section className="dl-hero reveal visible">
            <div className="pill-badge">
              <span className="dot-live" />
              <span>ANDROID APK ARCHIVE · API 26+ (ANDROID 8.0+)</span>
            </div>
            <h1>
              Loca Releases &amp; <span className="gradient-text">Version History</span>
            </h1>
            <p>
              Every build of the Loca Kotlin Android &amp; Backend platform — from the initial 3-tier deployment to
              interactive Google Street View and G-force impact classification.
            </p>

            <div className="dl-toolbar">
              <div className="dl-filters" role="group" aria-label="Filter versions">
                {[
                  ['all', `All Versions (${VERSIONS.length})`],
                  ['latest', 'Latest'],
                  ['safety', 'Safety Engine'],
                  ['maps', 'Maps & UI'],
                ].map(([key, label]) => (
                  <button
                    key={key}
                    type="button"
                    className={`filter-btn${filter === key ? ' active' : ''}`}
                    onClick={() => setFilter(key)}
                  >
                    {label}
                  </button>
                ))}
              </div>

              <div className="variant-switch" role="group" aria-label="APK Build Variant">
                <span className="variant-label">Build Variant:</span>
                <button
                  type="button"
                  className={`variant-btn${variant === 'release' ? ' active' : ''}`}
                  onClick={() => setVariant('release')}
                >
                  Release APK (12.2 MB)
                </button>
                <button
                  type="button"
                  className={`variant-btn${variant === 'debug' ? ' active' : ''}`}
                  onClick={() => setVariant('debug')}
                >
                  Debug APK (18.8 MB)
                </button>
              </div>
            </div>
          </section>

          <section className="version-list">
            {visibleVersions.map((v, idx) => (
              <article key={v.version} className={`version-card${v.featured ? ' featured' : ''} reveal visible`}>
                <div className="version-rail">
                  <span className={`rail-dot${v.featured ? ' live' : ''}`} />
                  {idx < visibleVersions.length - 1 && <span className="rail-line" />}
                </div>
                <div className="version-body">
                  <div className="version-top">
                    <div>
                      <div className="version-badges">
                        <span className="v-num">{v.version}</span>
                        <span className={`v-tag ${v.tagClass}`}>{v.tag}</span>
                        <span className="v-commit">{v.commit}</span>
                      </div>
                      <h2>{v.title}</h2>
                    </div>
                    <div className="version-actions">
                      {v.downloadUrl ? (
                        <a
                          href={v.downloadUrl}
                          className={`btn ${v.featured ? 'btn-primary' : 'btn-ghost'}`}
                        >
                          <span>Download loca.apk ({v.version})</span>
                        </a>
                      ) : (
                        <button
                          type="button"
                          className={`btn ${v.featured ? 'btn-primary' : 'btn-ghost'}`}
                          onClick={() => {
                            setCopiedCmd(false);
                            setModalVersion(v.version);
                          }}
                        >
                          <span>Download {v.version}</span>
                        </button>
                      )}
                    </div>
                  </div>

                  <p className="version-summary">{v.summary}</p>

                  {v.changelog.length > 0 && (
                    <ul className="changelog">
                      {v.changelog.map((item) => (
                        <li key={item}>{item}</li>
                      ))}
                    </ul>
                  )}

                  <div className="version-meta-row">
                    {v.meta.map((m) => (
                      <span key={m}>{m}</span>
                    ))}
                    {v.hasVariantFile && (
                      <span>
                        {variant === 'release'
                          ? 'app-release-unsigned.apk (12.17 MB)'
                          : 'app-debug.apk (18.78 MB)'}
                      </span>
                    )}
                  </div>
                </div>
              </article>
            ))}
          </section>
        </div>
      </main>

      {modalVersion && (
        <div
          className="modal-backdrop open"
          onClick={(e) => {
            if (e.target === e.currentTarget) setModalVersion(null);
          }}
        >
          <div className="modal-card">
            <button type="button" className="modal-close" onClick={() => setModalVersion(null)} aria-label="Close">
              ×
            </button>
            <div className="pill-badge">
              <span className="dot-live" />
              <span>{modalVersion}</span>
            </div>
            <h3>Preparing APK Package</h3>
            <p>
              Link your GitHub Release binary URL in <code>web/src/pages/Downloads.jsx</code> for one-click cloud
              downloads on Vercel, or build directly from <code>android-app/</code>.
            </p>
            <div className="modal-box">
              <div className="modal-row">
                <span>Selected Variant</span>
                <strong>{variant === 'release' ? 'Release APK (12.17 MB)' : 'Debug APK (18.78 MB)'}</strong>
              </div>
              <div className="modal-row">
                <span>Local Build Path</span>
                <code>android-app/app/build/outputs/apk/</code>
              </div>
              <div className="modal-row">
                <span>Min Android</span>
                <strong>8.0 (API 26)</strong>
              </div>
            </div>
            <div className="modal-actions">
              <a
                href="/#guide"
                className="btn btn-ghost"
                onClick={(e) => {
                  e.preventDefault();
                  setModalVersion(null);
                  navigate('/#guide');
                }}
              >
                Build Instructions
              </a>
              <button type="button" className="btn btn-primary" onClick={copyCommand}>
                {copiedCmd ? `Copied: ${copiedCmd}` : 'Copy Build Command'}
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
