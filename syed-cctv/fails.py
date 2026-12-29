"""Prints the tests that failed, with the reason and what they printed (used by the workflow after a red build)."""
import glob, xml.etree.ElementTree as E
for f in glob.glob("app/build/test-results/*/*.xml"):
    r = E.parse(f).getroot()
    bad = [c for c in r.iter("testcase") if c.find("failure") is not None]
    for c in bad: print("TEST", c.get("classname"), c.get("name"), "\n", (c.find("failure").text or "")[:1500])
    if bad: print((r.findtext("system-out") or "")[-2500:])
