// Shared by usdt.html (web) and app.html (phone app). Change holdings and orders only here.
// Holdings shown on every device. Format: COIN QUANTITY BUYPRICE
// After changing this file, raise APP_VERSION and ?v= in app.html so the phone app updates at once.
const DEFAULT_HOLDINGS = `XRP 115.3646 0.831364
SOL 1.38695876 64.7892
BTC 0.00120228 52159.23
ETH 0.0357874 1558.0903
LINK 1.17 8.477
LTC 0.249 40.05
BNB 0.01854324 511.61`;

// Limit buy orders still open on Binance (none now). Example:
// { id: 'sol-60', coin: 'SOL', qty: 0.4, price: 60, placed: '2026-12-04T01:00:00+06:00' }
const OPEN_ORDERS = [];

const BUY_FEE = 0.00075; // taken from the bought coin
// Free USDT after selling everything (22 Dec 2026). Used only until an amount is saved on the phone.
const START_CASH = 313;
