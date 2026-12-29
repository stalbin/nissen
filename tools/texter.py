"""Skriver appens texter från texter.json: Androids values*/strings.xml och iPhones *.lproj/*.strings."""
import json
import pathlib
from xml.sax.saxutils import escape

ROT = pathlib.Path(__file__).resolve().parent.parent
texter = json.loads((ROT / "texter.json").read_text(encoding="utf-8"))
sprak = [k for k in texter if not k.startswith("_")]
nycklar = list(texter["en"])

for s in sprak:
    t = texter[s]
    saknas = [k for k in nycklar if k not in t]
    if saknas:
        raise SystemExit(f"{s} saknar {saknas}")

    # Android: engelska är grundspråket (values/), de andra får egna mappar
    mapp = ROT / "android/app/src/main/res" / ("values" if s == "en" else f"values-{s}")
    mapp.mkdir(parents=True, exist_ok=True)
    rader = ['<?xml version="1.0" encoding="utf-8"?>', "<!-- Skapad av tools/texter.py ur texter.json. Ändra inte här. -->", "<resources>"]
    for k in nycklar:
        if k == "location_reason":
            continue
        v = escape(t[k]).replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n").replace("%d", "%1$d").replace("%s", "%1$s")
        rader.append(f'    <string name="{k}">{v}</string>')
    rader.append("</resources>")
    (mapp / "strings.xml").write_text("\n".join(rader) + "\n", encoding="utf-8")

    # iPhone
    def strings(par):
        def q(v):
            # Swift-strängar formateras med %@; %s skulle ge skräptecken i stället för priset
            return v.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n").replace("%s", "%@")
        return "/* Skapad av tools/texter.py ur texter.json. Ändra inte här. */\n" + "".join(f'"{k}" = "{q(v)}";\n' for k, v in par)
    lp = ROT / "ios/Nissen" / f"{s}.lproj"
    lp.mkdir(parents=True, exist_ok=True)
    (lp / "Localizable.strings").write_text(strings([(k, t[k]) for k in nycklar if k != "location_reason"]), encoding="utf-8")
    (lp / "InfoPlist.strings").write_text(strings([
        ("CFBundleDisplayName", t["app_name"]),
        ("NSLocationWhenInUseUsageDescription", t["location_reason"]),
    ]), encoding="utf-8")

# Skissen (skiss/index.html) läser texterna som ett skript, så att den fungerar utan webbserver
(ROT / "skiss/texter.js").write_text("window.TEXTER = " + json.dumps({s: texter[s] for s in sprak}, ensure_ascii=False, indent=1) + ";\n", encoding="utf-8")

print("texter skrivna för", ", ".join(sprak))
