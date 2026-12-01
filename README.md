# Skill Boosts

Every temporary skill boost: what you have, can get or make, and what it gets you.

## What it does

Adds a sidebar panel that lists the temporary stat boosts in the game, one card per boost per skill:

- **Have**: the item is in your bank, inventory or worn. Potions show doses held. The bank is read when you open it and remembered per account, so it still counts after you close it.
- **Can make**: you hold every ingredient and meet the level. Potions accept an unfinished potion or a herb (clean, or grimy if you can clean it) plus a vial of water; pies need the raw pie.
- **Can get / Locked**: you do not hold it. It shows what is missing, or the level or quest requirement you have not met (for example Attack 60 to use a dragon pickaxe special).
- **What it gets you**: the boost applied to your level, such as `+5 Mining → 81`, any drawbacks at your level, and the notable unlocks between your level and the boosted one.

- **Can obtain**: you can get it without making it: a shop, a monster drop, a ground spawn or a random event, listed on the card. It is separate from Can make, so an item you could do either way shows under both filters. Items you already hold, or are locked out of, are not listed.

Filter by skill, by All / Have / Can make / Can obtain / Missing, or search by boost, item or skill name. The panel fits the 225px sidebar and uses real item icons.

![Skill Boosts panel](docs/images/panel.png)

*Screenshot pending: it needs a logged-in client, which the build environment does not have.*

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| Minigame-only boosts | off | Also list boosts that only work in Nightmare Zone, Chambers of Xeric, Tombs of Amascut or Soul Wars. |
| Share with other plugins | on | Answer other plugins' requests and broadcast what you have, can make or can get when your bank or inventory changes. |

## For other plugins: PluginMessage

Namespace `skill-boosts`. Payloads are plain maps, lists, strings and numbers. Send a message named `request` with a `type`; the reply is posted in the same namespace with the type as its name. An optional `requestId` in the request is copied into the reply.

```java
Map<String, Object> data = new HashMap<>();
data.put("type", "best-for");   // "boosts" | "available" | "best-for"
data.put("skill", "MINING");    // Skill constant name
data.put("level", 81);          // target level
eventBus.post(new PluginMessage("skill-boosts", "request", data));
```

**`boosts`**: every boost in the bundled data. `sourceRevision` (long), `boosts` (list). Each boost: `id`, `name`, `kind`, `where` (minigame or null), `items` (item names), `effects` and `drawbacks` (lists of `skill`, `base`, `percent`: the amount is `base + floor(realLevel * percent / 100)`), `requirements` (`levels`: list of `skill`, `level`; `quests`: `Quest` constant names).

**`available`**: also broadcast on its own whenever the result changes. `boosts` (list) of what this account has, can make or can get; locked boosts are left out. Each entry: `id`, `name`, `skill`, `status` (`HAVE`, `CAN_MAKE` or `CAN_GET`), `levelNow`, `amount`, `levelAfter`, `held` (doses or items), `makeable` (times it can be made), `where`.

**`best-for`**: needs `skill` and `level`. Replies with `skill`, `target`, `found` (boolean), `boost` (an `available`-style entry, or null) and `alternatives` (up to five more). Ranking: held first, then makeable, then obtainable, and within that the smallest boost that reaches the target.

## Data

All boost data is a bundled, versioned file, `src/main/resources/com/vinnyvangogh/skillboosts/boosts.json`. The plugin makes no network calls. The file records the wiki revision it was taken from. `scripts/update-boosts-data.py --check` reports drift against the live wiki and `--stamp` records a new revision after a manual review.

## Limitations

- Formulas, drawbacks and minigame tags come from the [wiki's Temporary skill boost page](https://oldschool.runescape.wiki/w/Temporary_skill_boost), revision 15374904. Random effects (spicy stew, kebabs), invisible boosts and boosts with no published formula are not listed.
- Recipes, unfinished-potion levels, equip requirements and the unlock lists are hand-curated, not taken from that revision, and only go one step back: a potion from its unfinished potion or herb plus vial, a pie from its raw pie. Divine potions, brews beyond the ones listed, and cocktails have no recipe.
- Can obtain sources (shops, drops, spawns, random events) come from each item's wiki page, read on 2026-11-30 through a page summariser, and list at most a few sources per item. Entries marked `"verified": false` in the data (Bandit's brew, Dwarven stout (m)) could not be confirmed from the page body, so they are kept in the file but never shown under Can obtain. Dragon felling axe, 3rd age felling axe and Saturated heart have no listed source: the Forestry Shop sells only the felling axe handle and the Phantom Muspah drops only the ancient essence, each used to make the item. Divine potions, Bastion, Battlemage, Armadyl and Forgotten brews, Botanical, Mushroom and Dragonfruit pies, Mature wizard's mind bomb, Chef's delight (m), Infernal and Crystal pickaxes, Infernal, Crystal and Crystal felling axes, Infernal and Crystal harpoons have no listed source (the pickaxes and axes appear in a master clue STASH unit, which is an item you bring to the clue, not a reward), so they never show under Can obtain. Drop rates are not checked: a source may be very rare.
- Items are matched by name, with the dose ignored. Item names were not checked against the game cache. A wrong name shows as a boost you never "have".
- Amounts use your real level, not your boosted one.
- Mixes count as the potion they mix. Barbarian Training for mixes is not checked.
- Skill capes show as Locked until the skill is 99.
- Sailing boosts are not included.

Building and setup: [SETUP.md](SETUP.md).

## License

BSD-2-Clause. See [LICENSE](LICENSE).
