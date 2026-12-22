// Buy / sell rules shared by the app screen, the background alerts and the one-year test.
// h1: closed 1-hour candles [time, open, high, low, close], oldest first. d1: closed daily closes.
(function (root) {
  const DEFAULTS = {
    daily: { on: true, target: 2, stop: 2, days: 2 },
    weekly: { on: true, target: 5, stop: 4, days: 7 },
    zone: 25,      // buy only in the lowest X% of the range
    trend: true,   // buy only when the coin is above its 50-day average
    btcDrop: 4,    // no buying when Bitcoin fell more than X% in 24h
    fee: 0.1       // Binance fee per side, %
  };
  const HOURS = { daily: 24, weekly: 168 }, HOUR = 3600000, DAY = 86400000;
  function ema(list, n) {
    if (list.length < n) return NaN;
    let e = list.slice(0, n).reduce((a, b) => a + b, 0) / n; const k = 2 / (n + 1);
    for (let i = n; i < list.length; i++) e = list[i] * k + e * (1 - k);
    return e;
  }
  // Profit in % after both fees
  const net = (buy, sell, fee) => (sell * (1 - fee / 100) / (buy * (1 + fee / 100)) - 1) * 100;

  function buySignal(mode, h1, e50, price, btc24, cfg) {
    const n = HOURS[mode], rule = cfg[mode], bars = h1.slice(-n);
    if (bars.length < n || !(price > 0)) return { act: 'NONE', why: 'Not enough price data yet.' };
    let low = Infinity, high = 0, lowAt = 0;
    bars.forEach((b, i) => { if (b[3] <= low) { low = b[3]; lowAt = i; } if (b[2] > high) high = b[2]; });
    const pos = Math.max(0, Math.min(100, (price - low) / (high - low || 1) * 100)), range = (high / low - 1) * 100;
    const out = { low, high, pos, range, target: price * (1 + rule.target / 100), stop: price * (1 - rule.stop / 100) };
    const say = (act, why) => Object.assign(out, { act, why });
    const span = mode === 'daily' ? '24-hour' : '7-day';
    if (pos >= 80) return say('HIGH', `Near its ${span} high. Do not buy here.`);
    if (pos > cfg.zone) return say('WAIT', `Not low enough yet. ${span} low is ${((price / low - 1) * 100).toFixed(1)}% below this price.`);
    if (range < rule.target) return say('WAIT', `Price is moving too little to reach +${rule.target}%.`);
    if (!(btc24 > -cfg.btcDrop)) return say('WAIT', isNaN(btc24) ? 'Waiting for the Bitcoin price.' : `Bitcoin fell ${Math.abs(btc24).toFixed(1)}% in 24 hours. Too risky.`);
    if (cfg.trend && !(price > e50)) return say('WAIT', 'Price is low, but the coin is in a downtrend. It can fall more.');
    const a = bars[n - 1], b = bars[n - 2];
    if (price < low || n - 1 - lowAt < 2 || !(a[4] > b[4] && a[4] > a[1])) return say('WAIT', 'Price is low but may still be falling. Wait until it stops.');
    return say('BUY', `Near its ${span} low and the fall has stopped.`);
  }
  function sellSignal(trade, price, now, cfg) {
    const rule = cfg[trade.mode], gain = net(trade.price, price, cfg.fee), days = (now - trade.at) / DAY;
    if (!(price > 0)) return { act: 'HOLD', gain: NaN, why: 'Waiting for the price.' };
    if (price >= trade.price * (1 + rule.target / 100)) return { act: 'SELL', gain, why: `Your +${rule.target}% target is reached.` };
    if (price <= trade.price * (1 - rule.stop / 100)) return { act: 'CUT', gain, why: `It fell ${rule.stop}% below your buy price. Selling now stops a bigger loss.` };
    if (days >= rule.days) return { act: 'TIME', gain, why: `${rule.days} days are over and the target was not reached. Decide: sell or keep.` };
    return { act: 'HOLD', gain, why: `Wait for +${rule.target}%.` };
  }
  // Replay old candles hour by hour, using only what was known at that hour.
  // d1full: [[time, close], ...]. btc: Map(candle time -> Bitcoin 24h change in %).
  function replay(mode, h1, d1full, btc, cfg, from) {
    const rule = cfg[mode], out = []; let open = null, di = 0, e50 = NaN, closes = [];
    for (let i = HOURS[mode]; i < h1.length; i++) {
      const b = h1[i], t = b[0] + HOUR;
      if (t < from) continue;
      if (open) {
        const tp = open.price * (1 + rule.target / 100), sl = open.price * (1 - rule.stop / 100);
        let exit = 0; // when one candle touches both levels, count the loss
        if (b[3] <= sl) exit = Math.min(sl, b[1]); else if (b[2] >= tp) exit = tp; else if (t - open.at >= rule.days * DAY) exit = b[4];
        if (exit) { out.push({ gain: net(open.price, exit, cfg.fee), at: open.at }); open = null; }
        continue;
      }
      let moved = false;
      while (di < d1full.length && d1full[di][0] + DAY <= t) { closes.push(d1full[di++][1]); moved = true; }
      if (moved) e50 = ema(closes.slice(-250), 50);
      const s = buySignal(mode, h1.slice(i - HOURS[mode] + 1, i + 1), e50, b[4], btc.get(b[0]) ?? NaN, cfg);
      if (s.act === 'BUY') open = { price: b[4], at: t };
    }
    return out;
  }
  root.Signals = { DEFAULTS, HOURS, ema, net, buySignal, sellSignal, replay };
})(typeof window === 'undefined' ? globalThis : window);
