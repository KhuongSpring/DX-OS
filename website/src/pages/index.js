// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
import {useEffect, useRef, useState} from 'react';
import Link from '@docusaurus/Link';
import useDocusaurusContext from '@docusaurus/useDocusaurusContext';
import Layout from '@theme/Layout';
import {content, INSTALL_COMMAND, REPO} from '../components/Landing/content';
import {version} from '../../package.json';
import '../css/landing.css';

// "a *b* c" shows b with the gradient.
function Rich({text}) {
  return text.split('*').map((part, i) => (i % 2 ? <span key={i} className="grad">{part}</span> : part));
}

const TILE_ICONS = [
  <path key="a" d="M4 4h16v6H4zM4 14h7v6H4zM15 14h5v6h-5z" />,
  <g key="b"><path d="M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z" /><path d="M9 12l2 2 4-4" /></g>,
  <g key="c"><path d="M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1" /><path d="M14 10a4 4 0 0 0-5.7 0l-3 3A4 4 0 0 0 11 18.7l1-1" /></g>,
  <g key="d"><path d="M6 9a6 6 0 0 1 12 0c0 7 3 8 3 8H3s3-1 3-8" /><path d="M10 21a2 2 0 0 0 4 0" /></g>,
  <g key="e"><path d="M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1" /><circle cx="12" cy="12" r="3" /></g>,
  <path key="f" d="M4 17l6-6-6-6M12 19h8" />,
  <g key="g"><path d="M6 3h9l4 4v14H6z" /><path d="M14 3v5h5M9 13h7M9 17h5" /></g>,
];
const TILE_WIDE = [true, false, false, true, false, false, false];
const NUMBERS = [17, 10, 6, 40];

function Arrow() {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M5 12h14M13 6l6 6-6 6" />
    </svg>
  );
}

function YamlWindow() {
  const lines = [
    <><span className="k">format</span>: <span className="n">1</span></>,
    <><span className="k">name</span>: <span className="s">equipment</span></>,
    <><span className="k">roles</span>:</>,
    <>{'  - {'}<span className="k">name</span>: <span className="s">BORROWER</span>{'}'}</>,
    <>{'  - {'}<span className="k">name</span>: <span className="s">KEEPER</span>, <span className="k">staff</span>: <span className="n">true</span>{'}'}</>,
    <><span className="k">entities</span>:</>,
    <>{'  '}<span className="k">loan</span>:</>,
    <>{'    '}<span className="k">access</span>: {'{'}<span className="s">BORROWER</span>: own, <span className="s">KEEPER</span>: all{'}'}</>,
    <>{'    '}<span className="k">process</span>: {'{'}<span className="k">family</span>: <span className="s">approval</span>, <span className="k">handler</span>: <span className="s">KEEPER</span>{'}'}<span className="caret" /></>,
  ];
  return (
    <div className="win">
      <div className="win-bar"><i className="dot" /><i className="dot" /><i className="dot" /><span>equipment.yaml</span></div>
      <pre className="code">
        {lines.map((line, i) => <span key={i} className="l" style={{'--i': i}}>{line}</span>)}
      </pre>
    </div>
  );
}

