"""Fails if en.properties and ro.properties don't have the same keys. Run: python check_i18n.py"""
import pathlib, sys

base = pathlib.Path(__file__).parent / "public" / "assets" / "i18n"

def keys(lang):
    out = set()
    for raw in (base / f"{lang}.properties").read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line[0] in "#!" or "=" not in line:
            continue
        out.add(line.split("=", 1)[0].strip())
    return out

en, ro = keys("en"), keys("ro")
for name, missing in (("missing in ro", sorted(en - ro)), ("missing in en", sorted(ro - en))):
    if missing:
        print(f"{name}: {missing}")
sys.exit(1 if en != ro else 0)
