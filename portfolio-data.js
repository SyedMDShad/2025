// Shared by usdt.html (web) and app.html (phone app). Change holdings and orders only here.
// Holdings shown on every device. Format: COIN QUANTITY BUYPRICE
// After changing this file, raise APP_VERSION and ?v= in app.html so the phone app updates at once.
const DEFAULT_HOLDINGS = `SOL 1.27878366 65.61
XRP 98.9646 0.839
BTC 0.00107228 52920
ETH 0.0314874 1583.06
LINK 1.17 8.477
LTC 0.249 40.05
BNB 0.01859586 511.61`;

// Limit buy orders still open on Binance (none now). Example:
// { id: 'sol-60', coin: 'SOL', qty: 0.4, price: 60, placed: '2026-12-04T01:00:00+06:00' }
const OPEN_ORDERS = [];

const BUY_FEE = 0.00075; // taken from the bought coin
