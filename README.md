# NetPulse

All-in-one network app for Android (free, all "pro" settings included) + PC agents + web dashboard.

- **Usage history forever**: daily / weekly / monthly / yearly in a compact table + chart. Works without Usage access (own counter); Usage access adds history from before install and per-app usage.
- **Only phone / Only PC / Both together** views.
- **Network (live)**: per-SIM cell info (band, EARFCN, PCI, TAC, eNB, RSRP/RSRQ/SNR), neighbours, signal graph, tower distance (OpenCellID key or manual lat,lon; timing-advance estimate), Wi-Fi details/scan/channel crowding, connection events.
- **Tools**: speed test (history), Facebook/YouTube/etc. reachability, quality guide, latency, ping, traceroute, DNS, port check, public IP; all configurable.
- **Notification**: line 1 speed + signal, line 2 mobile/Wi-Fi usage. Units: KB/s or Mbps.
- **Sync** through your own private repo `netpulse-data` (created automatically from one GitHub token).

## Install
Download `NetPulse.apk` from the latest Release.

## Sync setup (2 minutes)
1. App: Settings > Sync > "Get GitHub token", press *Generate token*, copy, paste, *Sync now*.
2. Windows PC: `powershell -ExecutionPolicy Bypass -File netpulse_pc.ps1 setup` then `... install`.
   Mac/Linux: `pip install psutil && python3 netpulse_pc.py setup && python3 netpulse_pc.py run`.
3. Web: open `index.html`, paste the same token.

The APK is signed with the keystore in this repo (personal-use signing so updates install over each other).


---
Developed by Syed MD Shad · Shad.Linux@Gmail.Com · +8801756684429
