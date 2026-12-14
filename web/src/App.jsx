import { useEffect, useState } from 'react';
import Home from './pages/Home.jsx';
import Downloads from './pages/Downloads.jsx';

export default function App() {
  const [path, setPath] = useState(() => window.location.pathname);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [scrollPct, setScrollPct] = useState(0);
  const [cursor, setCursor] = useState({ x: -500, y: -500 });

  useEffect(() => {
    const onPop = () => setPath(window.location.pathname);
    window.addEventListener('popstate', onPop);
    return () => window.removeEventListener('popstate', onPop);
  }, []);

  useEffect(() => {
    const onScroll = () => {
      const h = document.documentElement;
      const max = h.scrollHeight - h.clientHeight;
      setScrollPct(max > 0 ? (h.scrollTop / max) * 100 : 0);
    };
    const onMove = (e) => setCursor({ x: e.clientX, y: e.clientY });
    window.addEventListener('scroll', onScroll, { passive: true });
    window.addEventListener('pointermove', onMove, { passive: true });
    return () => {
      window.removeEventListener('scroll', onScroll);
      window.removeEventListener('pointermove', onMove);
    };
  }, []);

  const navigate = (to) => {
    setDrawerOpen(false);
    if (to.startsWith('/#')) {
      const hash = to.slice(1);
      if (path !== '/') {
        window.history.pushState({}, '', '/');
        setPath('/');
        setTimeout(() => document.querySelector(hash)?.scrollIntoView({ behavior: 'smooth' }), 60);
      } else {
        document.querySelector(hash)?.scrollIntoView({ behavior: 'smooth' });
      }
      return;
    }
    window.history.pushState({}, '', to);
    setPath(to);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const isDownloads = path === '/downloads' || path === '/downloads.html';

  return (
    <div className={isDownloads ? 'page-downloads' : 'page-home'}>
      <div className="cursor-glow" style={{ left: cursor.x, top: cursor.y }} aria-hidden="true" />
      <div className="scroll-progress" style={{ width: `${scrollPct}%` }} aria-hidden="true" />

      <header className="nav-shell">
        <nav className="nav-inner">
          <a
            href="/"
            className="brand"
            onClick={(e) => {
              e.preventDefault();
              navigate('/');
            }}
          >
            <span className="brand-pulse" />
            <span className="brand-name">LOCA</span>
            <span className="brand-tag">{isDownloads ? 'RELEASES' : 'v2.4.0'}</span>
          </a>

          <div className="nav-links">
            <a
              href="/#features"
              className="nav-link"
              onClick={(e) => {
                e.preventDefault();
                navigate('/#features');
              }}
            >
              Features
            </a>
            <a
              href="/#architecture"
              className="nav-link"
              onClick={(e) => {
                e.preventDefault();
                navigate('/#architecture');
              }}
            >
              Architecture
            </a>
            <a
              href="/#guide"
              className="nav-link"
              onClick={(e) => {
                e.preventDefault();
                navigate('/#guide');
              }}
            >
              Guide
            </a>
            <a
              href="/#credits"
              className="nav-link"
              onClick={(e) => {
                e.preventDefault();
                navigate('/#credits');
              }}
            >
              Credits
            </a>
            <a
              href="/downloads"
              className={`nav-cta${isDownloads ? ' active' : ''}`}
              onClick={(e) => {
                e.preventDefault();
                navigate('/downloads');
              }}
            >
              <span>{isDownloads ? 'All Versions' : 'Downloads'}</span>
            </a>
          </div>

          <button
            type="button"
            className="nav-toggle"
            aria-label="Toggle Menu"
            onClick={() => setDrawerOpen((o) => !o)}
          >
            <span />
            <span />
          </button>
        </nav>
      </header>

      <div className={`mobile-drawer${drawerOpen ? ' open' : ''}`}>
        <a href="/#features" className="drawer-link" onClick={(e) => { e.preventDefault(); navigate('/#features'); }}>
          Features
        </a>
        <a href="/#architecture" className="drawer-link" onClick={(e) => { e.preventDefault(); navigate('/#architecture'); }}>
          Architecture
        </a>
        <a href="/#guide" className="drawer-link" onClick={(e) => { e.preventDefault(); navigate('/#guide'); }}>
          Guide
        </a>
        <a href="/#credits" className="drawer-link" onClick={(e) => { e.preventDefault(); navigate('/#credits'); }}>
          Credits
        </a>
        <a href="/downloads" className="drawer-link highlight" onClick={(e) => { e.preventDefault(); navigate('/downloads'); }}>
          Downloads &amp; Versions
        </a>
      </div>

      {isDownloads ? <Downloads navigate={navigate} /> : <Home navigate={navigate} />}

      <footer className="footer">
        <div className="container footer-inner">
          <div className="footer-brand">
            <span className="brand-pulse" />
            <span>LOCA Safety Platform · Built by Shiva</span>
          </div>
          <div className="footer-links">
            <a
              href="/downloads"
              onClick={(e) => {
                e.preventDefault();
                navigate('/downloads');
              }}
            >
              All Versions &amp; Downloads
            </a>
            <a
              href="/#guide"
              onClick={(e) => {
                e.preventDefault();
                navigate('/#guide');
              }}
            >
              Documentation
            </a>
            <a
              href="/#credits"
              onClick={(e) => {
                e.preventDefault();
                navigate('/#credits');
              }}
            >
              Credits
            </a>
          </div>
        </div>
      </footer>
    </div>
  );
}
