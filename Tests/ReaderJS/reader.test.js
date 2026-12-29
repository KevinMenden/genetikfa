// Testet Auswahl und Markierungen des Readers in jsdom: node reader.test.js <reader.js> [ios|android]
const assert = require('assert');
const fs = require('fs');
const { JSDOM } = require('jsdom');

const src = fs.readFileSync(process.argv[2], 'utf8');
const body = '<h1>Titel</h1><p>Jedes Kind hat ein Risiko von <strong>50 Prozent</strong>, unabhängig vom Geschlecht.</p><p>Risiko 50 Prozent bei AD.</p>';
const dom = new JSDOM(`<html><head></head><body>${body}</body></html>`, { runScripts: 'outside-only' });
const msgs = [];
const platform = process.argv[3] || 'ios';
if (platform === 'android') {
  // Android-Brücke nimmt nur Text entgegen
  dom.window.GFAAndroid = { postMessage: s => { assert.strictEqual(typeof s, 'string'); msgs.push(JSON.parse(s)); } };
} else {
  dom.window.webkit = { messageHandlers: { gfa: { postMessage: m => msgs.push(m) } } };
}
dom.window.scrollTo = () => {};
dom.window.eval(src);
const doc = dom.window.document;

const p = doc.querySelector('p');
const r = doc.createRange();
r.setStart(p.firstChild, 'Jedes Kind hat ein '.length);
r.setEnd(p.childNodes[2], ', unabhängig'.length);
dom.window.getSelection().addRange(r);
doc.dispatchEvent(new dom.window.Event('selectionchange'));

setTimeout(() => {
  const s = msgs.find(m => m.type === 'selection');
  assert.strictEqual(s.quote, 'Risiko von 50 Prozent, unabhängig');
  assert.ok(s.prefix.endsWith('hat ein '));
  assert.ok(s.suffix.startsWith(' vom Geschlecht'));

  dom.window.gfa.setHighlights([
    { id: 'a', quote: s.quote, prefix: s.prefix, suffix: s.suffix, progression: s.progression, color: 'yellow', note: true },
    { id: 'b', quote: '50 Prozent', prefix: 'Risiko ', suffix: ' bei AD', progression: 0.9, color: 'green', note: false },
    { id: 'c', quote: 'nicht im Text', prefix: '', suffix: '', progression: 0, color: 'blue', note: false },
  ]);
  const a = [...doc.querySelectorAll('mark[data-id="a"]')].map(m => m.textContent).join('');
  assert.strictEqual(a, 'Risiko von 50 Prozent, unabhängig', 'Markierung über <strong> hinweg');
  const b = doc.querySelector('mark[data-id="b"]');
  assert.strictEqual(b.parentNode.textContent, 'Risiko 50 Prozent bei AD.', 'zweites Vorkommen anhand des Kontexts');
  const placed = msgs.filter(m => m.type === 'highlightsPlaced').pop();
  assert.strictEqual(placed.count, 2);
  assert.strictEqual(placed.total, 3);

  dom.window.gfa.setHighlights([]);
  assert.strictEqual(doc.body.innerHTML.replace(/<style>.*<\/style>/, ''), body, 'Markierungen spurlos entfernt');
  console.log('Reader-JS (' + platform + '): alle Tests bestanden');
}, 300);
