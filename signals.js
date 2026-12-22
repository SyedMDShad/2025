// Buy low / sell high rules shared by the app screen, the background alerts and the one-year test.
// Each trade type has a price range (its lowest and highest price). Buy near the low, sell near the high.
// h1: closed 1-hour candles [time, open, high, low, close], oldest first.
(function (root) {
  const HOUR = 3600000, DAY = 86400000;
  // hours: length of the range. turn: hours the price must hold above the low. min: smallest useful low-to-high gap in %. days: reminder.
  const MODES = {
    daily: { hours: 24, turn: 2, min: 1.5, days: 2 },
    swing: { hours: 72, turn: 3, min: 2.5, days: 4 },
    weekly: { hours: 168, turn: 6, min: 4, days: 8 },
    monthly: { hours: 720, turn: 12, min: 8, days: 35 }
  };
  const DEFAULTS = {
    zone: 25,      // buy only in the lowest X% of the range
    trend: true,   // no buying while the coin keeps falling
    btcDrop: 4,    // no buying when Bitcoin fell more than X% in 24h
    fee: 0.1       // Binance fee per side, %
  };
  function emaList(list, n) {
    if (list.length < n) return [];
    let e = list.slice(0, n).reduce((a, b) => a + b, 0) / n; const k = 2 / (n + 1), out = [e];
    for (let i = n; i < list.length; i++) out.push(e = list[i] * k + e * (1 - k));
    return out;
  }
  // Falling: below the 50-day average while that average itself lost over 2% in 10 days
  function isFalling(emas, price) {
    const now = emas[emas.length - 1], before = emas[emas.length - 11];
    return !(now > 0 && before > 0) || (price < now && now < before * 0.98);
  }
  const net = (buy, sell, fee) => (sell * (1 - fee / 100) / (buy * (1 + fee / 100)) - 1) * 100; // % after both fees
  // Where to sell and where to stop, from the range
  function plan(mode, low, high, price) {
    const range = high - low, m = MODES[mode].min / 100;
    return { target: Math.max(high - range * 0.1, price * (1 + m)), stop: Math.min(low - range * 0.2, price * (1 - m / 2)) };
  }
  function buySignal(mode, low, high, h1, emas, price, btc24, cfg) {
    const m = MODES[mode], n = h1.length;
    if (!(price > 0 && high > low) || n < m.turn + 1) return { yes: false, ready: false };
    const pos = Math.max(0, Math.min(100, (price - low) / (high - low) * 100)), room = (high - (high - low) * 0.1) / price * 100 - 100;
    const out = Object.assign({ ready: true, low, high, pos }, plan(mode, low, high, price));
    const recent = h1.slice(-m.turn), turned = price > low && recent.every(b => b[3] > low) && price > h1[n - 1 - m.turn][4] && h1[n - 1][4] > h1[n - 1][1];
    out.yes = pos <= cfg.zone && room >= m.min && btc24 > -cfg.btcDrop && !(cfg.trend && isFalling(emas, price)) && turned;
    return out;
  }
  function sellSignal(trade, h1, price, now, cfg) {
    const m = MODES[trade.mode] || MODES.weekly, target = trade.target || trade.price * (1 + m.min / 100), stop = trade.stop || trade.price * (1 - m.min / 200);
    if (!(price > 0)) return { act: 'HOLD', target, stop };
    if (price >= target) return { act: 'SELL', target, stop };
    if (price <= stop) return { act: 'CUT', target, stop };
    // Most of the way up and turning down again: take the profit before it falls back
    const n = h1.length, way = (price - trade.price) / (target - trade.price);
    if (way >= 0.7 && net(trade.price, price, cfg.fee) > 0 && n > m.turn && price < h1[n - 1 - m.turn][4] && h1[n - 1][4] < h1[n - 1][1]) return { act: 'SELL', target, stop };
    if (now - trade.at >= m.days * DAY) return { act: 'TIME', target, stop };
    return { act: 'HOLD', target, stop };
  }
  // Replay old candles hour by hour, using only what was known at that hour. d1: [[time, close], ...]. btc: Map(time -> 24h change %)
  function replay(mode, h1, d1, btc, cfg, from) {
    const m = MODES[mode], out = [], days = d1.map(k => k[0]), all = emaList(d1.map(k => k[1]), 50); let open = null, di = 0;
    for (let i = m.hours; i < h1.length; i++) {
      const b = h1[i], t = b[0] + HOUR;
      if (t < from) continue;
      while (di < days.length && days[di] + DAY <= t) di++;
      const tail = h1.slice(Math.max(0, i - 13), i + 1);
      if (open) {
        let exit = 0; // when one candle touches both levels, count the loss
        if (b[3] <= open.stop) exit = Math.min(open.stop, b[1]);
        else if (b[2] >= open.target) exit = Math.max(open.target, b[1]);
        else if (sellSignal(open, tail, b[4], t, cfg).act !== 'HOLD') exit = b[4];
        if (exit) { out.push({ gain: net(open.price, exit, cfg.fee), at: open.at }); open = null; }
        continue;
      }
      let low = Infinity, high = 0;
      for (let j = i - m.hours + 1; j <= i; j++) { if (h1[j][3] < low) low = h1[j][3]; if (h1[j][2] > high) high = h1[j][2]; }
      const s = buySignal(mode, low, high, tail, all.slice(Math.max(0, di - 49 - 11), Math.max(0, di - 49)), b[4], btc.get(b[0]) ?? NaN, cfg);
      if (s.yes) open = { mode, price: b[4], at: t, target: s.target, stop: s.stop };
    }
    return out;
  }
  // 30-day outlook from this coin's own past. days: closed daily candles. Each past 30-day move is scaled to today's
  // price swings, and only past days in the same state (falling or not) are used when there are enough of them.
  function outlook(days) {
    const n = days.length, c = days.map(k => k[4]); if (n < 200) return null;
    const emas = emaList(c, 50), vol = [0]; let v = 0;
    for (let i = 1; i < n; i++) { const r = Math.log(c[i] / c[i - 1]); v = i < 20 ? v + r * r / 19 : v * 0.94 + r * r * 0.06; vol.push(Math.sqrt(v)); }
    const falling = i => i >= 60 && isFalling(emas.slice(i - 59, i - 48), c[i]), state = falling(n - 1), all = [];
    for (let i = 60; i < n - 30; i++) {
      let up = 0, down = Infinity;
      for (let j = i + 1; j <= i + 30; j++) { up = Math.max(up, days[j][2]); down = Math.min(down, days[j][3]); }
      const k = Math.max(0.5, Math.min(2, vol[n - 1] / vol[i]));
      all.push({ up: Math.log(up / c[i]) * k, down: Math.log(down / c[i]) * k, end: Math.log(c[i + 30] / c[i]) * k, same: falling(i) === state });
    }
    const same = all.filter(x => x.same), use = same.length >= 120 ? same : all, ends = use.map(x => x.end).sort((a, b) => a - b), at = q => ends[Math.floor(q * (ends.length - 1))];
    return {
      state, range: price => [price * Math.exp(at(0.15)), price * Math.exp(at(0.85))],
      chance: (price, level) => { const x = Math.log(level / price); return use.filter(w => x >= 0 ? w.up >= x : w.down <= x).length / use.length * 100; } // price touches the level within 30 days
    };
  }
  root.Signals = { outlook, MODES, DEFAULTS, emaList, isFalling, net, plan, buySignal, sellSignal, replay };
})(typeof window === 'undefined' ? globalThis : window);