function Hero({t}) {
  const stage = useRef(null);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    const el = stage.current;
    if (!el || !window.matchMedia('(hover:hover)').matches || window.matchMedia('(prefers-reduced-motion:reduce)').matches) return undefined;
    const box = el.parentElement;
    const move = (e) => {
      const r = box.getBoundingClientRect();
      const x = (e.clientX - r.left) / r.width - 0.5;
      const y = (e.clientY - r.top) / r.height - 0.5;
      el.style.transform = `rotateY(${x * 8}deg) rotateX(${-y * 8}deg)`;
    };
    const leave = () => { el.style.transform = ''; };
    box.addEventListener('pointermove', move);
    box.addEventListener('pointerleave', leave);
    return () => { box.removeEventListener('pointermove', move); box.removeEventListener('pointerleave', leave); };
  }, []);

  const copy = async () => {
    try { await navigator.clipboard.writeText(INSTALL_COMMAND); } catch (e) { /* clipboard blocked */ }
    setCopied(true);
    setTimeout(() => setCopied(false), 1600);
  };

  return (
    <header className="hero">
      <div className="wrap hero-grid">
        <div>
          <span className="eyebrow"><b>v{version}</b> <span>{t.eyebrow}</span></span>
          <h1><Rich text={t.title} /></h1>
          <p className="lead">{t.lead}</p>
          <div className="cta">
            <Link className="btn primary" to="/developers/docs/trinh-dien"><span>{t.demo}</span><Arrow /></Link>
            <Link className="btn ghost" to="/developers/docs/bat-dau-nhanh">{t.start}</Link>
          </div>
          <div className="install">
            <span className="pr">$</span><code>{INSTALL_COMMAND}</code>
            <button type="button" onClick={copy}>{copied ? t.copied : t.copy}</button>
          </div>
          <div className="chips">
            {['Keycloak', 'APISIX', 'PostgreSQL', 'Flowable', 'SeaweedFS', 'ClamAV'].map((n) => <span key={n} className="chip">{n}</span>)}
          </div>
        </div>
        <div className="vis" aria-hidden="true">
          <span className="badge-float">{t.float1}</span>
          <span className="badge-float two">{t.float2}</span>
          <div className="stage" ref={stage}>
            <YamlWindow />
            <div className="win">
              <div className="win-bar"><i className="dot" /><i className="dot" /><i className="dot" /><span>localhost:9080</span></div>
              <div className="app">
                <aside><i className="on">{t.appInbox}</i><i>{t.appLoan}</i><i>{t.appStats}</i></aside>
                <main>
                  <h4>{t.appHead}</h4>
                  <div className="app-row"><b>LOAN-2026-0007</b><span className="tag w">{t.pending}</span><button className="mini" type="button" tabIndex={-1}>{t.approve}</button></div>
                  <div className="app-row"><b>LOAN-2026-0006</b><span className="tag ok">{t.approved}</span></div>
                  <div className="app-row"><b>LOAN-2026-0005</b><span className="tag ok">{t.approved}</span></div>
                </main>
              </div>
            </div>
          </div>
        </div>
      </div>
      <div className="wrap">
        <div className="marq reveal">
          <small>{t.marquee}</small>
          <div className="track">
            {[0, 1].flatMap((k) => ['Apache APISIX', 'Keycloak', 'PostgreSQL', 'Flowable', 'SeaweedFS', 'ClamAV'].map((n) => <span key={`${k}-${n}`}>{n}</span>))}
          </div>
        </div>
      </div>
    </header>
  );
}

function SectionHead({kicker, title, lead}) {
  return (
    <div className="sec-head reveal">
      <span className="kicker">{kicker}</span>
      <h2><Rich text={title} /></h2>
      {lead && <p>{lead}</p>}
    </div>
  );
}

function Tick() {
  return <span className="tick"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12l5 5 9-10" /></svg></span>;
}

