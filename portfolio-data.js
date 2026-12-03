// Shared by usdt.html (web) and app.html (phone app). Change holdings and orders only here.
// Holdings shown on every device. Format: COIN QUANTITY BUYPRICE
const DEFAULT_HOLDINGS = `XRP 86.2646 0.8469
SOL 0.74078366 67.44
ETH 0.0314874 1583.06
BTC 0.00095197 53256.54
LTC 0.249 40.05
LINK 1.17 8.477
BNB 0.01867314 511.61
USDT 49.81218083 1`;

// Limit buy orders still open on Binance
const OPEN_ORDERS = [
    { id: 'sol-63',   coin: 'SOL', qty: 0.396, price: 63.00, placed: '2026-12-04T01:32:17+06:00' },
    { id: 'sol-60.1', coin: 'SOL', qty: 0.413, price: 60.10, placed: '2026-12-04T01:33:07+06:00' }
];

const BUY_FEE = 0.00075; // taken from the bought coin
