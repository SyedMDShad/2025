#!/usr/bin/env python3
"""Daily NESCO prepaid balance snapshot.

For each meter: open the public panel, submit the consumer number, read the balance and
recharge history, and store L = (total energy credited so far) - (balance) under the
balance's own date. The Android app reads these files, so every phone shows the same history.
"""
import datetime
import json
import pathlib
import re
import sys

import requests
from bs4 import BeautifulSoup

URL = "https://customer.nesco.gov.bd/pre/panel"
METERS = {"21004406": "32021047176", "21902119": "32021058659"}
OUT = pathlib.Path(__file__).resolve().parents[2] / "nesco-data"
UA = ("Mozilla/5.0 (Linux; Android 14; SM-S928B) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")


def num(s):
    try:
        return float(s.replace(",", "").strip())
    except ValueError:
        return 0.0


def fetch(cust):
    s = requests.Session()
    s.headers.update({"User-Agent": UA, "Accept-Language": "bn,en;q=0.8"})
    r = s.get(URL, timeout=45)
    r.raise_for_status()
    tok_el = BeautifulSoup(r.text, "html.parser").find("input", {"name": "_token"})
    if tok_el is None:
        raise RuntimeError("no _token on the form page")
    r2 = s.post(
        URL,
        data={"_token": tok_el["value"], "cust_no": cust, "submit": "রিচার্জ হিস্ট্রি"},
        headers={"Referer": URL, "Origin": "https://customer.nesco.gov.bd"},
        timeout=45,
    )
    r2.raise_for_status()
    soup = BeautifulSoup(r2.text, "html.parser")
    text = soup.get_text(" ")

    node = soup.find(string=re.compile("অবশিষ্ট ব্যালেন্স"))
    if node is None:
        raise RuntimeError("balance label not found (blocked or layout changed?)")
    inp = node.find_next("input")
    bal_txt = (inp.get("value") or "").strip() if inp else ""
    m = re.search(r"(\d{1,2} [A-Za-z]+ \d{4} \d{1,2}:\d{2}:\d{2} [AP]M)", text)
    as_of = m.group(1) if m else ""

    credit = 0.0
    for tr in soup.select("table tbody tr"):
        tds = [td.get_text(strip=True) for td in tr.find_all("td")]
        if len(tds) >= 14:
            credit += num(tds[9])
    return bal_txt, as_of, credit


def main():
    OUT.mkdir(exist_ok=True)
    failed = False
    for cust, meter in METERS.items():
        try:
            bal_txt, as_of, credit = fetch(cust)
        except Exception as e:  # noqa: BLE001
            print(f"{cust}: FAILED {e}")
            failed = True
            continue
        print(f"{cust}: balance={bal_txt!r} asOf={as_of!r} credit={credit}")
        if not bal_txt or not as_of:
            print(f"{cust}: no balance/time yet, skipping")
            continue
        key = datetime.datetime.strptime(as_of, "%d %B %Y %I:%M:%S %p").date().isoformat()
        bal = num(bal_txt)
        f = OUT / f"{cust}.json"
        data = json.loads(f.read_text(encoding="utf-8")) if f.exists() else {}
        data.setdefault("cust", cust)
        data.setdefault("meterNo", meter)
        data.setdefault("snapshots", {})
        data.setdefault("balances", {})
        data["snapshots"][key] = round(credit - bal, 2)
        data["balances"][key] = bal
        f.write_text(json.dumps(data, indent=1, sort_keys=True) + "\n", encoding="utf-8")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
