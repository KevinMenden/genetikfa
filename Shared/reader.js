// Reader-Skript für iOS (WKWebView) und Android (WebView). Einzige Quelle: diese Datei.
// iOS: scripts/sync_reader.py überträgt sie nach App/Sources/Reader/ReaderScript.swift.
// Tests: Tests/ReaderJS (jsdom). __CSS__ wird durch reader.css als JSON-Text ersetzt.
(function () {
  if (window.gfa) { return; }
  // iOS: WKScriptMessageHandler „gfa“, Android: addJavascriptInterface „GFAAndroid“ (nimmt nur Text)
  const post = (type, body) => {
    const msg = Object.assign({ type: type }, body || {});
    try {
      if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.gfa) {
        window.webkit.messageHandlers.gfa.postMessage(msg);
      } else if (window.GFAAndroid) {
        window.GFAAndroid.postMessage(JSON.stringify(msg));
      }
    } catch (e) {}
  };
  // Viele EPUBs haben keinen Viewport, dann rendert WebKit in Desktopbreite (winzige Schrift auf dem iPhone)
  if (!document.querySelector('meta[name="viewport"]')) {
    const vp = document.createElement('meta');
    vp.setAttribute('name', 'viewport');
    vp.setAttribute('content', 'width=device-width, initial-scale=1');
    (document.head || document.documentElement).appendChild(vp);
  }
  const style = document.createElement('style');
  style.textContent = __CSS__;
  (document.head || document.documentElement).appendChild(style);

  const CONTEXT = 40;
  const root = () => document.body || document.documentElement;
  const fullText = () => root().textContent || '';

  function textNodes() {
    const walker = document.createTreeWalker(root(), NodeFilter.SHOW_TEXT, null);
    const out = []; let offset = 0; let n;
    while ((n = walker.nextNode())) {
      const p = n.parentNode && n.parentNode.nodeName ? n.parentNode.nodeName.toLowerCase() : '';
      const len = n.nodeValue.length;
      out.push({ node: n, start: offset, end: offset + len, skip: p === 'style' || p === 'script' });
      offset += len;
    }
    return out;
  }

  function commonPrefix(a, b) { let i = 0; while (i < a.length && i < b.length && a[i] === b[i]) i++; return i; }
  function commonSuffix(a, b) { let i = 0; while (i < a.length && i < b.length && a[a.length - 1 - i] === b[b.length - 1 - i]) i++; return i; }

  function locate(all, h) {
    if (!h.quote) return -1;
    let best = -1, bestScore = -Infinity, idx = all.indexOf(h.quote);
    while (idx !== -1) {
      const pre = all.slice(Math.max(0, idx - h.prefix.length), idx);
      const suf = all.slice(idx + h.quote.length, idx + h.quote.length + h.suffix.length);
      let score = (commonSuffix(pre, h.prefix) + commonPrefix(suf, h.suffix)) * 1000;
      score -= Math.abs(idx / Math.max(all.length, 1) - (h.progression || 0)) * 100;
      if (score > bestScore) { bestScore = score; best = idx; }
      idx = all.indexOf(h.quote, idx + 1);
    }
    return best;
  }

  function wrap(start, end, h) {
    const nodes = textNodes();
    for (const t of nodes) {
      if (t.skip || t.end <= start || t.start >= end) continue;
      let node = t.node;
      const s = Math.max(start, t.start) - t.start;
      const e = Math.min(end, t.end) - t.start;
      if (e < node.nodeValue.length) node.splitText(e);
      if (s > 0) node = node.splitText(s);
      if (!node.nodeValue.trim()) continue;
      const mark = document.createElement('mark');
      mark.className = 'gfa-hl gfa-' + h.color + (h.note ? ' gfa-note' : '');
      mark.setAttribute('data-id', h.id);
      node.parentNode.insertBefore(mark, node);
      mark.appendChild(node);
    }
  }

  function clearMarks() {
    document.querySelectorAll('mark.gfa-hl').forEach(m => {
      const parent = m.parentNode;
      while (m.firstChild) parent.insertBefore(m.firstChild, m);
      parent.removeChild(m);
      parent.normalize();
    });
  }

  function selectionInfo() {
    const sel = window.getSelection();
    if (!sel || sel.isCollapsed || sel.rangeCount === 0) return null;
    const r = sel.getRangeAt(0);
    const quote = r.toString();
    if (!quote.trim()) return null;
    const pre = document.createRange();
    pre.setStart(root(), 0);
    pre.setEnd(r.startContainer, r.startOffset);
    const start = pre.toString().length;
    const all = fullText();
    // Leerraum am Rand abschneiden
    const lead = quote.length - quote.replace(/^\s+/, '').length;
    const trimmed = quote.trim();
    const s = start + lead;
    return {
      quote: trimmed,
      prefix: all.slice(Math.max(0, s - CONTEXT), s),
      suffix: all.slice(s + trimmed.length, s + trimmed.length + CONTEXT),
      progression: s / Math.max(all.length, 1)
    };
  }

  let selTimer = null;
  document.addEventListener('selectionchange', () => {
    clearTimeout(selTimer);
    selTimer = setTimeout(() => {
      const info = selectionInfo();
      post('selection', info || { quote: '' });
    }, 200);
  });

  document.addEventListener('click', (e) => {
    const m = e.target && e.target.closest ? e.target.closest('mark.gfa-hl') : null;
    if (m && window.getSelection().isCollapsed) {
      e.preventDefault();
      post('tapHighlight', { id: m.getAttribute('data-id') });
    }
  }, true);

  let scrollTimer = null;
  window.addEventListener('scroll', () => {
    clearTimeout(scrollTimer);
    scrollTimer = setTimeout(() => {
      const max = Math.max(1, document.documentElement.scrollHeight - window.innerHeight);
      post('scroll', { progression: Math.min(1, Math.max(0, window.scrollY / max)) });
    }, 300);
  }, { passive: true });

  window.gfa = {
    setHighlights(list) {
      clearMarks();
      const all = fullText();
      const placed = [];
      for (const h of list) {
        const at = locate(all, h);
        if (at < 0) continue;
        placed.push({ h: h, start: at, end: at + h.quote.length });
      }
      // von hinten nach vorne, damit Offsets stabil bleiben
      placed.sort((a, b) => b.start - a.start).forEach(p => wrap(p.start, p.end, p.h));
      post('highlightsPlaced', { count: placed.length, total: list.length });
    },
    scrollToHighlight(id) {
      const m = document.querySelector('mark.gfa-hl[data-id="' + id + '"]');
      if (!m) return false;
      m.scrollIntoView({ block: 'center' });
      document.querySelectorAll('mark[data-id="' + id + '"]').forEach(x => {
        x.classList.remove('gfa-flash'); void x.offsetWidth; x.classList.add('gfa-flash');
      });
      return true;
    },
    scrollToFragment(id) {
      const el = document.getElementById(id);
      if (el) el.scrollIntoView({ block: 'start' });
    },
    scrollToProgression(p) {
      const max = Math.max(0, document.documentElement.scrollHeight - window.innerHeight);
      window.scrollTo(0, max * p);
    },
    clearSelection() { const s = window.getSelection(); if (s) s.removeAllRanges(); },
    setScale(percent) { document.documentElement.style.setProperty('--gfa-scale', percent + '%'); },
    setFont(css) { document.documentElement.style.setProperty('--gfa-font', css); }
  };
  post('ready', {});
})();
