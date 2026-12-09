#!/usr/bin/env python3
"""Dev-only helper for src/main/resources/com/vinnyvangogh/skillboosts/boosts.json.

The plugin never touches the wiki at runtime; the data file is bundled and
reviewed by hand. This script only helps a maintainer keep it honest:

  update-boosts-data.py --check   Compare the recorded wiki revision with the
                                  live one, and list every item name in the
                                  data file that no longer appears in any
                                  per-skill subpage of Temporary_skill_boost.
  update-boosts-data.py --stamp   After you have reviewed the drift and edited
                                  boosts.json, record the live revision and
                                  timestamp in its "source" block. Put the
                                  printed revision in the commit message.

It does not parse formulas out of wikitext: the table templates are too
irregular to trust, so formulas are edited by hand from the wiki and then
covered by BoostMathTest.
"""
import json
import re
import sys
import urllib.parse
import urllib.request

PAGE = "Temporary_skill_boost"
API = "https://oldschool.runescape.wiki/api.php"
RAW = "https://oldschool.runescape.wiki/w/%s?action=raw"
DATA = "src/main/resources/com/vinnyvangogh/skillboosts/boosts.json"
SUBPAGES = [
    "Agility", "Attack", "Construction", "Cooking", "Crafting", "Defence", "Farming",
    "Firemaking", "Fishing", "Fletching", "Herblore", "Hitpoints", "Hunter", "Magic",
    "Mining", "Prayer", "Ranged", "Runecraft", "Sailing", "Slayer", "Smithing",
    "Strength", "Thieving", "Woodcutting",
]
HEADERS = {"User-Agent": "skill-boosts-plugin data check (dev script)"}


def get(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers=HEADERS), timeout=30) as r:
        return r.read().decode("utf-8")


def live_revision():
    query = urllib.parse.urlencode({
        "action": "query", "prop": "revisions", "titles": PAGE,
        "rvprop": "ids|timestamp", "format": "json",
    })
    pages = json.loads(get(API + "?" + query))["query"]["pages"]
    rev = next(iter(pages.values()))["revisions"][0]
    return rev["revid"], rev["timestamp"]


def item_names(data):
    names = set()
    for boost in data["boosts"]:
        for item in boost["items"]:
            names.add(re.sub(r"\(\d+\)$", "", item).strip())
    return sorted(names)


def check(data):
    revid, stamp = live_revision()
    recorded = data["source"]["revision"]
    print("recorded revision: %s" % recorded)
    print("live revision:     %s (%s)" % (revid, stamp))
    print("data file is %s" % ("current" if revid == recorded else "BEHIND the wiki: review the subpages"))
    text = ""
    for sub in SUBPAGES:
        try:
            text += get(RAW % urllib.parse.quote("%s/%s" % (PAGE, sub))).lower()
        except Exception as e:  # a missing subpage is worth seeing, not fatal
            print("could not read subpage %s: %s" % (sub, e))
    missing = [n for n in item_names(data) if n.lower() not in text]
    if missing:
        print("\nitem names in boosts.json not found in any subpage wikitext (renamed, removed, or a template alias):")
        for n in missing:
            print("  " + n)
    else:
        print("\nevery item name in boosts.json appears in the subpage wikitext")


def stamp(path):
    revid, stamp_ = live_revision()
    with open(path, encoding="utf-8") as f:
        text = f.read()
    text = re.sub(r'("revision":\s*)\d+', r"\g<1>%d" % revid, text, count=1)
    text = re.sub(r'("timestamp":\s*")[^"]*(")', r"\g<1>%s\g<2>" % stamp_, text, count=1)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    print("stamped revision %s (%s). Put it in the commit message." % (revid, stamp_))


def main():
    if len(sys.argv) != 2 or sys.argv[1] not in ("--check", "--stamp"):
        print(__doc__)
        return 2
    with open(DATA, encoding="utf-8") as f:
        data = json.load(f)
    if sys.argv[1] == "--check":
        check(data)
    else:
        stamp(DATA)
    return 0


if __name__ == "__main__":
    sys.exit(main())
