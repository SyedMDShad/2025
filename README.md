# NetPulse

All-in-one network app for Android (free, all "pro" settings included) + PC agent + web dashboard.

- **Usage history forever**: daily / weekly / monthly / yearly, per-app for recent days, never lowered when Android purges its stats.
- **Network**: live cell info (operator, band, EARFCN, PCI, TAC, eNB, RSRP/RSRQ/SNR), neighbours, signal graph, SIMs, Wi-Fi details & scan, connection info.
- **Tools**: speed test, TCP latency/jitter, ping, traceroute, DNS, port check, public IP.
- **Speed notification** with status-bar speed icon, data pack tracker, monthly limit, signal log.
- **Sync** phone ↔ PC ↔ web through your own private GitHub repo (`data/<device>.json`).

## Install
Download `NetPulse.apk` from the latest Release. Grant Usage access, Location, Phone, Notifications.

## Sync setup
1. Create a **private** repo, e.g. `netpulse-data`.
2. Create a fine-grained token: only that repo, *Contents: read & write*.
3. Phone: Settings → Sync → repo + token → Sync now.
4. PC: `pip install psutil && python netpulse_pc.py setup && python netpulse_pc.py run`.
5. Web: open `web/index.html` locally, enter repo + token.

The APK is signed with the keystore in this repo (personal-use signing, so updates install over each other).
