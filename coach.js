// Trading coach: settings, my trades, and what to do now. Used by app.html and by alerts.html (background check).
(function () {
  const S = window.Signals, MODES = Object.keys(S.MODES), HOUR = 3600000, DAY = 86400000;
  const COINS = ['BTC', 'ETH', 'SOL', 'XRP', 'BNB', 'LTC', 'LINK', 'ADA', 'DOGE', 'PEPE', 'SUI', 'DOT', 'WIF', 'ARB', 'PAXG'];
  const HOSTS = ['https://data-api.binance.vision', 'https://api.binance.com'];
  const read = k => { try { return JSON.parse(localStorage.getItem(k)); } catch (e) { return null; } };
  const write = (k, v) => localStorage.setItem(k, JSON.stringify(v));
  const DEFAULTS = Object.assign({}, S.DEFAULTS, {
    daily: { on: true }, swing: { on: true }, weekly: { on: true }, monthly: { on: true }, provenOnly: true,
    maxOpen: 3, dayLoss: 3, rest: 12, news: true, off: ['PEPE', 'WIF'],
    alerts: { buy: true, sell: true, loss: true, time: true }, quiet: true, quietFrom: 0, quietTo: 7,
    showNews: true, bgOn: true, bgEvery: 15 // minutes between checks while the app is closed
  });
  const copy = o => JSON.parse(JSON.stringify(o));
  function config() {
    const saved = read('coachSettingsV1') || {}, c = Object.assign(copy(DEFAULTS), saved);
    [...MODES, 'alerts'].forEach(k => c[k] = Object.assign({}, DEFAULTS[k], saved[k]));
    return c;
  }
  const saveConfig = c => write('coachSettingsV1', c);

  async function getJson(url) {
    const c = new AbortController(), t = setTimeout(() => c.abort(), 15000);
    try { const r = await fetch(url, { signal: c.signal, cache: 'no-store' }); if (!r.ok) throw new Error(r.status); return await r.json(); }
    finally { clearTimeout(t); }
  }
  async function binance(path) {
    let error;
    for (const h of HOSTS) { try { return await getJson(h + path); } catch (e) { error = e; } }
    throw error;
  }
  async function pool(list, n, work) {
    let i = 0;
    await Promise.all(Array.from({ length: n }, async () => { while (i < list.length) await work(list[i++]); }));
  }
  const bar = k => [k[0], +k[1], +k[2], +k[3], +k[4]];

  // ---- My trades ----
  const trades = () => read('tradesV1') || [];
  const openTrades = () => trades().filter(t => !t.soldAt);
  const closedTrades = () => trades().filter(t => t.soldAt).sort((a, b) => b.soldAt - a.soldAt);
  const profit = (t, price) => t.usd * S.net(t.price, price, t.fee ?? 0.1) / 100;
  const earned = list => list.reduce((s, t) => s + profit(t, t.sold), 0);
  function addTrade(t) { write('tradesV1', [...trades(), Object.assign({ id: 't' + Date.now(), at: Date.now(), fee: config().fee }, t)]); }
  function closeTrade(id, sold) { write('tradesV1', trades().map(t => t.id === id ? Object.assign(t, { sold, soldAt: Date.now() }) : t)); }
  function deleteTrade(id) { write('tradesV1', trades().filter(t => t.id !== id)); }
  // Free cash = the amount I typed, moved by every trade after that
  function cash() {
    const base = read('moneyBaseV1');
    return base === null ? NaN : base - openTrades().reduce((s, t) => s + t.usd, 0) + earned(closedTrades());
  }
  function setCash(amount) { write('moneyBaseV1', amount + openTrades().reduce((s, t) => s + t.usd, 0) - earned(closedTrades())); }
  const money = () => cash() + openTrades().reduce((s, t) => s + t.usd, 0);
  // Day and month in Bangladesh time
  const dhaka = ms => new Date(ms + 6 * HOUR).toISOString();
  const since = n => closedTrades().filter(t => dhaka(t.soldAt).slice(0, n) === dhaka(Date.now()).slice(0, n));
  const today = () => earned(since(10)), month = () => earned(since(7));

  // ---- Market data ----
  // Candles are kept on the phone, so later checks download only the newest ones (saves mobile data)
  const data = read('barsV1') || {}; let news = null, newsAt = 0, dataAt = 0;
  let changed = false;
  Object.values(data).forEach(d => { delete d.price; delete d.at; }); // old candles are fine, an old price is not
  async function load(coin) {
    const d = data[coin] || (data[coin] = {}), now = Date.now();
    if (d.stale || !d.price || now - (d.at || 0) > 55000) {
      const last = d.h1 && d.h1.length >= 168 ? d.h1[d.h1.length - 1][0] : 0, gap = Math.ceil((now - last) / HOUR);
      const list = (await binance(`/api/v3/klines?symbol=${coin}USDT&interval=1h&limit=${gap < 150 ? gap + 2 : 200}`)).map(bar);
      d.price = list[list.length - 1][4];
      const done = list.filter(k => k[0] + HOUR <= now);
      const before = d.h1 && d.h1.length ? d.h1[d.h1.length - 1][0] : 0;
      d.h1 = [...(gap < 150 ? d.h1.filter(k => !done.length || k[0] < done[0][0]) : []), ...done].slice(-200);
      if (d.h1.length && d.h1[d.h1.length - 1][0] !== before) changed = true;
      d.at = now; d.stale = false;
    }
    if (!d.days || now - (d.dayAt || 0) > 6 * HOUR || new Date(now).getUTCDate() !== new Date(d.dayAt).getUTCDate()) {
      const list = (await binance(`/api/v3/klines?symbol=${coin}USDT&interval=1d&limit=251`)).map(bar).filter(k => k[0] + DAY <= now);
      d.days = list.slice(-30).map(k => [k[3], k[2]]); d.emas = S.emaList(list.map(k => k[4]), 50).slice(-11); d.dayAt = now;
    }
  }
  async function loadNews(force) {
    if (!force && Date.now() - newsAt < 600000) return;
    try { news = await getJson('market-brief.json?t=' + (force ? Date.now() : Math.floor(Date.now() / 600000))); newsAt = Date.now(); } catch (e) { /* news is optional */ }
  }
  const freshNews = () => news && config().showNews && Date.now() - Date.parse(news.at) < DAY ? news : null;
  async function refresh(force) { // force: load everything again now
    const c = config();
    if (force) Object.values(data).forEach(d => { d.stale = true; });
    const need = [...new Set(['BTC', ...COINS.filter(x => !c.off.includes(x)), ...openTrades().map(t => t.coin)])];
    let ok = 0;
    await Promise.all([loadNews(force), pool(need, 4, async x => { try { await load(x); ok++; } catch (e) { /* skipped until next time */ } })]);
    if (ok) { dataAt = Date.now(); if (changed) try { write('barsV1', data); changed = false; } catch (e) { console.warn(e); } }
    return ok > 0;
  }

  // ---- What to do now ----
  // A price older than 10 minutes never produces advice
  const live = coin => data[coin] && Date.now() - data[coin].at < 600000 ? data[coin] : null;
  function btc24() { const b = live('BTC'); return b && b.h1.length > 24 ? (b.price / b.h1[b.h1.length - 24][4] - 1) * 100 : NaN; }
  function range(d, mode) {
    const bars = d.h1.slice(-Math.min(S.MODES[mode].hours, 168)), days = mode === 'monthly' ? d.days : [];
    return [Math.min(...bars.map(b => b[3]), ...days.map(x => x[0])), Math.max(...bars.map(b => b[2]), ...days.map(x => x[1]))];
  }
  function coinSignal(coin, mode, c = config()) {
    const d = live(coin);
    if (!d || !d.days || d.h1.length < 168 || Date.now() - d.h1[d.h1.length - 1][0] > 2.5 * HOUR) return { yes: false, ready: false };
    return S.buySignal(mode, ...range(d, mode), d.h1, d.emas, d.price, btc24(), c);
  }
  // Sell and stop prices for a trade that I type in myself
  function tradePlan(coin, mode, price) {
    const d = live(coin);
    if (!d || !d.days || !d.h1.length) return S.plan(mode, price * 0.97, price * 1.05, price);
    const [low, high] = range(d, mode); return S.plan(mode, Math.min(low, price), high, price);
  }
  function block(c) { // short reasons that turn every answer to NO
    const n = freshNews(), m = money(), lost = closedTrades()[0];
    if (c.news && n && n.level === 'bad') return 'Bad news';
    if (openTrades().length >= c.maxOpen) return `${c.maxOpen} trades are open`;
    if (m > 0 && today() <= -m * c.dayLoss / 100) return 'Daily loss limit reached';
    if (lost && profit(lost, lost.sold) < 0 && Date.now() - lost.soldAt < c.rest * HOUR) return `Rest ${c.rest} hours after a loss`;
    if (cash() < 5) return 'No free cash';
    return '';
  }
  // The one-year test showed a loss for this trade type
  function failed(mode, c, t = testResult()) { return !!(c.provenOnly && t && t.same && t[mode] && t[mode].n >= 20 && t[mode].avg <= 0); }
  function advice() {
    const c = config(), now = Date.now(), stop = block(c), t = testResult(), buys = {};
    const sells = openTrades().map(x => { const d = live(x.coin); return { trade: x, price: d ? d.price : NaN, s: S.sellSignal(x, d ? d.h1 : [], d ? d.price : NaN, now, c) }; });
    MODES.filter(m => c[m].on).forEach(mode => {
      buys[mode] = stop || failed(mode, c, t) ? [] : COINS.filter(x => !c.off.includes(x) && !openTrades().some(o => o.coin === x))
        .map(coin => ({ coin, mode, s: coinSignal(coin, mode, c), price: data[coin]?.price })).filter(b => b.s.yes).sort((a, b) => a.s.pos - b.s.pos);
    });
    return { sells, buys, stop, ready: !!live('BTC') };
  }

  // ---- Alerts ----
  const num = n => n >= 1000 ? n.toLocaleString('en-US', { maximumFractionDigits: 2 }) : n >= 1 ? n.toFixed(2) : n >= 0.001 ? n.toFixed(4) : n.toFixed(8);
  const usd = n => (n < 0 ? '-$' : '$') + Math.abs(n).toFixed(2);
  const label = coin => coin === 'PAXG' ? 'Gold' : coin;
  const MODE_NAME = { daily: 'Daily trade', swing: '2-3 days', weekly: 'Weekly trade', monthly: 'Monthly trade' };
  function messages() {
    const a = advice(), out = [], seen = [];
    a.sells.forEach(({ trade: t, price, s }) => {
      if (s.act === 'HOLD') return;
      const p = profit(t, price), money = `${p >= 0 ? 'Profit' : 'Loss'} ${usd(Math.abs(p))}`;
      const title = { SELL: `SELL ${label(t.coin)}: YES`, CUT: `SELL ${label(t.coin)}: YES (stop loss)`, TIME: `${label(t.coin)}: time is over` }[s.act];
      out.push({ key: s.act + t.id, kind: { SELL: 'sell', CUT: 'loss', TIME: 'time' }[s.act], again: s.act === 'TIME' ? 24 : 3, title, body: `Price ${num(price)}. ${money}.` });
    });
    MODES.forEach(m => (a.buys[m] || []).slice(0, 1).forEach(b => {
      if (seen.includes(b.coin)) return; seen.push(b.coin);
      out.push({ key: 'BUY' + b.coin, kind: 'buy', again: 8, title: `BUY ${label(b.coin)}: YES (${MODE_NAME[m]})`, body: `Buy ${num(b.price)}. Sell ${num(b.s.target)}.` });
    }));
    return out;
  }
  const isQuiet = c => { const h = +dhaka(Date.now()).slice(11, 13); return c.quiet && c.quietFrom !== c.quietTo && (c.quietFrom < c.quietTo ? h >= c.quietFrom && h < c.quietTo : h >= c.quietFrom || h < c.quietTo); };
  function sendAlerts() {
    const c = config(), app = window.Android;
    if (!app || !app.notifyUser || app.alertsState() !== 'on') return 0;
    const sent = read('alertsSentV1') || {}, now = Date.now(); let n = 0;
    Object.keys(sent).forEach(k => { if (now - sent[k] > 7 * DAY) delete sent[k]; });
    messages().forEach(m => {
      if (!c.alerts[m.kind] || now - (sent[m.key] || 0) < m.again * HOUR) return;
      if (isQuiet(c) && m.kind !== 'loss' && m.kind !== 'sell') return; // money already in a trade is always reported
      app.notifyUser(m.title, m.body, m.key); sent[m.key] = now; n++;
    });
    write('alertsSentV1', sent);
    return n;
  }

  // Home screen widget: the same answers as the Trade tab
  function sendWidget() {
    const app = window.Android, b = live('BTC'); if (!app || !app.widget || !b) return;
    const a = advice(), c = config(), change = btc24();
    const rows = a.sells.slice(0, 2).map(x => ({ name: 'Sell ' + label(x.trade.coin), yes: x.s.act === 'SELL' || x.s.act === 'CUT', sell: true }));
    MODES.filter(m => c[m].on).forEach(m => { const top = (a.buys[m] || [])[0]; rows.push({ name: MODE_NAME[m] + (top ? ': ' + label(top.coin) : ''), yes: !!top, sell: false }); });
    app.widget(JSON.stringify({ btc: num(b.price), change: isNaN(change) ? '' : (change >= 0 ? '+' : '') + change.toFixed(1) + '%', up: change >= 0, at: Date.now(), rows: rows.slice(0, 5) }));
  }

  // Background check, called by the Android app about every 15 minutes. The settings decide which calls do the work.
  async function background() {
    const c = config(), last = read('bgCheckV1') || 0;
    if (!c.bgOn || Date.now() - last < (c.bgEvery - 5) * 60000) return false; // 5 minutes of slack: Android is not exact
    if (!await refresh()) return false;
    write('bgCheckV1', Date.now());
    sendAlerts();
    sendWidget();
    return true;
  }
  const lastBackground = () => read('bgCheckV1');

  // ---- One-year test of the current rules ----
  const rulesKey = c => JSON.stringify(['v2', c.zone, c.trend, c.btcDrop, c.fee, c.off]);
  async function test(progress) {
    const c = config(), end = Math.floor(Date.now() / HOUR) * HOUR, from = end - 365 * DAY, coins = COINS.filter(x => !c.off.includes(x));
    const pull = async (coin, i, start) => {
      const out = []; let t = start;
      while (t < end) {
        const l = await binance(`/api/v3/klines?symbol=${coin}USDT&interval=${i}&startTime=${t}&limit=1000`);
        out.push(...l.map(bar)); if (l.length < 1000) break; t = l[l.length - 1][0] + 1;
      }
      return out;
    };
    const btcBars = await pull('BTC', '1h', from - 31 * DAY);
    const btc = new Map(btcBars.map((k, i) => [k[0], i >= 24 ? (k[4] / btcBars[i - 24][4] - 1) * 100 : NaN]));
    const all = Object.fromEntries(MODES.map(m => [m, []])); let done = 0;
    progress(0, coins.length);
    await pool(coins, 3, async coin => {
      const h1 = (coin === 'BTC' ? btcBars : await pull(coin, '1h', from - 31 * DAY)).filter(k => k[0] + HOUR <= end);
      const d1 = (await pull(coin, '1d', from - 260 * DAY)).map(k => [k[0], k[4]]);
      for (const m of MODES) { all[m].push(...S.replay(m, h1, d1, btc, c, from)); await new Promise(r => setTimeout(r)); }
      progress(++done, coins.length);
    });
    const sum = l => ({ n: l.length, won: l.length ? l.filter(x => x.gain > 0).length / l.length * 100 : 0, avg: l.length ? l.reduce((s, x) => s + x.gain, 0) / l.length : 0 });
    const res = { at: Date.now(), key: rulesKey(c) };
    for (const m of MODES) res[m] = Object.assign(sum(all[m]), { recent: sum(all[m].filter(x => x.at > end - 90 * DAY)) });
    write('coachTestV1', res);
    return res;
  }
  function testResult() { const r = read('coachTestV1'); return r ? Object.assign(r, { same: r.key === rulesKey(config()) }) : null; }

  const KEYS = ['coachSettingsV1', 'tradesV1', 'moneyBaseV1', 'appSettingsV1', 'myPortfolioV2', 'lookV1', 'foldsV1'];
  const backup = () => JSON.stringify(Object.fromEntries(['app', ...KEYS].map(k => [k, k === 'app' ? 'SystemTools' : read(k)])));
  function restore(text) {
    const o = JSON.parse(text);
    if (o.app !== 'SystemTools' || !(o.tradesV1 === null || Array.isArray(o.tradesV1))) throw new Error('Not a backup');
    KEYS.forEach(k => { if (o[k] !== null && o[k] !== undefined) write(k, o[k]); });
  }
  window.Coach = { COINS, MODES, MODE_NAME, tradePlan, failed, DEFAULTS, config, saveConfig, refresh, advice, coinSignal, messages, sendAlerts, sendWidget, background, lastBackground, trades, openTrades, closedTrades, profit, addTrade, closeTrade, deleteTrade,
    cash, setCash, money, today, month, freshNews, test, testResult, backup, restore, num, usd, label, updatedAt: () => dataAt };
})();
