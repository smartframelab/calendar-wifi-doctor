"""Check a local SmartFrameLab web build without copying its guide content."""
import json
import sys
from html.parser import HTMLParser
from pathlib import Path


class Lookup(HTMLParser):
    def __init__(self):
        super().__init__()
        self.options = {"model": [], "router": [], "market": []}
        self.select = None
        self.ids = set()
        self.router_tab = False

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        self.ids.add(attrs.get("id"))
        if tag == "button" and attrs.get("data-go") == "2" and "aria-pressed" in attrs:
            self.router_tab = True
        if tag == "select":
            self.select = attrs.get("id")
        if tag == "option" and self.select in self.options:
            self.options[self.select].append([attrs, ""])

    def handle_data(self, data):
        if self.select in self.options and self.options[self.select]:
            self.options[self.select][-1][1] += data

    def handle_endtag(self, tag):
        if tag == "select":
            self.select = None


if len(sys.argv) != 2:
    sys.exit("Usage: python3 scripts/check_web.py /path/to/web/dist")
root = Path(sys.argv[1])
catalog = json.loads((Path(__file__).resolve().parents[1] / "shared/catalog.json").read_text())
marker = (root / "wifi-check.txt").read_bytes()
if len(marker) >= 64 or marker.strip() != b"smartframelab-wifi-ok":
    sys.exit("Unexpected check file")
lookup = Lookup()
lookup.feed((root / "tools/wifi-compatibility/index.html").read_text())
if not lookup.router_tab or not {"context", "controls", "router", "market", "delivery-task"} <= lookup.ids:
    sys.exit("Missing lookup or router controls")
models = sorted((name.strip(), attrs["data-radio"]) for attrs, name in lookup.options["model"]
                if "data-radio" in attrs)
if models != sorted((d["name"], d["band"]) for d in catalog["devices"]):
    sys.exit("Model names or band labels differ")
routers = sorted(name.strip() for _, name in lookup.options["router"])
if routers != sorted(r["name"] for r in catalog["routers"]):
    sys.exit("Router names differ")
markets = {name.strip() for attrs, name in lookup.options["market"] if attrs.get("value") not in ("", "Global")}
regions = {attrs.get("data-country") for attrs, _ in lookup.options["router"]} - {"Global"}
if not markets or regions != markets:
    sys.exit("Regional filters differ from router options")
display = Lookup()
display.feed((root / "tools/display-check/index.html").read_text())
if not {"test", "requests", "clock", "transfer", "result", "clear"} <= display.ids:
    sys.exit("Missing display check controls")
print(f"Web build matches {len(models)} displays, {len(routers)-1} routers, {len(markets)} markets and the check file")
