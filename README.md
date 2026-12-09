# Skill Boosts

Every temporary skill boost: what you have, can get or make, and what it gets you.

## What it does

Adds a sidebar panel that lists the temporary stat boosts in the game across all 24 skills, one card per boost per skill:

- **Have**: the item is in your bank, inventory or worn. Potions show doses held. The bank is read when you open it and remembered per account, so it still counts after you close it.
- **Can make**: you hold every ingredient and meet the level. Potions accept an unfinished potion or a herb (clean, or grimy if you can clean it) plus a vial of water; pies need the raw pie.
- **Can get / Locked**: you do not hold it. It shows what is missing, or the level or quest requirement you have not met (for example Attack 60 to use a dragon pickaxe special).
- **What it gets you**: the boost applied to your level, such as `+5 Mining (to 81)`, any drawbacks at your level, and the notable unlocks between your level and the boosted one.
- **Can obtain**: you can get it without making it: a shop, a monster drop, a ground spawn or a random event, listed on the card. It is separate from Can make, so an item you could do either way shows under both filters. Items you already hold, or are locked out of, are not listed.
- **Acquisition details**: every card includes expandable `[+] Details` (and a tooltip) listing what it takes to **Make**, what it **Requires**, **Where** to get it, and **How** to get it.

Filter by skill, by All / Have / Can make / Can obtain / Missing, by minimum boost needed (pick or type e.g. `+3` to list every boost that reaches at least `+3` at your current level, sorted smallest first), or search by boost, item, skill or `+N`. The panel fits the 225px sidebar, renders plain ASCII in the RuneLite font, and uses real item icons.

![Skill Boosts panel](docs/images/panel.png)

## Settings

| Setting | Default | What it does |
| --- | --- | --- |
| Minigame-only boosts | off | Also list boosts that only work in Nightmare Zone, Chambers of Xeric, Tombs of Amascut, Theatre of Blood, Soul Wars, Castle Wars, Neypotzli or Temple Trekking. |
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

**`best-for`**: needs `skill` and `level`. Replies with `skill`, `target`, `found` (boolean), `boost` (an `available`-style entry, or null) and `alternatives` (up to five more). Ranking: held first, then makeable, then obtainable, deterministic over random, and within that the smallest boost that reaches the target.

## Data

All boost data is a bundled, versioned file, `src/main/resources/com/vinnyvangogh/skillboosts/boosts.json` (schema 2). The plugin makes no network calls. The file records the wiki revision (`15428644`) and per-skill subpage revisions it was taken from. See [docs/boost-coverage.md](docs/boost-coverage.md) for the per-skill coverage table and every excluded wiki boost with its reason. `scripts/update-boosts-data.py --check` reports drift against the live wiki and `--stamp` records a new revision after a manual review.

## Limitations

- Formulas, drawbacks, acquisition details and minigame tags come from the [wiki's Temporary skill boost page](https://oldschool.runescape.wiki/w/Temporary_skill_boost) (revision 15428644) and all 24 per-skill subpages. Boosts with no published formula (such as Smouldering heart), damage-dependent specials (Ancient mace, Eldritch nightmare staff), gear-count altars and non-item area/stance/prayer modifiers are left out and listed in [docs/boost-coverage.md](docs/boost-coverage.md).
- Craftability recipes only go one step back: a potion from its unfinished potion or herb plus vial, a pie from its raw pie. Full steps for every boost are shown in the card's `Make` / `How` details.
- Items are matched by name, with dose suffix and diacritics normalised.
- Amounts use your real level, not your boosted one.
- Mixes count as the potion or butterfly they mix. Barbarian Training for mixes is not checked.
- Skill capes show as Locked until the skill is 99.

Building and setup: [SETUP.md](SETUP.md).

## License

BSD-2-Clause. See [LICENSE](LICENSE).