function Landing({t, numbersLabels}) {
  return (
    <>
      <Hero t={t.hero} />

      <section id="why">
        <div className="wrap">
          <SectionHead kicker={t.why.kicker} title={t.why.title} lead={t.why.lead} />
          <div className="story">
            {t.why.cards.map((c, i) => (
              <div key={c.h} className="card reveal" style={{'--d': `${i * 0.12}s`}}>
                <span className="no">0{i + 1} · {c.tag}</span><h3>{c.h}</h3><p>{c.p}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      <section id="how">
        <div className="wrap">
          <SectionHead kicker={t.how.kicker} title={t.how.title} />
          <div className="steps">
            {t.how.steps.map((s, i) => (
              <div key={s.h} className="step reveal" style={{'--d': `${i * 0.15}s`}}>
                <div className="num">{i + 1}</div><h3>{s.h}</h3><p>{s.p}</p>
              </div>
            ))}
          </div>
        </div>
      </section>

      <section id="features">
        <div className="wrap">
          <SectionHead kicker={t.features.kicker} title={t.features.title} lead={t.features.lead} />
          <div className="bento">
            {t.features.tiles.map((tile, i) => (
              <div key={tile.h} className={`tile reveal${TILE_WIDE[i] ? ' w4' : ''}`} style={{'--d': `${(i % 3) * 0.08}s`}}>
                <div className="ico"><svg viewBox="0 0 24 24" aria-hidden="true">{TILE_ICONS[i]}</svg></div>
                <h3>{tile.h}</h3><p>{tile.p}</p>
                {i === 2 && <div className="hash"><i>a3f1</i><i>9c07</i><i className="bad">7be?</i><i>e2d4</i></div>}
              </div>
            ))}
          </div>
        </div>
      </section>

      <section id="ai">
        <div className="wrap ai">
          <div className="reveal">
            <span className="kicker">{t.ai.kicker}</span>
            <h2><Rich text={t.ai.title} /></h2>
            <p className="ai-lead">{t.ai.lead}</p>
            <ul className="list">
              {t.ai.points.map((p) => (
                <li key={p.h}><Tick /><span><b>{p.h}</b><span>{p.p}</span></span></li>
              ))}
            </ul>
          </div>
          <div className="chat reveal" style={{'--d': '0.1s'}} aria-hidden="true">
            <div className="bub u" style={{'--i': 0}}>{t.ai.chat.u1}</div>
            <div className="bub a" style={{'--i': 1}}>{t.ai.chat.a1}</div>
            <div className="bub u" style={{'--i': 2}}>{t.ai.chat.u2}</div>
            <div className="draft"><b>{t.ai.chat.draft}</b>
              <div className="flow">
                {t.ai.chat.flow.map((f, i) => <span key={f} className={i === 3 ? 'me' : undefined}>{f}</span>)}
              </div>
            </div>
          </div>
        </div>
      </section>

      <section className="nums-sec">
        <div className="wrap nums">
          {NUMBERS.map((n, i) => (
            <div key={n} className="num-card reveal" style={{'--d': `${i * 0.08}s`}}>
              <strong className="grad" data-count={n}>0</strong><span>{numbersLabels[i]}</span>
            </div>
          ))}
        </div>
      </section>

      <section id="demo">
        <div className="wrap">
          <SectionHead kicker={t.demo.kicker} title={t.demo.title} />
          <div className="demo">
            <div className="big reveal">
              <h3>{t.demo.h}</h3>
              <p>{t.demo.p}</p>
              <div className="cta">
                <Link className="btn primary" to="/developers/docs/trinh-dien"><span>{t.demo.script}</span><Arrow /></Link>
              </div>
            </div>
            <div className="roles reveal" style={{'--d': '0.12s'}}>
              {t.demo.roles.map((r) => (
                <div key={r.u} className="role">
                  <span className="av">{r.a}</span>
                  <span><b>{r.n}</b><small>{r.s}</small></span>
                  <code>{r.u}</code>
                </div>
              ))}
            </div>
          </div>
        </div>
      </section>

      <section id="evidence">
        <div className="wrap">
          <SectionHead kicker={t.evidence.kicker} title={t.evidence.title} lead={t.evidence.lead} />
          <div className="ev">
            {t.evidence.cards.map((c, i) => (
              <Link key={c.to} className="reveal" style={{'--d': `${i * 0.07}s`}} to={c.to}>
                <b><span>{c.h}</span><svg viewBox="0 0 24 24" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M7 17L17 7M8 7h9v9" /></svg></b>
                <span>{c.p}</span>
              </Link>
            ))}
          </div>
          <div className="band reveal">
            <h2><Rich text={t.band.title} /></h2>
            <p>{t.band.p}</p>
            <div className="cta">
              <Link className="btn primary" to="/developers/docs/bat-dau-nhanh"><span>{t.band.start}</span><Arrow /></Link>
              <Link className="btn ghost" to="/developers/">{t.band.dev}</Link>
              <a className="btn ghost" href={REPO} target="_blank" rel="noopener noreferrer">{t.band.source}</a>
            </div>
          </div>
        </div>
      </section>
    </>
  );
}

export default function Home() {
  const {i18n} = useDocusaurusContext();
  const locale = content[i18n.currentLocale] ? i18n.currentLocale : 'vi';
  const t = content[locale];
  const root = useRef(null);

  useEffect(() => {
    const el = root.current;
    if (!el) return undefined;
    el.classList.add('js');
    const cleanups = [];

    const reveal = new IntersectionObserver((entries) => entries.forEach((e) => {
      if (e.isIntersecting) { e.target.classList.add('in'); reveal.unobserve(e.target); }
    }), {threshold: 0.18});
    el.querySelectorAll('.reveal').forEach((n) => reveal.observe(n));
    cleanups.push(() => reveal.disconnect());

    const count = new IntersectionObserver((entries) => entries.forEach((e) => {
      if (!e.isIntersecting) return;
      count.unobserve(e.target);
      const to = Number(e.target.dataset.count);
      const t0 = performance.now();
      const step = (now) => {
        const p = Math.min(1, (now - t0) / 1400);
        e.target.textContent = String(Math.round(to * (1 - (1 - p) ** 3)));
        if (p < 1) requestAnimationFrame(step);
      };
      requestAnimationFrame(step);
    }), {threshold: 0.6});
    el.querySelectorAll('[data-count]').forEach((n) => count.observe(n));
    cleanups.push(() => count.disconnect());

    el.querySelectorAll('.tile').forEach((tile) => {
      const move = (e) => {
        const r = tile.getBoundingClientRect();
        tile.style.setProperty('--mx', `${e.clientX - r.left}px`);
        tile.style.setProperty('--my', `${e.clientY - r.top}px`);
      };
      tile.addEventListener('pointermove', move);
      cleanups.push(() => tile.removeEventListener('pointermove', move));
    });
    return () => cleanups.forEach((fn) => fn());
  }, [locale]);

  return (
    <Layout title={t.meta.title} description={t.meta.description} wrapperClassName="dxl-wrap">
      <div className="dxl" ref={root}>
        <div className="dxl-bg" aria-hidden="true"><div className="blob b1" /><div className="blob b2" /><div className="blob b3" /></div>
        <Landing t={t} numbersLabels={t.numbers} />
      </div>
    </Layout>
  );
}
