# SkysongStats owner's manual

This manual explains how every part of SkysongStats works on `master` after the stats, skills, messages and proficiencies refactors. It is written for the server owner: what each file and setting does, what each command and permission does, and how to make the usual changes yourself.

When this manual and the code disagree, the code wins. The last section, [Where things live in the code](#where-things-live-in-the-code), tells you which file to open for each part.

## Contents

1. [What the plugin does](#what-the-plugin-does)
2. [Requirements and installing](#requirements-and-installing)
3. [The plugin folder and reloading](#the-plugin-folder-and-reloading)
4. [config.yml](#configyml)
5. [stats.yml](#statsyml)
6. [Formulas](#formulas)
7. [skills.yml](#skillsyml)
8. [proficiencies.yml](#proficienciesyml)
9. [conditions.yml and injuries.yml](#conditionsyml-and-injuriesyml)
10. [ancestries.yml](#ancestriesyml)
11. [messages.yml](#messagesyml)
12. [Profiles and characters](#profiles-and-characters)
13. [The /setup flow](#the-setup-flow)
14. [Commands](#commands)
15. [Permissions and LuckPerms nodes](#permissions-and-luckperms-nodes)
16. [Placeholders](#placeholders)
17. [The API for other plugins](#the-api-for-other-plugins)
18. [Events for other plugins](#events-for-other-plugins)
19. [The database](#the-database)
20. [Skysong Special Items compatibility](#skysong-special-items-compatibility)
21. [How to make common changes](#how-to-make-common-changes)
22. [Things to know (quirks and leftovers)](#things-to-know-quirks-and-leftovers)
23. [Where things live in the code](#where-things-live-in-the-code)

---

## What the plugin does

SkysongStats keeps a roleplay character sheet for every player. A player can have several **profiles** (characters), and each profile has its own:

- **Stats**, from `stats.yml`: plain values such as Strength, **bars** such as HP that have a current value and a max, and a **height** that sets how big the player is in game.
- **Modifiers** on stats or on bar maximums, added with `/modifier`.
- **Skills**, from `skills.yml`: XP per skill, which gives a level and LuckPerms nodes.
- **Proficiencies**, from `proficiencies.yml`: each proficiency belongs to a skill and has a tier (Untrained, Proficient, Adept, Master), trained with points.
- **Character sheet** text: name, age, gender, pronouns, ancestry, description.
- **Character downtime**, plus one **global downtime** per player.

New profiles go through `/setup` once: picking an ancestry, then point-buy for stats, then picking skills, then picking proficiencies.

Everything the plugin shows to players comes from `messages.yml`, so the whole plugin can be reworded or translated without touching code.

---

## Requirements and installing

| Needs | Why |
|---|---|
| Paper 1.21 | The plugin is built against the Paper API. The exact version is `paper-api` in `build.gradle`, and the oldest server version it declares is `api-version` in `plugin.yml`. |
| **MySQL** | Required. Every character is stored there. If the database can't be reached at startup, the plugin logs one error saying what to check and **disables itself**. There is no in-memory fallback. |
| **LuckPerms** | Hard dependency (`depend:` in `plugin.yml`). Skill level and proficiency tier nodes are written into LuckPerms. |
| PlaceholderAPI | Optional. When it is present, the `%skysongstats_...%` placeholders are registered, and the sheets fill in other plugins' placeholders (see [Sheet layouts](#sheet-layouts)). |
| **Skysong_Items** | Hard dependency (`depend:` in `plugin.yml`). When its items are in a player's inventory, their item tags (Arcrot, Fictis) add to stats, read through the SkysongItems API. See [compatibility](#skysong-special-items-compatibility). |

Paper downloads HikariCP (the database connection pool) by itself on the first start, through `libraries:` in `plugin.yml`.

**Building:** run `./gradlew build` in the repository. The jar is `build/libs/SkysongStats-<version>.jar` (the version is in `build.gradle`). `./gradlew build test` also runs the unit tests. The build downloads the SkysongItems API from JitPack (`skysongItemsApi` in `build.gradle`: `com.github.Ghiojo:Skysong-Special-Items:<tag>`, currently `1.0.1`). After changing that tag, build once with `./gradlew build --refresh-dependencies`.

**First start:** the plugin writes its default `config.yml`, `stats.yml`, `skills.yml`, `proficiencies.yml`, `conditions.yml`, `injuries.yml`, `ancestries.yml` and `messages.yml` into `plugins/SkysongStats/`. Fill in the `database:` section of `config.yml` and restart.

---

## The plugin folder and reloading

| File | What it holds | `/ssreload` |
|---|---|---|
| `config.yml` | Database connection, downtime limits | Downtime: yes. `database:`: **no, restart only** |
| `stats.yml` | Every stat, its limits, its commands, its /setup button | Yes |
| `skills.yml` | Skill levels, skills, the /skills book, /setup skill picks | Yes |
| `proficiencies.yml` | Tiers, costs, proficiencies, /setup proficiency picks | Yes |
| `conditions.yml` | Conditions (bleeding, weakened...) and their effects | Yes |
| `injuries.yml` | Injury severities, injuries and their effects | Yes |
| `ancestries.yml` | Ancestries and the stats they adjust | Yes |
| `messages.yml` | Every player-facing text | Yes |

### What `/ssreload` does

`/ssreload` re-reads every file above in this order: `config.yml` (downtime limits only), `messages.yml`, `stats.yml`, `ancestries.yml`, `skills.yml`, `proficiencies.yml`, `conditions.yml`, `injuries.yml`.

- **A file with mistakes is not applied.** The plugin keeps using the version it already had, tells whoever ran the command `<file> has mistakes and was not reloaded`, and prints the full list of mistakes to the console. Fix them and run `/ssreload` again.
- **At startup, a file with mistakes disables the plugin**, with the list of mistakes in the console. Fix it and restart.
- After a successful reload:
  - New stats, skills and proficiencies are saved for every character at their starting value.
  - Bars that are now above their max are brought down to it (unless they have `can-exceed-max: true`).
  - Stat command names (`/heal`, `/hurt`...) and the generated permissions are swapped for the new file's.
  - Everyone online gets their skill level and proficiency tier nodes recalculated for the new files.
- Things removed from a file are **not deleted from the database**: their saved values stay, unused. If you add them back, the old values come back too.
- `proficiencies.yml` is checked against the skills now loaded. If `skills.yml` failed to reload, proficiencies are checked against the old skills.
- `ancestries.yml` is checked against the stats now loaded. Reloading it never changes characters that already have an ancestry.
- `conditions.yml` and `injuries.yml` are checked against the stats now loaded, and `injuries.yml` against the conditions now loaded, in the same way.

### Missing messages are added for you

When an update adds new messages, they are written into your `messages.yml` with their default text and comments on the next start or `/ssreload`. Texts you changed are never touched. (The other files are not merged like this: a file you already have is read as it is.)

---

## config.yml

```yaml
database:
  host: "localhost"
  port: "3306"
  user: "root"
  password: ""
  database_name: "skysong_titles"

downtime:
  character-max: 3
  global-start: 3
  global-recovery: 3
  global-max: 9

import:
  chattweaks-folder: "plugins/SkysongChatTweaks"
```

### `database:`

The MySQL connection. Read **only when the server starts**; `/ssreload` ignores it. A wrong value means the plugin disables itself at startup with an error naming the host, port, database and user it tried (the password is never logged).

### `downtime:`

| Key | Meaning |
|---|---|
| `character-max` | New profiles start with this much character downtime. `/downtime resetall` sets every profile to it. `/downtime add ... <profile>` stops at it. |
| `global-start` | New players start with this much global downtime. |
| `global-recovery` | `/downtime resetall` adds this to every player's global downtime. |
| `global-max` | `/downtime add ... global` and `resetall` never take global downtime above this. A player already above it keeps their value. |

A missing or negative value falls back to the default shown above. Removing downtime always stops at 0. See [downtime commands](#downtime-downtime-alias-dt).

### `import:`

`chattweaks-folder` is where [`/ssimport chattweaks`](#importing-from-skysongchattweaks) looks for SkysongChatTweaks' `config.yml`. A relative path starts at the server folder; an absolute path works too, for importing from a copy. It is read again on every import.

### `base_stats:` (unused)

The default `config.yml` still contains a `base_stats:` section. **Nothing reads it any more.** Starting stat values come from `baseline` in `stats.yml`. You can delete the section.

---

## stats.yml

`stats.yml` defines every stat. Nothing about stats is hard-coded: the default file reproduces the old Skysong stats (Str, Dex, Con, Foc, Spd, HP, Temp HP, AC, Potion Sickness, Arcrot, Fictis), and you can change, remove or add any of them.

```yaml
setup:
  points: 7
  negative-points: 3

stats:
  str:
    name: "Strength"
    ...
```

### `setup:` (the /setup point-buy)

| Key | Meaning |
|---|---|
| `points` | Points a new character spends on the /setup stat screen. |
| `negative-points` | How many points a player may take *below* a stat's baseline in total. |

Rules of the point screen (point for point):

- Raising a stat by 1 costs 1 point.
- Lowering a stat below its baseline gives 1 point back and uses 1 negative point. Raising it back towards the baseline returns that negative point.
- A stat moves between `baseline + setup.min` and `baseline + setup.max`.
- The player can only confirm when **every point is spent**, and not with exactly one negative point left (a rule kept from the old screen).

### Stat fields

Each key under `stats:` is a stat. The key is its **id**: lowercase letters, digits, `_` and `-`. The id is what formulas, placeholders, messages and permissions use. Ids that start with `max_` are reserved (bar `hp` gives `max_hp`).

| Field | For | Meaning |
|---|---|---|
| `name` | all | Display name. |
| `color` | all | MiniMessage colour, e.g. `"<red>"` or `"<#ff8800>"`. Used on the /setup button. |
| `aliases` | all | Other names commands accept: `/stats set strength 2` works for `str`. Lowercase, no `max_` prefix, unique. |
| `short-name` | all | A short name such as `"STR"`, for messages (`{short}`) and placeholders (`%skysongstats_str_short%`). Commands also accept it, ignoring case (`/stats set thp 3`), so it can't be another stat's id, alias or short name; it may repeat its own (`HP` for `hp`). One with a space or starting with `max_` is only display text. Left out, the short name is the `name`, and commands don't take it. The default file gives every stat one (STR, DEX, CON, FOC, SPD, HP, THP, AC, PS, ARC, FIC, HGT). |
| `baseline` | all | The value a new character starts at (default 0). For value stats, /setup moves around it. |
| `type` | all | `value` (default) or `bar`. |
| `min` | all | Lowest total the stat can have. Bars default to 0; value stats have no floor unless you set one. |
| `max` | bars | A number or a [formula](#formulas), e.g. `"60 + {con} * 10"`. Required for bars. |
| `start` | bars | `max` (starts full) or a number (the current value of a new character). |
| `shield` | bars | Another stat that absorbs `damage` first. HP's shield is `temphp`. |
| `can-exceed-max` | bars | `true` lets the current value go above the max. Default `false`: changes stop at the max. |
| `item-tags` | all | Skysong item tags that add to the current value. See [compatibility](#skysong-special-items-compatibility). |
| `commands` | all | Extra command names for this stat's actions (see below). |
| `permission-default` | all | Who can use this stat's actions without being given the node: `op` (default), `true` (everyone), `false` (nobody), `not op`. |
| `setup` | value stats | Puts the stat on the /setup point screen (see below). Bars can't be on it. |
| `scale` | value stats | Makes the stat a **height** that sets the player's Minecraft scale (see [below](#scale-height-and-the-players-size)). Only one stat can have it. |

### Value stats and bars

- A **value** stat has one number: its **base** (saved), plus modifiers, plus item counts. That sum is its **total**, which is what players, formulas and placeholders see.
- A **bar** has a **current value** (base + modifiers on the bar + item counts) and a **max** (its formula, plus modifiers on `max_<id>`).

### Actions: set, add, reduce, damage

Every stat has these actions, used through `/stats <action> <stat> <amount> [player]` or a command name from `commands:`:

| Action | What it does |
|---|---|
| `set` | Sets the stat's base to the amount. The only action that accepts a negative amount (`/stats set str -2`). |
| `add` | Base + amount. |
| `reduce` | Base − amount. |
| `damage` | Only for bars with a `shield`. The shield loses as much as it has (down to 0), the rest comes off the bar. With 5 Temp HP, 8 damage leaves Temp HP at 0 and takes 3 HP. |

After any action the total is kept within `min` and, for bars without `can-exceed-max`, within the max. When a stat a max depends on goes down (for example Con), bars above their new max are brought down to it.

### `commands:` (command aliases per stat)

```yaml
  hp:
    commands:
      add: [heal, addhp]
      reduce: [reducehp, rhp]
      damage: [hurt, takedamage]
```

Each name becomes a real command: `/heal <amount> [player]` runs `/stats add hp <amount> [player]`. These names are registered when the plugin starts and swapped on `/ssreload`, so you never need to edit `plugin.yml` for them.

The default file names HP damage `/hurt` and `/takedamage`, which leaves `/damage` free for other plugins' damage rolls. A server that already has a `stats.yml` keeps its own names: to switch, change `damage: [damage, dhp]` to `damage: [hurt, takedamage]` under `hp` and run `/ssreload`.

- A name can't be one of the plugin's own commands (`stats`, `sstats`, `statsreload`, `ssreload`, `skills`, `setup`, `modifier`, `profile`, `char`, `schar`, `downtime`, `dt`, `proficiency`) or be used by two stats.
- If another plugin already owns the name, the console warns you, and the command only works as `/skysongstats:<name>`.
- `damage` names are only allowed on bars with a `shield`.

### `setup:` (a stat on the /setup point screen)

```yaml
    setup:
      icon: IRON_SWORD        # a Material, or model:<namespace:id> for an item model
      slot: 9                 # 0-26, the screen is 3 rows
      min: -3                 # how far below the baseline it can go (0 or less)
      max: 4                  # how far above the baseline it can go (0 or more)
      lore:
        - "<gray>Determines your character's Physical Strength"
```

Slots 4 (the header) and 22 (the confirm button) are taken. Two stats can't share a slot. Empty slots on the top and bottom rows get a border.

### `scale:` (height and the player's size)

```yaml
  height:
    name: "Height"
    baseline: 180          # centimetres: new characters are 1.80 m
    permission-default: true
    commands:
      set: [height]
    scale:
      normal: 180          # the height (cm) that is Minecraft scale 1
      min: 80              # shortest height commands accept (0.80 m)
      max: 360             # tallest height commands accept (3.60 m)
```

A stat with a `scale:` block is a height, kept in **centimetres** (stats are whole numbers, and 1 cm is two decimals of a metre).

- **The scale is linear.** Scale = height ÷ `normal`. A scale-1 player is 1.8 blocks tall, so with `normal: 180` one metre is one block: 3 m is exactly 3 blocks, 3.60 m is scale 2 and 0.80 m is scale 0.44.
- **Input.** Commands for this stat (`/height`, `/stats set height ...`, and `add`/`reduce` too) read metres (`2`, `1.8`, `1.75`, `1,75`, `1.75m`) or feet and inches (`5'10"`, `5'10''`, `5'10`, `6'`). Any apostrophe or quote mark works (`’ ‘ ′ ” “ ″`...), so heights copied from a phone or a chat still work. Inches go from 0 to 11, and feet are rounded to the nearest centimetre. `5' 10"` with a space can't work, because the space makes `10"` look like a player name; the player is told to remove the space.
- **Limits.** A height below `min` or above `max` is refused, and the player is told how tall or short a character can be (`stats.errors.too-tall` / `too-short`). The API and the plugin itself keep heights within the limits too.
- **Modifiers** on the height are in centimetres (`/modifier add height 10` is 10 cm taller). The scale follows the total (base + modifiers), but never goes past `min` or `max`.
- **When the size changes:** straight away when the height or a modifier on it changes, when a player joins or switches profile, and on `/ssreload` (so a new `normal`, `min` or `max` applies at once). The size is a modifier called `skysongstats:height` on the scale attribute, which *multiplies* whatever scale the player already has, so `/attribute` and other plugins still stack with it. It isn't saved in the player's data: it leaves with the plugin and is put back when they join.
- Rules the file is checked for: only one stat has `scale:`, it isn't a bar, `normal` and `min` are above 0, `min` ≤ `max`, `min`/`normal` and `max`/`normal` stay within Minecraft's scale limits (0.0625 to 16), and the `baseline` is between `min` and `max`.
- Remove the `scale:` block and the stat becomes a plain number again; everyone goes back to their normal size after `/ssreload`.

### What the default file sets up

| Stat | Type | Notes |
|---|---|---|
| `str`, `dex`, `con`, `foc` | value | Baseline 0, −3 to +4 in /setup. |
| `spd` | value | Baseline 6, −3 to +4 in /setup. |
| `hp` | bar | Max `60 + {con} * 10`, starts full, shield `temphp`. `/heal`, `/addhp`, `/reducehp`, `/rhp`, `/hurt`, `/takedamage`. |
| `temphp` | value | Min 0. `/temphp`. |
| `ac` | value | Min 0. `/ac`. |
| `potion` | bar | Max `9 + {con}`, starts at 0, can exceed max. `/potionsickness`. Everyone may use it (`permission-default: true`). |
| `arcrot` | bar | Max `35 + {foc} * 2`, starts at 0, can exceed max. Counts `arcrot` items and `charged_arcrot` items that have charges. |
| `fictis` | bar | Max `10 + {foc}`, starts at 0, can exceed max. Counts `fictis` items. |
| `height` | value (height) | Baseline 180 cm, `scale:` 180 normal, 80 to 360. `/height <height> [player]`. Everyone may set their own (`permission-default: true`); someone else's needs `skysongstats.stat.height.set.other` (op). Shown on the character sheet, hidden from `/stats`. |

### Modifiers

`/modifier add <stat|max_<bar>> <amount> [player]` adds a modifier. A modifier on a stat adds to its total; a modifier on `max_hp` adds to HP's max. Modifiers are saved per profile and listed with `/modifier view`. Removing one (`/modifier del <number>`) uses the number `view` shows.

Injuries and conditions add their [`effects: modifiers:`](#effects) the same way, as long as the character has them. These are worked out live, never saved: removing the injury removes them, and changing `effects:` then `/ssreload` changes everyone who has it. They show on the first page of `/modifier view`, below the saved ones, with the injury or condition they come from (`modifier.view.effect-line`), and can't be deleted there. The after-modifier placeholders (`%skysongstats_<id>%`, `%skysongstats_max_<bar>%`) include them; the `_base` ones don't. When an effect lowers a bar's max below its current value, the bar comes down to the new max; taking the effect away doesn't refill it.

---

## Formulas

Bar maximums are formulas. They can use:

- numbers (`60`, `2.5`)
- stats in braces: `{con}` is Con's **total** (base + modifiers + items)
- another bar's max: `{max_hp}`
- `+ - * /`, a leading minus, and parentheses, with normal precedence

The result is **rounded down** at the end only: `{foc} / 2 * 3` with Foc 3 is 4.5, so 4. Stat names in braces ignore case (`{Con}` = `{con}`). There is no scripting: a formula can only do arithmetic on stats.

When loading, the plugin rejects a formula that names a stat that doesn't exist, uses `{max_x}` for a stat that isn't a bar, or goes in a circle (`max_a` reads `max_b` which reads `max_a`).

Examples:

```yaml
max: 100                         # a fixed max
max: "60 + {con} * 10"           # 60, plus 10 per point of Con
max: "({con} + {str}) * 5"
max: "{max_hp} / 2"              # half of HP's max
```

---

## skills.yml

```yaml
levels:
  unskilled:  {name: "Unskilled",  color: "<dark_gray>", xp: 0}
  novice:     {name: "Novice",     color: "<#6cda33>",   xp: 16}
  competent:  {name: "Competent",  color: "<blue>",      xp: 40}
  journeyman: {name: "Journeyman", color: "<#cc6ce9>",   xp: 80}
  expert:     {name: "Expert",     color: "<gold>",      xp: 128}

setup:
  picks: 2
  picked-level: novice

book:
  gathering:
    title: "<green>Gathering Skills:</green>"
    skills: [animalhandling, farming, forestry, mining, mistgathering, woodprocessing]
  ...

skills:
  animalhandling:
    name: "Animal Handling"
    color: "<#45c2ea>"
    aliases: [ah]
    setup:
      icon: BONE
      slot: 10
      lore: [...]
```

### `levels:`

Shared by every skill, lowest first. A skill is at the highest level whose `xp` it has reached. The first level must start at 0, and each level needs more XP than the one before.

Every level **except the first** gives a LuckPerms node `skysongstats.skill.<skill>.<level>`, and a character has the nodes of its level and every level below. A Competent Mining character has `skysongstats.skill.mining.novice` and `skysongstats.skill.mining.competent`.

### `setup:`

| Key | Meaning |
|---|---|
| `picks` | How many skills a player picks on the /setup skill screen. Must be no more than the number of skills that have a `setup:` section. |
| `picked-level` | A level id. Each picked skill gets that level's XP. |

### `book:`

The pages of the `/skills` book, in order. Each page has a `title` and the skill ids on it. A skill on no page is shown on an extra last page (title `skills.view.other-title` in messages.yml). A skill can't be on two pages.

### Skill fields

The key is the skill's **id** (lowercase letters, digits, `_`, `-`), used in LuckPerms nodes, placeholders and `proficiencies.yml`.

| Field | Meaning |
|---|---|
| `name`, `color` | Display name and MiniMessage colour. |
| `short-name` | The name in the /skills book (default: `name`). T&E uses this. |
| `aliases` | Other names `/skills addxp` and `setxp` and the proficiency training command accept. No spaces; `t&e` is fine. |
| `baseline` | XP a new character starts with (default 0). |
| `setup` | Puts the skill on the /setup skill screen: `icon`, `slot` (9-44), `lore`, and an optional `color` just for the screen. |

---

## proficiencies.yml

Proficiencies are trained abilities (Light Armor, Bows, Medicine...). Each belongs to a skill. Every character has every proficiency, at a tier.

```yaml
tiers:
  untrained:  {name: "Untrained",  color: "<dark_gray>"}
  proficient: {name: "Proficient", color: "<green>"}
  adept:      {name: "Adept",      color: "<blue>",  extra: 2}
  master:     {name: "Master",     color: "<gold>",  extra: 2}

cost: 4

setup:
  trained: []
  picks: {}
  skill-picks:
    martial: 1
    economical: 1
    medical: 1
    entertainment: 1

proficiencies:
  light_armor: {name: "Light Armor", color: "<#e18048>", skill: martial}
  ...
```

### `tiers:` and `cost:`

Lowest first; at least two. Every proficiency starts at the first tier, which is free.

- The second tier costs `cost` points (4).
- Every later tier costs the tier before it plus its `extra`: Adept 4 + 2 = 6, Master 6 + 2 = 8.
- Only the third tier onwards may have `extra`.

Every tier **except the first** gives a LuckPerms node `skysongstats.proficiency.<proficiency>.<tier>`, and a character has the nodes of its tier and every tier below. An Adept in Bows has `skysongstats.proficiency.bows.proficient` and `skysongstats.proficiency.bows.adept`.

### How training works

1. A player picks **one** proficiency to train: their **focus** (`/proficiency focus bows`). Any proficiency that isn't at the top tier can be the focus.
2. A training business runs the training command, which gives points **for one skill and up to a maximum tier**:
   `/proficiency points add <player> <amount> <skill> <max-tier>`
3. The points go to the focus **only if** the focus belongs to that skill **and** is below the maximum tier. Otherwise nothing is added, and both the sender and the player are told why (no focus, wrong skill, or already at the trainer's max).
4. When the points reach the next tier's cost, the focus goes up **one** tier and its points go back to 0. Leftover points are lost.
5. When the focus reaches the top tier (Master), it is cleared and the player is told to pick a new one.
6. Switching focus while the current focus has points asks first. The player clicks **[Yes]** (or runs `/proficiency focus confirm`) within a minute, and the old points are lost. The question is also forgotten when the player logs out, and a confirm from another profile than the one that asked does nothing.

So a trainer who is Adept themselves would run, for example, `/proficiency points add Steve 2 martial adept`: Steve's Martial focus gains 2 points if it is Untrained or Proficient.

### `setup:` (the /setup proficiency screen)

| Key | Meaning |
|---|---|
| `trained` | Proficiency ids every new character starts Proficient in. They show on the screen as "Already trained" and can't be picked. |
| `picks` | Free picks per skill id for every new character, e.g. `{martial: 1}`. |
| `skill-picks` | Extra picks per skill id when the player picked that skill on the /setup skill screen. Default: 1 for Martial, Economical, Medical and Entertainment. |

A pick raises one proficiency to the second tier (Proficient), **never higher**, and only spends picks of that proficiency's own skill. The screen shows the trained proficiencies plus every proficiency of each skill the player has picks for, at most 36. If nothing is trained and the player has no picks, the screen is skipped.

### Proficiency fields

The key is the proficiency's **id** (lowercase letters, digits, `_`, `-`). It can't be one of `/proficiency`'s words: `view`, `focus`, `points`, `tier`, `confirm`.

| Field | Meaning |
|---|---|
| `name`, `color` | Display name and MiniMessage colour. |
| `skill` | **Required.** The id of the `skills.yml` skill it belongs to. Training adds points by skill. |
| `aliases` | Other names the commands accept. No spaces, not a `/proficiency` word, unique. |
| `cost` | The second tier's cost for this proficiency only. Later tiers add the extras on top. |
| `icon` | How it shows on the /setup screen: a Material or `model:<namespace:id>`. A book when left out. |
| `lore` | Lines under its name on the /setup screen. |

### The default list

| Skill | Proficiencies |
|---|---|
| Martial | Unarmored, Light Armor, Medium Armor, Heavy Armor, Arcane Arms, Axes, Bows, Crossbows, Firearms, Picks, Polearms, Spears, Whips, Projectile, Blunt, Long Blade, Short Blade, Exotic |
| Economical (Logistics & Economics) | Perception, Surface Vehicle, Air Vehicle, Surface Mount, Air Mount, Survival |
| Medical | Medicine |
| Entertainment | Sleight of Hand, Stealth, Performance |

## conditions.yml and injuries.yml

Conditions (Bleeding, Weakened...) and injuries (Broken Leg, Bruised Ribs...) that characters can have. Both can change stats while a character has them, through `effects:`. Injuries and conditions can give conditions; conditions never give injuries. Both files ship empty, with an example in their comments.

```yaml
# conditions.yml
conditions:
  bleeding:
    name: "<dark_red>Bleeding"
    description: "Loses $ HP every turn."
    icon: REDSTONE
    effects:
      modifiers: "con-$"
      conditions: [weakened]
  weakened:
    name: "Weakened"
    effects:
      modifiers: [str-1]
```

```yaml
# injuries.yml
severities: [minor, moderate, severe, permanent]
injuries:
  broken-leg:
    name: "<red>Broken Leg"
    description: "The bone is snapped below the knee."
    icon: BONE
    severity: severe
    message: "{character} feels their leg buckle as the bones snap, they now have a {injury}"
    effects:
      modifiers: "dex-2, max_hp-5"
      conditions: ["bleeding:2"]
```

### Fields

| Field | Conditions | Injuries | Meaning |
|---|---|---|---|
| the key | lowercase letters, digits, `-` | lowercase letters, digits, `_`, `-` | The id. Conditions can't use `_`, because chat writes a condition with its level as `[condition_<id>_<level>]`. |
| `name` | yes | yes | MiniMessage. Default: the id. |
| `description` | yes | yes | MiniMessage. Default: empty. In a condition, `$` is the level the character has it at. |
| `icon` | yes | yes | A Material or `model:<namespace:id>`. Default: `PAPER`. |
| `severity` | | required | One of `severities:`. Not every severity needs injuries. |
| `message` | | yes | Said when the injury is awarded. `{character}` is the character's name, `{injury}` the injury as chat shows it. Default: none. |
| `effects.modifiers` | yes | yes | Stat modifiers while a character has it (below). |
| `effects.conditions` | yes | yes | Conditions it brings, each with an optional `:level` (default 1): `[weakened, "bleeding:2"]`. |

`severities:` at the top of `injuries.yml` lists every severity an injury may have, in the order they are shown.

### `effects:`

Optional. An injury or condition without it changes nothing.

- **`modifiers:`** one text split by commas (`"str-1, dex+2"`) or a list. Each entry is `<stat><+ or -><amount>`. `<stat>` is anything `/modifier add` takes: a stat id or alias from `stats.yml`, or `max_<bar>` for a bar's max. `<amount>` is a whole number other than 0; in `conditions.yml` it can also be `$`, the condition's level (`con-$` at level 3 gives con -3).
- **`conditions:`** conditions that last exactly as long as the injury or condition that gives them. Chains work: an injury gives Bleeding, Bleeding gives Weakened, and removing the injury removes both. Conditions that give each other in a loop (a gives b, b gives a, or a gives a) are refused.
- Any other key under `effects:` is a mistake (it catches typos such as `modifier:`).

### What characters have

Each character (each profile) has its own:

- **Injuries**, given with `/injury award` and taken away with `/injury remove`. Getting an injury again keeps one, with the new time.
- **Conditions given directly**, with `/condition award`, at a level (1 when none is given). Giving it again changes the level.
- **Conditions that are given**, by its injuries or by its other conditions. These are never saved: they come and go with what gives them. When several things give the same condition, the highest level counts. `/condition remove` only takes back a direct award; a condition an injury also gives stays.
- **Known injuries**: the injuries the character has learnt about. Getting an injury teaches it, and `/injury discover` teaches one without giving it. Removing an injury keeps it known. `/injury forget` undoes a discover, but not while the character has the injury. SkysongStats keeps this record itself, with how each was learnt (award, discover, API or import).

When an injury with a `message:` is awarded, the injured player gets that message (`injury.award.announcement` in messages.yml), with `{character}` replaced by their character's name (from `/char set name`, or the player's name when it has none) and `{injury}` by the injury's tag. Players who aren't online, or are playing another profile, get nothing.

An id removed from either file stays saved on the characters that have it, but is hidden everywhere. Put the id back and it returns. `/ssreload` with changed effects applies them to every character at once.

### Importing from SkysongChatTweaks

`/ssimport chattweaks` (permission `skysongstats.import`, op by default; the console can always run it) copies what SkysongChatTweaks had into SkysongStats once, before SkysongChatTweaks stops keeping injuries. It only reads SkysongChatTweaks' files and database, never changes them, and is safe to run again: nothing is added twice and nothing you edited since is overwritten.

1. It reads `config.yml` from the [`import.chattweaks-folder`](#import) folder.
2. Every condition and injury there that conditions.yml or injuries.yml doesn't have yet is added, with its `name`, `description`, `item` as `icon` (left out when it isn't an item, so the icon is PAPER) and, for injuries, `severity` (lowercased) and `message: ""`. Nothing gets `effects:`. A severity not in `severities:` is added at the end. Ids the files already have are skipped, and so are ids SkysongStats doesn't allow (uppercase letters, or `_` in a condition id) and injuries without a severity. Comments in the files are kept. Both files are then reloaded as `/ssreload` would; if one has mistakes the import stops there and tells you, before any known injury is imported.
3. It connects to SkysongChatTweaks' database with the `database:` settings in its config.yml and reads `skysongchat_profiles`. Each permission node stored for a character is matched (in any case) to the injuries whose `permissions:` list held it, and the character learns those injuries, recorded as learnt by import. Importing sends no message and fires no `InjuryDiscoverEvent`.
4. The reply counts the definitions added and skipped, the known injuries imported (and those already known), and the rows skipped: profiles SkysongStats doesn't have, rows whose uuid isn't one, and nodes that match no injury. The console lists every one of them with the reason.

Current injuries and conditions can't be imported: SkysongChatTweaks never saved them. The LuckPerms nodes it gave stay on players; nothing reads them any more. Only one import runs at a time.

---

## ancestries.yml

The ancestries a player will pick from at the start of `/setup` (Dwarf, Elf...), each giving a few + and − to the stats of the [/setup point screen](#setup-a-stat-on-the-setup-point-screen). An ancestry only changes stats: no actions or traits. The file ships with one example ancestry for each way of adjusting stats (`dwarf`, `elf`, `human`, `goblin`, `orc`, `giant`, `dragonborn`); replace them with your own. `ancestries: {}` means no ancestries.

Picking an ancestry in `/setup` adds its adjustments to the character's **base** stats (so they show in the `_base` placeholders too, and not in `/modifier view`) and fills the character's ancestry field with its name. From then on the player can't change that field with `/char set ancestry`. What the ancestry gave is saved on its own as well, so it can be taken off again exactly. Editing `ancestries.yml` never changes characters that already have the ancestry. To put an ancestry's new version on a character, or change its ancestry, use [`/ancestry set`](#ancestries-ancestry).

```yaml
ancestries:
  elf:
    name: "Elf"
    icon: BOW
    slot: 11
    lore:
      - "<gray>Long-lived and quick."
    permission: skysong.ancestry.elf   # optional
    stats: {dex: 1, con: -1}
    choices:
      - name: "Grace"
        amount: 1
        picks: 1
        from: [dex, foc]
      - name: "Upbringing"
        options:
          - {name: "Brawler", icon: IRON_AXE, stats: {str: 2}}
          - {name: "Runner", icon: FEATHER, stats: {foc: 1, spd: 1}}
```

### Ancestry fields

| Field | Meaning |
|---|---|
| *(the key)* | The ancestry's id (`elf`): lowercase letters, digits, `_` and `-`. |
| `name` | Shown in the ancestry list, on the character sheet and in placeholders. MiniMessage allowed. At most 50 characters, since it fills the character's ancestry field. Defaults to the id. |
| `icon`, `slot` | The item in the ancestry list: a Material or `model:<namespace:id>`, in slot 9-44 (the top and bottom rows belong to the screen). Each ancestry needs its own slot. |
| `lore` | Extra lore lines for its item. |
| `permission` | Optional. Only players with this node see and can pick the ancestry. Leave it out for everyone. |
| `stats` | Fixed adjustments, `stat: amount` (negative takes off, never 0). |
| `choices` | What the player picks, at most 5 (see below). |

Adjustments can only name stats that have a `setup:` section in `stats.yml` (by default `str`, `dex`, `con`, `foc`, `spd`), by id or alias. Other stats aren't picked in `/setup`, so `ancestries.yml` refuses them.

### Choices

A choice is one of two kinds, and its `name` explains it on the choices page:

- **Stat picks:** `amount` goes on `picks` different stats (default 1), taken from `from`: a list of up to 8 stats, or `any` (every `/setup` stat).
- **Packages:** `options` is a list of 2 to 8 packages, each with a `name`, an `icon` (default `PAPER`) and its own `stats:`. The player takes exactly one.

**No stacking, by default.** As in Pathfinder 2e, one ancestry boosts a stat at most once: a choice can't land on a stat that the ancestry's `stats:` or an earlier choice already raised (for a + amount) or lowered (for a −). A − on a stat the ancestry raised, or the other way round, is always fine. Add `stack: true` to a choice to allow stacking on it. A choice that could never be completed because of this rule (`stats: {str: 1}` with a choice of `+1` `from: [str]`) is a mistake in the file.

---

## messages.yml

Every message players and staff see. Edit the text and run `/ssreload`.

### Format

- Texts use **MiniMessage**: `<red>`, `<#ff8800>`, `<bold>`, `<gradient:...>`, `<click:...>`, `<hover:...>` and the rest. Reference: https://docs.advntr.dev/minimessage/format.html
- `{prefix}` is replaced by the `prefix:` at the top of the file.
- Other `{names}` are filled in by the plugin. The comment above each message lists the ones it gets.
- A message can be **one line** or a **list of lines** (each list entry is sent as its own line).
- Values the plugin fills in are escaped, so a player typing `<red>` into a profile name can't add formatting.
- **Character sheet fields** (name, age, gender, pronouns, ancestry, description) are the exception: players may use every MiniMessage format that works in chat, including click and hover.
- If your file is missing a key, the default text is used, it is added to your file, and the console warns once.

### Sections

| Section | Used by |
|---|---|
| `general` | Shared messages: no permission, reloaded, player not found, not a number... |
| `downtime` | `/downtime` |
| `profile` | `/profile`, and the "set up your profile" reminder on join |
| `character` | `/char`, `/schar` and the character sheet layout |
| `skills` | `/skills`, the skills book, the /setup skill screen (`skills.choice`) |
| `proficiency` | `/proficiency`, its sheet, the /setup proficiency screen (`proficiency.choice`) |
| `injury` | `/injury`, its menu (`injury.menu`), how an injury is shown everywhere (`injury.tag`: its name with the description on hover), the award announcement |
| `placeholders` | The separator and "None" text of the injury and condition lists, and how the ancestry reads (`placeholders.ancestry`), for the placeholders and sheet tags |
| `condition` | `/condition`, its menu (`condition.menu`), how a condition is shown (`condition.tag`, `given-tag`, `level-format`, `level-in-description`) |
| `ancestry` | `/ancestry` (`ancestry.command`) and the pending choices prompt (`ancestry.choices-pending`) |
| `setup` | `/setup`, its stat point screen, the ancestry list (`setup.ancestry`) and the ancestry choices page (`setup.ancestry-choices`) |
| `stats` | Stat actions, `/stats view` sheet |
| `modifier` | `/modifier` |
| `import` | `/ssimport chattweaks` and its report |

### Stat action messages

For an action on a stat, the plugin looks for `stats.<stat id>.<action>` first and uses `stats.default.<action>` when it isn't there. `.player` goes to the player whose stat changed; `.sender` goes to whoever ran the command when that is someone else. They all get `{amount} {value} {old} {player} {sender} {name} {short} {stat}` (`{short}` is the stat's `short-name`, its name when it has none). For the height, `{amount} {value} {old}` are in metres (`1.75`), and `{amount_feet} {value_feet} {old_feet}` give the same in feet and inches (`5'9"`); the default file has its own `stats.height.set` texts.

Wherever else a message gets a stat's `{name}` (`modifier.*`, the /setup stat buttons `setup.stat.*`, `stats.errors.no-shield`), it also gets `{short}`; for a bar's max that is the bar's short name. The ancestry texts that get a stat's name in `{stat}` (`setup.ancestry.adjustment`, `setup.ancestry-choices.stat.name`, `placeholders.ancestry.adjustment`) also get `{stat_short}`. The default texts don't use them, so nothing changes until you add them.

So to give `/heal` its own text you edit `stats.hp.add.player`; a new stat `mana` uses the default texts until you add `stats.mana.add`, etc.

### Sheet layouts

| Sheet | Key | Filled in |
|---|---|---|
| Stat sheet (`/stats`) | `stats.sheet` | `{player}` and every stat placeholder: `{str}`, `{str_base}`, `{str_modifiers}`, `{hp}`, `{max_hp}`, `{max_hp_base}`, `{max_hp_modifiers}`, `{str_name}`, `{str_short}`... (the same names as the PlaceholderAPI ones). |
| | `stats.sheet-auto` | A stat that `stats.sheet` never mentions (one you just added) gets an automatic line, `value` or `bar`, under the sheet, so new stats always show. Mention the stat in `stats.sheet` to place it yourself (its `_name` and `_short` don't count). The lines get `{name} {short} {stat} {value} {base} {modifiers}`, and bars `{max} {max_base} {max_modifiers}`. |
| | `stats.sheet-footer` | Last lines. |
| | `stats.sheet-hidden` | Stat ids that never show on `/stats`, not even as a `sheet-auto` line. The default hides `height`, which is on the character sheet. |
| Character sheet (`/char`) | `character.view.header`, `description-line`, `footer` | `{player} {name} {age} {gender} {pronouns} {ancestry}`, and `{height}` (metres) / `{height_feet}` from the stat with a `scale:` block (empty when there is none); the description is wrapped into lines of about 60 characters, one `description-line` each. |
| Proficiency sheet (`/proficiency view`) | `proficiency.sheet` | `{player}`, `{focus}` (a `sheet-focus` or `sheet-no-focus` line), `{proficiencies}` (one `sheet-skill` line per skill, each a list of `sheet-entry` parts joined by `sheet-separator`). |
| Skills book (`/skills`) | `skills.view.page`, `skill-line` | One page per `book:` page of skills.yml. |

#### Injuries and conditions on the sheets

Every sheet (the character sheet, `stats.sheet`, `proficiency.sheet`, and the lines that go with them) can show the character's injuries and conditions with the same names as the placeholders, as `{tags}`: `{injuries}`, `{injuries_hover}`, `{injuries_50}`, `{injuries_hover_50}`, `{injuries_count}`, and the same for `{conditions...}`. They need no PlaceholderAPI. The default stat sheet (`stats.sheet`) has `Injuries:` and `Conditions:` lines at the end of its Afflictions part, with `{injuries_hover_50}` and `{conditions_hover_50}`; change their colours, move them to another sheet or remove them as you like. In the `_hover` lists, a condition that an injury or another condition gives uses `condition.given-tag`, whose hover adds "From:" and their names (`{from}`). The separator and the "None" text are in the `placeholders:` section at the end of messages.yml.

#### The ancestry on the sheets

The same way, every sheet can show the character's ancestry with the names of the [ancestry placeholders](#placeholders): `{ancestry_name}`, `{ancestry_id}`, `{ancestry_pending}`, `{ancestry_adjustments}` and `{ancestry_<stat>}` (`{ancestry_con}`). Plain `{ancestry}` is not one of them: on the character sheet it is the ancestry field. The default character sheet has an `Ancestry gave:` line with `{ancestry_adjustments}` under `Ancestry:`. The texts are in `placeholders.ancestry` at the end of messages.yml.

#### Other plugins' placeholders on the sheets

The stat, character and proficiency sheets above (every key listed for them, `sheet-auto`, `sheet-footer`, `sheet-focus`... included) also accept PlaceholderAPI placeholders from any plugin, such as `%vault_eco_balance%` or `%luckperms_prefix%`. They are filled in for the player whose sheet is shown, not for whoever runs the command. This needs PlaceholderAPI installed (and the other plugin's expansion); without it, or for a placeholder nobody knows, the text stays as written.

- A placeholder's value may use MiniMessage, or legacy colour codes (`&a`, `§a`, `&#ff8800`); legacy codes are turned into MiniMessage colours, so both show correctly.
- Placeholders are filled in only in the text you wrote in messages.yml. Text a player typed (a character name, a description) is never read as a placeholder, so a player can't make the sheet show someone else's data.
- The `stats.sheet-auto` rule only looks at the plugin's own `{...}` placeholders: writing `%skysongstats_str%` in `stats.sheet` instead of `{str}` still gets Str an automatic line. Use `{str}` there.
- The skills book (`/skills`) does not fill in other plugins' placeholders.

### Names that are *not* in messages.yml

Stat, skill, level, proficiency and tier names and colours live in their own files (`stats.yml`, `skills.yml`, `proficiencies.yml`), and so do the lore lines of the /setup buttons. Console log lines stay in English.

---

## Profiles and characters

- A player's first join creates the profile **Default**, with every stat, skill, proficiency, the character sheet and character downtime at their starting values, and global downtime at `global-start`. Everything is saved to the database right away.
- `/profile create <name>` makes another profile the same way (name up to 20 characters, unique per player).
- `/profile switch <name>` changes the active profile. Stats, skills, proficiencies, the character sheet, item counts and LuckPerms nodes all follow the active profile. Other plugins get a `ProfileUpdateEvent`.
- `/profile delete <name>` deletes a profile that isn't the active one, with all its data. Other plugins get a `ProfileDeleteEvent`.
- `/profile view` shows the active profile.
- On join, if the active profile hasn't finished /setup, the player gets `profile.setup-reminder`.

**Characters other plugins own.** Besides players' profiles, another plugin (for example an NPC plugin) can create characters of its own through the API (`characters()`, API 1.3.0), such as one per NPC. Such a *plugin character* has stats, modifiers, skills, proficiencies, a character sheet, injuries and conditions like a profile, saved in the same tables. It has no player behind it, so it has no /setup, no active profile, no downtime and no LuckPerms nodes, and SkysongStats' commands and PlaceholderAPI placeholders never show it. The owning plugin offers its own commands for it. Plugin characters stay when their plugin is removed, so reinstalling the plugin brings them back. Only the owning plugin deletes them.

Every change (a stat, a modifier, XP, a tier, a focus, a field) is saved as it happens. Stats, skills and proficiencies are saved in the background, in order, so commands never wait for MySQL.

---

## The /setup flow

`/setup` is **per profile**: each new profile can run it once, and a profile that finished it can never run it again (`setup.already-set-up`). There is no permission check inside the command beyond the command's own `skysongstats.setup`.

1. **Ancestry screen** (`ancestries.yml`). The ancestries the player may pick (those without `permission:`, and those whose node they have), each with lore saying what it gives. Clicking one picks it. Skipped when there are none to pick.
2. **Ancestry choices page**, only for an ancestry with `choices:`. One row per choice: its first item explains it, the rest are what it can pick (stat icons from `stats.yml`, or the packages). Click to pick or un-pick; with one pick, clicking another stat swaps it. Picks the no-stacking rule forbids say so and can't be clicked. **Confirm** (top right) works once every choice is complete, otherwise it names the choice to finish. **Back** (top left) returns to the ancestry list.
3. **Stat screen** (`stats.yml` → `setup:`). Each stat starts at its baseline **plus what the ancestry gives it**, and its range moves with it (a +1 Constitution dwarf can go from −2 to 5). The ancestry costs no points and its − uses no negative point. Left click raises a stat, right click lowers it. Point for point, as described in [stats.yml](#setup-the-setup-point-buy). Confirm when every point is spent.
4. **Skill screen** (`skills.yml` → `setup:`). Left click picks a skill, right click un-picks it; picked skills glow. Confirm when every pick is used.
5. **Proficiency screen** (`proficiencies.yml` → `setup:`). Same clicks. The header lists the picks left per skill. Confirm when every pick is used, except picks of a skill that has nothing left to pick. Skipped when there is nothing to show.
6. **Finish:** the chosen stats are set, the ancestry's adjustments are added to them (and saved, see [ancestries.yml](#ancestriesyml)), the character's ancestry field is set to the ancestry's name, bars that start full (HP) are filled to their **new** max, picked skills get the `picked-level` XP, trained and picked proficiencies become Proficient (LuckPerms nodes and events follow), and the profile is marked as set up.

Nothing is applied until the last screen is confirmed. **Closing any screen** cancels: the player starts over from the first screen with the next `/setup`.

---

## Commands

`[player]` means an optional online player name; leaving it out means yourself. The console must always name a player.

### Stats

| Command | Permission | What it does |
|---|---|---|
| `/stats` or `/stats view [player]` (also `/sstats`) | `skysongstats.stats`; others: `skysongstats.stats.view.other` (everyone by default) | Shows the stat sheet. |
| `/stats set\|add\|reduce\|damage <stat> <amount> [player]` | `skysongstats.stat.<stat>.<action>`, or `....other` on someone else | Runs a stat action. `<stat>` is the id or an alias. |
| `/<name> <amount> [player]` | Same as the action it runs | Every name in a stat's `commands:` (`/heal`, `/hurt`, `/temphp`, `/ac`, `/potionsickness`...). |
| `/height <height> [player]` | `skysongstats.stat.height.set` (everyone); others: `....set.other` (op) | Sets the character's height in metres or feet and inches; changes the player's size. See [`scale:`](#scale-height-and-the-players-size). |
| `/modifier add <stat\|max_<bar>> <amount> [player]` | `skysongstats.modifier`; others: `skysongstats.modifier.add.other` | Adds a modifier. |
| `/modifier del <number> [player]` | `skysongstats.modifier`; others: `skysongstats.modifier.del.other` | Removes the modifier with that number in `view`. |
| `/modifier view [page] [player]` | `skysongstats.modifier`; others: `skysongstats.modifier.view.other` | Lists modifiers, 10 per page. The first page also lists the injury and condition effects. |

Stat and modifier commands only work on **online** players.

### Skills

| Command | Permission | What it does |
|---|---|---|
| `/skills [view] [player]` | `skysongstats.skills` | Opens the skills book (players only). |
| `/skills addxp <skill> <xp> [player]` | `skysongstats.addxp` | Adds XP. The player is told they gained it. |
| `/skills setxp <skill> <xp> [player]` | `skysongstats.setxp` | Sets XP. |

XP is never below 0. Every XP change is logged in the console with who did it.

### Proficiencies (`/proficiency`, alias `/prof`)

| Command | Permission | What it does |
|---|---|---|
| `/proficiency [view] [player]` | `skysongstats.proficiencies.view` (everyone); others: `....view.other` (ops) | Shows the proficiency sheet. |
| `/proficiency focus <proficiency>` | `skysongstats.proficiencies.focus` (everyone) | Picks the proficiency to train; asks first if that loses points. |
| `/proficiency focus confirm` | same | The [Yes] of that question. |
| `/proficiency points add <player> <amount> <skill> <max-tier>` | `skysongstats.proficiencies.manage` (ops) | **The training command for businesses.** See [how training works](#how-training-works). |
| `/proficiency points remove <player> <amount>` | `...manage` | Removes points from the focus, stopping at 0. Never lowers a tier. |
| `/proficiency points set <player> <amount>` | `...manage` | Sets the focus's points; must stay below the next tier's cost. |
| `/proficiency tier set <player> <proficiency> <tier>` | `...manage` | Sets a tier directly, up or down. The focus keeps its points, unless it reached the top tier (then it is cleared). |

Staff changes are logged in the console.

### Injuries (`/injury`)

| Command | Permission | What it does |
|---|---|---|
| `/injury` or `/injury list` | `skysongstats.injuries` (everyone) | A menu of the injuries your character knows, in `injuries.yml` order: icon, name, description, id and severity. 27 per page, arrows turn pages. |
| `/injury list <severity>` | same | Only known injuries of that severity. Tab completion offers the severities at least one injury uses. |
| `/injury search <text>` | same | Only known injuries whose name contains the text (ignoring case and formatting). Says so when nothing matches. |
| `/injury award <player> <injury>` | `skysongstats.injury.award` (ops) | Gives the injury and teaches it. Sends the injury's message to the player. |
| `/injury remove <player> <injury>` | `skysongstats.injury.remove` (ops) | Takes it away, with its conditions. The character still knows it. |
| `/injury discover <player> <injury>` | `skysongstats.injury.discover` (ops) | Teaches the injury without giving it. |
| `/injury forget <player> <injury>` | `...discover` | Undoes a discover. Refused while the character has the injury. |

With `skysongstats.injuries.all` (op by default), the menu shows **every** injury of `injuries.yml`, known or not, with the same severity and search filters. It only changes what the menu shows: the character doesn't learn anything, and chat tags still need the injury to be known. Without it, ops see only what their character knows, like everyone else.

### Conditions (`/condition`)

| Command | Permission | What it does |
|---|---|---|
| `/condition` or `/condition list` | `skysongstats.conditions` (everyone) | A menu of every condition in `conditions.yml` (conditions aren't learnt). A description's `$` shows as `condition.menu.level` (`[value]`). |
| `/condition search <text>` | same | Only conditions whose name contains the text. |
| `/condition award <player> <condition> [level]` | `skysongstats.condition.award` (ops) | Gives it directly, at level 1 or the level given. Again changes the level. |
| `/condition remove <player> <condition>` | `skysongstats.condition.remove` (ops) | Takes back a direct award. |

Nothing can be taken out of the menus. Titles, arrows and lore lines are under `injury.menu` and `condition.menu` in messages.yml.

A character's **current** injuries and conditions are on its stat sheet (`/stats`, and `/stats view <player>` for staff), on the "Injuries:" and "Conditions:" lines under Afflictions. Each shows its description on hover; a condition that an injury or another condition gives also says "From: ..." on hover.

Injuries and conditions are named by their id from the files, in any case. The player must be online. Staff changes are logged in the console.

### Ancestries (`/ancestry`)

| Command | Permission | What it does |
|---|---|---|
| `/ancestry choose` | `skysongstats.ancestry.choose` (everyone) | Opens the choices page of your character's ancestry, when it has choices to make (see below). Like the /setup page, without Back. Confirming makes them. |
| `/ancestry set <player> <ancestry>` | `skysongstats.ancestry.set` (ops) | Gives the character that ancestry: everything the old one gave is taken off, the new one's `stats:` are put on, and its choices (if any) are left for the player to make. Ignores the ancestry's `permission:`. Setting the ancestry the character already has puts its current version from `ancestries.yml` on. |
| `/ancestry rechoose <player>` | `skysongstats.ancestry.rechoose` (ops) | Takes off what the ancestry's choices gave (its `stats:` stay) and lets the player choose again. |
| `/ancestry remove <player>` | `skysongstats.ancestry.remove` (ops) | Takes off everything the ancestry gave. The character has no ancestry, and its ancestry field is `[Not Set]` again (free to `/char set`). |

Staff commands work on the player's **active** character, online or offline (as long as they joined before). Ancestries are named by their id, in any case. Staff changes are logged in the console, and an online player is told.

**Pending choices.** After `/ancestry set` (of an ancestry with choices) or `/ancestry rechoose`, the character has choices to make. Its player gets `ancestry.choices-pending`, with a **[Choose]** button that runs `/ancestry choose`: right away if they are playing the character, and again every time they join or switch to it, until the choices are made. The page outside /setup doesn't check the /setup stat ranges. If the ancestry has left `ancestries.yml`, there is nothing to choose: staff can `/ancestry set` another one.

### Downtime (`/downtime`, alias `/dt`)

| Command | Permission | What it does |
|---|---|---|
| `/downtime view [player]` | none for yourself; others: `skysongstats.downtime.view.others` | Shows global downtime, the active profile's downtime, and the spending preference. |
| `/downtime preference` | none (players only) | Toggles whether you spend global or character downtime. New players spend character downtime. |
| `/downtime add <amount> <player> <global\|profile>` | `skysongstats.downtime.manage` (console always) | Adds to global downtime (stops at `global-max`) or to the named profile (stops at `character-max`). |
| `/downtime remove <amount> <player> [global\|profile]` | `skysongstats.downtime.manage` | Removes, stopping at 0. Without the last argument it removes from the pool the player's preference points to (global, or their active profile). |
| `/downtime resetall` | `skysongstats.downtime.manage` | New downtime period: every profile goes to `character-max`, every player gains `global-recovery` up to `global-max`. |

Downtime commands work on **offline** players too, as long as they have joined before. The amount must be a whole number of 1 or more.

### Profiles and character

| Command | Permission | What it does |
|---|---|---|
| `/profile create\|switch\|delete\|view [name]` | `skysongstats.profile` | See [profiles](#profiles-and-characters). Players only. |
| `/char [view] [player]` (also `/schar`) | `skysongstats.char` / `skysongstats.schar` | Shows an online player's character sheet. **Shift + right click** on a player shows theirs too. |
| `/char set <field> <value>` | same | Sets your own `name` (100 chars), `age` (20), `gender` (20), `pronouns` (20), `ancestry` (50) or `description` (stored up to 500). `ancestry` is refused (`character.set.ancestry-locked`) once the character has an ancestry (from `/setup` or `/ancestry set`): the field then follows the ancestry. |

### Setup and reload

| Command | Permission | What it does |
|---|---|---|
| `/setup` | `skysongstats.setup` | See [the /setup flow](#the-setup-flow). |
| `/ssreload` | `skysongstats.ssreload` **and** `skysongstats.reload` | See [reloading](#what-ssreload-does). |
| `/ssimport chattweaks` | `skysongstats.import` | See [importing from SkysongChatTweaks](#importing-from-skysongchattweaks). |

---

## Permissions and LuckPerms nodes

### Fixed nodes (from plugin.yml)

| Node | Default | Meaning |
|---|---|---|
| `skysongstats.stats`, `.skills`, `.setup`, `.modifier`, `.ssreload`, `.schar`, `.char`, `.profile` | op (not declared, so Bukkit treats them as op-only) | Needed to run each command at all. **Give the player-facing ones to your default group.** |
| `skysongstats.stats.view.other` | everyone | See someone else's stat sheet. |
| `skysongstats.reload` | op | Needed by `/ssreload` on top of `skysongstats.ssreload`. |
| `skysongstats.modifier.add.other`, `.del.other`, `.view.other` | op | Modifiers on other players. |
| `skysongstats.addxp`, `skysongstats.setxp` | op | `/skills addxp`, `setxp`. |
| `skysongstats.downtime.manage` | op | `/downtime add`, `remove`, `resetall`. |
| `skysongstats.downtime.view.others` | op | `/downtime view <player>`. |
| `skysongstats.proficiencies.view` | everyone | Your proficiency sheet. |
| `skysongstats.proficiencies.view.other` | op | Others' proficiency sheets. |
| `skysongstats.proficiencies.focus` | everyone | `/proficiency focus`. |
| `skysongstats.proficiencies.manage` | op | Training and staff proficiency commands. |
| `skysongstats.injury.award`, `.remove`, `.discover` | op | The staff `/injury` commands (`.discover` also covers `forget`). |
| `skysongstats.condition.award`, `.remove` | op | The staff `/condition` commands. |
| `skysongstats.injuries`, `skysongstats.conditions` | everyone | The `/injury list`/`search` and `/condition list`/`search` menus. |
| `skysongstats.injuries.all` | op | `/injury list` shows every injury, not only the known ones. |
| `skysongstats.import` | op | `/ssimport chattweaks`. |
| `skysongstats.ancestry.choose` | everyone | `/ancestry choose`. |
| `skysongstats.ancestry.set`, `.rechoose`, `.remove` | op | The staff `/ancestry` commands. |
| `skysongstats.*` | op | Everything above (and the generated nodes below). |

### Generated nodes (from the config files)

These are created when the plugin starts and replaced on `/ssreload`, so they show in the LuckPerms editor. You never write them in `plugin.yml`.

| Node | From | Meaning |
|---|---|---|
| `skysongstats.stat.<stat>.<action>` | `stats.yml` | Use `set`/`add`/`reduce`/`damage` on your own stat. `damage` only for bars with a shield. Default: the stat's `permission-default` (op). |
| `skysongstats.stat.<stat>.<action>.other` | `stats.yml` | The same on someone else. |
| `skysongstats.skill.<skill>.<level>` | `skills.yml` | **Given by the plugin** in LuckPerms to the player, for their active profile's level and every level below (not the first level). |
| `skysongstats.proficiency.<proficiency>.<tier>` | `proficiencies.yml` | **Given by the plugin** in LuckPerms, for their active profile's tier and every tier below (not the first tier). |

Skill and proficiency nodes are set on join, on profile switch, on every XP or tier change of the active profile, and for everyone online after `/ssreload`. Changes to a profile the player isn't playing apply when they switch to it. Use these nodes in other plugins to unlock recipes, items or areas (for example, "requires `skysongstats.proficiency.heavy_armor.proficient`").

> Because these nodes are declared with default **op**, an op passes every skill and proficiency check. Test level-locked content on a non-op account.

---

## Placeholders

With PlaceholderAPI installed: `%skysongstats_<name>%`, always for the player's **active profile**. Nothing is returned for offline players.

| Placeholder | Value |
|---|---|
| `<stat>` | Total (base + modifiers + items); a bar's current value. E.g. `%skysongstats_str%`, `%skysongstats_hp%`. |
| `<stat>_base` | The stat **before modifiers**: its saved base value, without modifiers or item counts. For a bar, its current value before modifiers. |
| `<stat>_modifiers` | Sum of the modifiers on the stat. |
| `max_<bar>` | A bar's max **after modifiers** (its formula + the modifiers on `max_<bar>`). |
| `max_<bar>_base` | A bar's max **before modifiers**: what its `max` formula gives, without the modifiers on `max_<bar>`. E.g. `%skysongstats_max_hp_base%`. |
| `max_<bar>_modifiers` | Sum of the modifiers on the bar's max. |
| `<stat>_name` / `<stat>_short` | The stat's `name` and `short-name` from stats.yml, plain text (`Strength`, `STR`). `_short` is the name when the stat has no `short-name`. |
| `<height>` / `<height>_base` | For the stat with a `scale:` block (`height` by default): the height in metres, a bare number like `1.75`, with / before modifiers. |
| `<height>_feet` / `<height>_feet_base` | The height in feet and inches (`5'9"`), with / before modifiers. |
| `<height>_scale` | The Minecraft scale the height gives right now (`0.972`), after the limits. |

So every stat can be checked both ways: `<stat>_base` / `<stat>` for a value, and `max_<bar>_base` / `max_<bar>` for a bar's max. The max formula itself reads other stats' totals (after modifiers), so a Con modifier still changes `max_hp_base`; only the modifiers placed on `max_hp` are left out.
| `<skill>` | XP in that skill, e.g. `%skysongstats_mining%`. |
| `proficiency_<id>` | Tier name in its colour ("Adept"). |
| `proficiency_<id>_tier` | Tier id ("adept"), for conditions in other plugins. |
| `proficiency_focus` | Focused proficiency's name, empty without one. |
| `proficiency_focus_points` | Focus points, 0 without a focus. |
| `proficiency_focus_cost` | Points the focus needs for its next tier, 0 without a focus. |
| `character_name`, `_age`, `_gender`, `_pronouns`, `_ancestry`, `_description` | Character sheet fields. Placeholders inside them are filled in too. |
| `global_downtime`, `character_downtime` | Downtime. |
| `injuries` | Current injury names on one line, oldest first, joined by `placeholders.injuries.separator` (`Broken Leg, Bruised Ribs`). `placeholders.injuries.none` ("None") when there are none. |
| `injuries_hover` | The same, each name as its `injury.tag` (in brackets, the description on hover). |
| `injuries_<number>`, `injuries_hover_<number>` | Broken into lines of at most that many characters, e.g. `%skysongstats_injuries_hover_50%`. See below. |
| `injuries_count` | How many. |
| `conditions`, `conditions_hover`, `conditions_<number>`, `conditions_hover_<number>`, `conditions_count` | The same for current conditions (given ones included). A level above 1 follows the name (`Bleeding 2`); the hover shows the description with `$` as the level. |
| `ancestry` | The ancestry's name from `ancestries.yml` (its id if it left the file); empty without one. |
| `ancestry_name` | The same, but `placeholders.ancestry.none` ("None") without one. |
| `ancestry_id` | Its id (`dwarf`); empty without one. |
| `ancestry_pending` | `true` while its choices are still to be made, else `false`. |
| `ancestry_adjustments` | What it gave, as saved: `+1 Constitution, -1 Speed` (`placeholders.ancestry.adjustment`, which gets `{amount} {stat} {stat_short}`, and `separator`), followed by `placeholders.ancestry.pending` while choices are pending. `no-adjustments` ("None") when it gave nothing or there is no ancestry. |
| `ancestry_<stat>` | What it gave that stat in all, by id or alias: `%skysongstats_ancestry_con%` → `1`, `0` for nothing. It's already inside `<stat>` and `<stat>_base`. |

**Line lengths.** Only the visible text counts, never MiniMessage tags, so colours and hovers don't use up the length. Lines break only at spaces, never inside a word; a word longer than the limit gets a line of its own. The break is a MiniMessage `<br>`, so it works in SkysongStats' sheets and in any plugin that reads PlaceholderAPI output as MiniMessage (one that doesn't shows `<br>` as written). A name split over two lines keeps its hover on both.

All of these follow the config files: add a stat, skill or proficiency and its placeholders exist after `/ssreload`.

---

## The API for other plugins

Other plugins read SkysongStats through its public API, the classes in `org.skysongdev.skysongstats.api` (the `api/` folder of the repo). Everything else in the plugin is internal: other plugins must not call `SkysongStats.getPlugin()` or the services.

**Hooking in.** A plugin compiles against the API module, which JitPack publishes from a git tag as `com.github.Ghiojo.SkysongStats:api:<tag>` (`compileOnly`, never shaded: the API classes ship inside the SkysongStats jar). It adds `depend: [SkysongStats]` to its plugin.yml and gets the API with:

```java
SkysongStatsApi stats = SkysongStatsApi.get();
```

SkysongStats offers the API at the very end of its startup and removes it when it disables. If SkysongStats didn't start (for example the database is down), `get()` throws an error telling the other plugin to check SkysongStats.

**Rules every part of the API follows.**

- A character is a `CharacterId(player UUID, profile name)`. The profile name is matched exactly, with its case. A plugin character (an NPC) is a `CharacterId` too, with the id and name its plugin gave it, and every part of the API works on it.
- Nothing returns null: a missing answer is an empty `Optional`. Null arguments are refused.
- Methods that read or change a character must be called on the server's main thread, otherwise they throw an error.
- Every profile is kept in memory, so the API works for offline players too.
- The config lookups (`all()`, `find(...)`, levels) are safe from any thread. They always read the current files, so after `/ssreload` a removed skill simply answers empty.
- Writes don't check permissions: the other plugin checks its player's permission itself.
- `apiVersion()` says which API version is installed (`major.minor.patch`). Adding methods raises the minor number; removing or changing one raises the major.

**What is in the API so far.**

| Part | Methods |
|---|---|
| `profiles()` | `active(uuid)`: the character the player is playing now. `all(uuid)`: every character of the player, sorted by name. `exists(character)`. `isSetUp(character)`: finished /setup. Read only: profiles are created, switched and deleted by players with `/profile`. Only players' profiles: plugin characters are never listed, and `exists` is false for them. |
| `skills()` | `all()`, `find(name)`: a skill by its skills.yml id or alias, ignoring case, nothing else. `levels()`, `levelFor(xp)`. `xp(character, skill)`, `level(character, skill)`. `setXp` and `addXp` work like `/skills setxp` and `addxp`: saved, LuckPerms nodes and `SkillChangeEvent` follow. A `Skill` carries its `name`, `short-name`, `color` and `aliases` exactly as skills.yml has them. |
| `stats()` | `all()`, `find(name)`: a stat by its stats.yml id, alias or short name, ignoring case. A `Stat` carries its `name`, `shortName()` (the one in effect, API 1.5.0), `color`, `aliases`, type, minimum and shield. `get(character, stat)`: the same numbers as the placeholders: `base()`, `modifiers()`, `items()`, `total()`, and for bars `max()` and `maxBase()` (before max modifiers). `apply(character, stat, action, amount)` with `SET`, `ADD`, `REDUCE` or `DAMAGE` works like the stat commands: same limits, saved, `StatChangeEvent` follows (a damage the shield absorbs fires one for the shield too). `assignShortName(plugin, stat, shortName)` (API 1.5.0): gives a stat another short name while that plugin is enabled, over stats.yml's `short-name`; it shows everywhere short names do and commands accept it. Nothing is saved: it lasts until `unassign()` on the returned assignment or the plugin disables, and survives `/ssreload`. The newest assignment for a stat is in effect; taking it off brings back the one before, then stats.yml. Refused (empty) for a stat no longer in stats.yml, a blank name, or one commands would read as another stat. `shortNameAssignments()` lists them, with `isActive()`. |
| `modifiers()` | `list(character)`, `add(character, target, amount)` (target: a stat id or alias, or `max_<bar>`), `remove(character, modifierId)`. The same saved modifiers as `/modifier`: one added by a plugin shows in `/modifier view` and can be removed there. |
| `proficiencies()` | `all()`, `find(name)`, `ofSkill(skill)`, `tiers()`, `findTier(id)`. `tier(character, proficiency)`, `focus(character)`, `pointsNeeded(character)`. `setFocus(character, proficiency, discardPoints)`: like `/proficiency focus`; without `discardPoints` a focus with points answers `NEEDS_CONFIRMATION` and nothing changes. `train(character, skill, points, maxTier)`: a trainer's lesson, the same rules as `/proficiency points add`. `setTier`, `setPoints`, `removePoints`: like the staff commands. Saved, LuckPerms tier nodes and the proficiency events follow. |
| `downtime()` | `limits()` (the `downtime:` settings). `get(target)`, `add(target, amount)`, `remove(target, amount)` where the target is `DowntimeTarget.global(player)` or `DowntimeTarget.character(character)`: like `/downtime add/remove`, stopping at the max and at 0. `spend(player, amount)`: from the pool the player prefers. `spendsGlobal(player)`, `setSpendsGlobal(player, value)`. Only answers for players with a profile and characters that exist (it never creates downtime for strangers). `/downtime resetall` stays a command only. |
| `sheets()` | `get(character)`: the sheet fields (name, age, gender, ancestry, pronouns, description) as saved. `set(character, field, value)`: changes one field and saves it. The value must not be blank and fits the database column: name 100, age 20, gender 20, ancestry 50, pronouns 20, description 500 characters (`SheetField.maxLength()`). If the database refuses the save, the old value stays. `render(character, layout, name)` (API 1.3.0): the stat, character or proficiency sheet (`SheetLayout.STATS`, `CHARACTER`, `PROFICIENCIES`) as the server's messages.yml lays it out, ready to send, for any character, with `{player}` set to the name given (an NPC's display name). `render(character, lines, name)`: the plugin's own MiniMessage lines with every placeholder the sheets use (stat values, `{height}`, the sheet fields, `{focus}`, `{proficiencies}`, `{injuries...}`, `{conditions...}`, `{prefix}`, `{player}`). Both show the character's own injuries and conditions and leave PlaceholderAPI placeholders as written, since those show a player's active profile. |
| `itemSources()` | Lets a plugin with its own container (a backpack, a bag) make its items count toward `item-tags:` stats as if they were in the inventory. `register(plugin, id, source)`: the source answers the items it holds for a player; the id is lowercase letters, digits, `_` and `-`, unique within that plugin. It returns a registration with `unregister()`. `recount(player)`: the plugin calls it after its container changed, because SkysongStats can only see the inventory change. A plugin's sources are removed when it disables. A source that throws an error or answers null counts nothing that time and is logged once. Added in API 1.1.0. |
| `injuries()` | `types()`, `type(id)`, `severities()`: injuries.yml (id ignoring case; `InjuryType` has the name, description, icon, severity, the message as written, the modifiers and the conditions it gives). `current(character)`, `has`, `award`, `remove`: like `/injury award` and `remove`. `known(character)`, `knows`, `discover` (true when newly learnt), `forget` (refused while injured). `tag(id)`: how the injury shows in chat, `message(character, id)`: its award message with `{character}` and `{injury}` filled in, both as MiniMessage. `announceAwards(plugin)`: see below. Added in API 1.2.0. |
| `characters()` | Plugin characters: characters another plugin owns, such as NPCs. `create(plugin, character, startingValues)`: a new character with every stat at its stats.yml start except the given ones (a plugin's NPC templates), and bars that start full at the max those make; answers false when the id is already a character. The profile name is 1 to 20 characters. `delete(plugin, character)`: only the owner can. `owner(character)`: the owning plugin's name, empty for players. `ownedBy(plugin)`. `setItems(character, items)`: what the NPC carries now, counted toward `item-tags:` stats like a player's inventory; the plugin calls it when the items change, for each of its characters when it enables, and on `SkysongStatsReloadEvent` (counts aren't saved). Added in API 1.3.0. |
| `conditions()` | `types()`, `type(id)`: conditions.yml. `current(character)`: every current condition with its level and whether it is direct or what gives it. `award(character, id, level)`, `remove` (a direct award only), `tag(id, level)`. Added in API 1.2.0. |
| `ancestries()` | `all()`, `ancestry(idOrName)`: ancestries.yml (`Ancestry` has the name, icon, lore, permission, fixed adjustments and choices: `AncestryChoice.Stats` or `AncestryChoice.Packages`). `mayPick(player, ancestry)`: its `permission:` check. `problems(ancestry, picks)`: why picks don't fit, empty when they do. `of(character)`: its ancestry (`CharacterAncestry`: id, name, whether choices are pending, and every adjustment it gave with the choice it came from). `set(character, ancestry, picks)` (like /setup), `set(character, ancestry)` (like `/ancestry set`, choices pending), `choose(character, picks)`, `rechoose`, `remove`: like `/ancestry`, for players and plugin characters alike; invalid picks throw and change nothing. Picks are built with `AncestryPicks.builder().stats(0, "dex").option(1, 0).build()`, choices and packages counted from 0. `openChoices(player)`: the `/ancestry choose` page. Writes ignore the ancestry's `permission:`. While a character has an ancestry, `sheets().set(character, ANCESTRY, ...)` is refused. Added in API 1.4.0. |

`stats().effects(character)` (API 1.2.0) lists the stat modifiers the character has from its injuries and conditions, each with the injury or condition it comes from, the same list `/modifier view` shows. `modifiers()` stays the saved modifiers only.

**Who says the award message.** When an injury with a `message:` is awarded, exactly one of two things happens. If a plugin has called `injuries().announceAwards(plugin)` (SkysongChatTweaks does, to say it in a chat channel), SkysongStats sends nothing and that plugin says `InjuryAwardEvent.getMessage()` itself. Otherwise SkysongStats sends the message to the injured player, if online and playing that character. A plugin's registration ends when it calls `unregister()` or disables.

---

## Events for other plugins

Other plugins can listen to these Bukkit events, all in `org.skysongdev.skysongstats.api.event` (part of the [API](#the-api-for-other-plugins)). They only carry API types, fire on the main thread **after** the change, and can't be cancelled.

| Event | Fired when | Carries |
|---|---|---|
| `SkillChangeEvent` | Skill XP changed: addxp, setxp, /setup, the API. Only when the XP is different afterwards. | `getChange()`: `SkillChange(character, skill, before, after)`; `getCause()` |
| `StatChangeEvent` | A stat's total changed: a command, a modifier, /setup, a reload that brought a bar down, the API. A damage the shield absorbs fires one for the shield and one for the bar. Item recounts don't fire it. | `getChange()`: `StatChange(character, stat, before, after)`; `getCause()` |
| `ProficiencyTierChangeEvent` | A tier changed: training tier-up, /setup, `tier set` (up **or down**), the API. | `getChange()`: `TierChange(character, proficiency, before, after, tierUp)`; `getCause()` (`TRAINING` for `/proficiency points add`) |
| `ProficiencyFocusChangeEvent` | The focus changed: new focus, points added/removed/set, cleared at the top tier. | `getCharacter()`, `getBefore()`, `getAfter()` (empty = no focus), `getCause()` |
| `ProfileUpdateEvent` | A player's active profile changed (`/profile switch`). | `getPlayer()`, `getPrevious()` (empty when they had none), `getCharacter()` |
| `ProfileDeleteEvent` | A player deleted one of their profiles (`/profile delete`), after its data is gone (API 1.6.0). Never the active profile. | `getPlayer()`, `getCharacter()` (the deleted one) |
| `SkysongStatsReloadEvent` | `/ssreload` finished and the new files are in use (also when some files had mistakes and kept their old content). | nothing: look things up again |
| `InjuryAwardEvent` | An injury was given (again): `/injury award`, the API. | `getCharacter()`, `getInjury()`, `isNew()`, `getMessage()`: the award message already filled in (empty when the injury has none); `getCause()` |
| `InjuryRemoveEvent` | An injury was taken away. | `getCharacter()`, `getInjuryId()`, `getCause()` |
| `InjuryDiscoverEvent` | A character learnt an injury: by getting it, `/injury discover`, the API. Not by `/ssimport`. | `getCharacter()`, `getInjuryId()`, `getCause()` |
| `ConditionAwardEvent` | A condition started or changed level: given directly, or because an injury or condition now gives it. | `getCharacter()`, `getCondition()`, `getPreviousLevel()` (empty when it just started), `getCause()` |
| `ConditionRemoveEvent` | A condition stopped: its direct award was removed, or what gave it went. | `getCharacter()`, `getConditionId()`, `getCause()` |
| `AncestryChangeEvent` | A character's ancestry changed: /setup, `/ancestry set`, `choose`, `rechoose`, `remove`, the API. Its stat changes fire their own `StatChangeEvent`s. | `getCharacter()`, `getBefore()`, `getAfter()` (empty when it had or has none), `getCause()` |
| `StatShortNameChangeEvent` | The short name a stat shows changed because a plugin assigned or unassigned one, or disabled (API 1.5.0). A change in stats.yml comes with `SkysongStatsReloadEvent` instead. | `getStat()` (with the new short name), `getOldShortName()`, `getNewShortName()` |
| `DowntimeChangeEvent` | Downtime changed: add, remove, resetall, the API. | `getChange()`: `DowntimeChange(target, kind, before, after)` where `kind` is ADD/REMOVE/RESET and `target` names the player (global) or the character; `getCause()` |

`getCause()` says what made the change: `COMMAND`, `SETUP` (finishing /setup), `TRAINING`, `RELOAD` (/ssreload) or `API` (another plugin).

---

## The database

The database is **essential**. At startup the plugin connects to MySQL with the `database:` settings. If it can't, it logs:

> Unable to use the database DatabaseSettings[user@host:port/database]. SkysongStats needs it, so it is disabled. Check that MySQL is running and the database: section of config.yml, then restart the server.

and disables itself. Fix the settings or MySQL and **restart** (`/ssreload` does not reconnect).

### Tables

The plugin creates its tables itself.

| Table | Holds |
|---|---|
| `skysong_active_stats` | Each player's active profile. |
| `skysong_setup` | One row per profile: whether /setup is done. |
| `skysong_characters` | Character sheet fields per profile. |
| `skysong_downtime` | Global downtime per player. |
| `skysong_character_downtime` | Character downtime per profile. |
| `skysong_downtime_preferences` | Spending preference per player. |
| `ss_stat_values` | Base value per profile and stat id. |
| `ss_modifiers` | Modifiers per profile (target is a stat id or `max_<bar>`). |
| `ss_skill_xp` | XP per profile and skill id. |
| `ss_proficiency_tiers` | Tier per profile and proficiency id. |
| `ss_proficiency_focus` | The focus and its points, per profile. |
| `ss_injuries` | Current injuries per profile, with when each was given. |
| `ss_conditions` | Directly given conditions per profile, with their level. Given ones are never saved. |
| `ss_known_injuries` | Known injuries per profile, with when and how each was learnt. |
| `ss_plugin_characters` | Which characters belong to another plugin (an NPC plugin's NPCs), with the owning plugin's name. |
| `ss_ancestries` | The ancestry id per profile, and whether its choices are still to be made. |
| `ss_ancestry_adjustments` | Every adjustment a profile's ancestry put on its base stats (stat, amount, and `fixed` or `choice:<n>`), as it was on the day. Changing or removing the ancestry takes exactly these off again. |

Stats, skills, proficiencies, injuries, conditions and ancestries go through a small connection pool (HikariCP, 4 connections) that replaces connections MySQL drops, and are written by one background writer in order. A save that fails is logged as `Could not save a change: ...`. The `skysong_*` tables still use the older single connection, which the plugin pings every 5 minutes (you'll see `[Skysong Stats] Database pinged!` in the console).

The old tables from before the refactor, `skysong_stats`, `skysong_modifiers` and `skysong_skills`, are no longer created or read. Since Skysong is restarting, you can drop them if your database still has them.

---

## Skysong Special Items compatibility

SkysongStats reads the item tags of Skysong_Items through the **SkysongItems API**, the public API that Skysong_Items ships for other plugins. It never reads Skysong_Items' item data directly, so a change to how Skysong_Items stores its tags can't break it.

- A stat's `item-tags:` lists tags by their **tag id in Skysong_Items** (the name under `tags:` in its `config.yml`, or a tag another plugin registered there). For each tag the plugin asks Skysong_Items for the tag's value on each item in the player's inventory, times the stack size, added up (`sumInt` in the API). The sum is added to the stat's current value.
- `requires-charges: true` only counts items that still have charges left (charges above 0).
- A tag id Skysong_Items doesn't know, or a tag that isn't an int, adds 0.
- Other plugins can add their own containers (a backpack, for example) through the API's [`itemSources()`](#the-api-for-other-plugins). Their items are counted together with the inventory, for every stat with `item-tags:`, with no change to `stats.yml`.
- Counts are recalculated whenever the inventory changes, on join, on profile switch, and when a plugin with an item source says its container changed. They are never saved; they add on top of the saved base (so `/stats add arcrot 2` still stacks with Arcrot items).
- The tags must exist in Skysong_Items' `config.yml` under `tags:` with `type: "int"`. The defaults there are `arcrot`, `charged_arcrot` and `fictis`, which is what the default `stats.yml` uses.
- Skysong_Items is required (`depend:` in `plugin.yml`): the server won't enable SkysongStats without it.

To make a new item tag count towards a stat: add the tag in Skysong_Items' config (type int) and run `/si reload`, put it on items there, then add `- tag: <tag id>` under that stat's `item-tags:` in `stats.yml` and run `/ssreload`.

---

## How to make common changes

After each change run `/ssreload` and read the reply: if a file "has mistakes and was not reloaded", the console says exactly which line and why.

### Add a stat

Add an entry under `stats:` in `stats.yml`:

```yaml
  wis:
    name: "Wisdom"
    aliases: [wisdom]
    color: "<aqua>"
    baseline: 0
    setup:                # leave out to keep it off the /setup screen
      icon: BOOK
      slot: 13            # pick a free slot; move other stats if needed
      min: -3
      max: 4
      lore:
        - "<gray>Determines your character's insight"
```

Every existing character gets the baseline. It works at once in `/stats set wis 2`, `%skysongstats_wis%`, `{wis}` in formulas, and it appears at the bottom of `/stats` (via `stats.sheet-auto`) until you place it in `stats.sheet` of messages.yml with `{wis}` / `{wis_modifiers}`. Its permission nodes are `skysongstats.stat.wis.<action>`.

### Add a bar (for example Mana)

```yaml
  mana:
    name: "Mana"
    type: bar
    max: "20 + {foc} * 5"
    start: max
    commands:
      add: [restoremana]
      reduce: [spendmana]
```

`/restoremana 5 Steve` and `/spendmana 3` now exist. To give them their own texts, add `stats.mana.add` and `stats.mana.reduce` in messages.yml (copy `stats.hp.add` as a model). For a shield, add `shield: <stat>` and a `damage:` command.

### Change the height limits or the normal height

`stats.yml` → the height stat's `scale:`. For example, to allow up to 4 m: `max: 400`. Heights already set stay as they are; the new limits apply to the next command, and everyone's size is updated on `/ssreload`. To change what new characters start at, change its `baseline` (it must stay within `min` and `max`).

### Change a formula

Edit the bar's `max:`. For example, to make HP 50 + 12 per Con: `max: "50 + {con} * 12"`. After `/ssreload`, everyone's max changes; anyone now above the new max is brought down to it.

### Change /setup point-buy

`stats.yml` → `setup.points` and `negative-points`, and each stat's `setup.min`/`max`. Only profiles that haven't finished /setup are affected.

### Add a skill

Add it under `skills:` in `skills.yml`, add its id to a `book:` page, and (optionally) a `setup:` with a free slot 9-44. Existing characters get its `baseline` XP. LuckPerms nodes `skysongstats.skill.<id>.<level>` exist at once.

### Change skill levels

Edit `levels:`. XP stays the same; levels are recalculated from it, and LuckPerms nodes are updated for everyone online.

### Add a proficiency

```yaml
  shields: {name: "Shields", color: "<#e18048>", skill: martial, icon: SHIELD}
```

Every character starts it at the first tier. It appears on `/proficiency view` under its skill, on the /setup screen when the player has picks for that skill, and as `skysongstats.proficiency.shields.<tier>`.

### Change training costs

`proficiencies.yml` → `cost:` (second tier) and each tier's `extra:`. One proficiency can have its own `cost:`.

### Change starting proficiencies

`proficiencies.yml` → `setup.trained` (everyone starts Proficient in these), `setup.picks` (picks everyone gets) and `setup.skill-picks` (picks for choosing a skill at /setup).

### Change a message

Find the text in `messages.yml`, edit it, keep the `{placeholders}` listed in the comment above it, run `/ssreload`. To reset one message to its default, delete its line: it is written back with the default text.

### Translate the plugin

Translate every value in `messages.yml`, plus `name`, `lore` and `title` fields in `stats.yml`, `skills.yml` and `proficiencies.yml`. Ids stay as they are.

### Rename or remove something

- **Renaming a name** (`name:`) is always safe.
- **Changing an id** is like removing the old thing and adding a new one: the new id starts at its baseline, and the old id's saved data stays unused in the database. LuckPerms nodes and placeholders change with it.
- **Removing** a stat, skill or proficiency keeps its saved data in the database but stops using it. Check that nothing else names it: formulas, `shield:`, a skill's `book:` page, a proficiency's `skill:`. The reload tells you if something does.

---

## Things to know (quirks and leftovers)

- **`/statsreload`** is still listed in `plugin.yml` but does nothing (no code handles it). Use `/ssreload`.
- **`base_stats:`** in `config.yml` is unused (see [config.yml](#base_stats-unused)).
- **`/ssreload` checks two nodes**: the command's `skysongstats.ssreload` and `skysongstats.reload` inside it.
- **Command permissions** such as `skysongstats.stats` and `skysongstats.profile` are not declared in `plugin.yml`, so non-ops need them granted (see [permissions](#fixed-nodes-from-pluginyml)).
- **`/modifier` on yourself** only needs `skysongstats.modifier`; only acting on others has extra nodes.
- **Ops have every skill level and proficiency tier node** by default.
- **Stat, skill, modifier and proficiency commands** only target online players; downtime commands also work on offline ones.
- **The database ping** prints a line to the console every 5 minutes.
- **`docs/current-architecture.md`** describes the plugin *before* the refactors (its downtime section, data model, commands and permissions are out of date). Keep it as history; this manual is the current reference.

---

## Where things live in the code

All code is under `src/main/java/org/skysongdev/skysongstats/`; default files are under `src/main/resources/`.

| Part | Package / file |
|---|---|
| Startup, reload, wiring | `SkysongStats.java` (`onEnable`, `reloadSettings`) |
| Reading and checking stats.yml, skills.yml, proficiencies.yml, conditions.yml, injuries.yml, ancestries.yml | `definition/` (`*ConfigLoader`, `*Validator`; effects in `EffectModifierParser`, `GivenConditionsReader`, `ConditionLoops`) |
| Formulas | `formula/Formula.java` |
| Stat rules (actions, limits, shields, modifiers, effects) | `character/StatService.java`, `character/StatCalculator.java` |
| Skill XP rules | `character/SkillService.java` |
| Plugin characters (other plugins' NPCs) | `character/PluginCharacterService.java`, created and deleted in `SkysongStats.java` |
| Sheets as lines, shared by the commands and the API | `commands/stat/StatSheet`, `commands/character/CharacterSheetLines`, `commands/proficiency/ProficiencySheet`, `messages/SheetText`; `apiimpl/SheetRendering` |
| Proficiency rules (focus, training, tiers) | `character/ProficiencyService.java` |
| Injury and condition rules (awards, given conditions, known injuries) | `character/AfflictionService.java`, `character/ConditionResolver.java` |
| Ancestries: putting their adjustments on and taking them off, the no-stacking rule | `character/AncestryService.java`, `character/AncestryRules.java`; saved by `storage/SqlAncestryRepository.java` |
| The /setup ancestry list and choices page | `setup/AncestrySetupMenu.java`, `setup/AncestryChoicesMenu.java`, `setup/AncestryTexts.java`; the flow in `commands/setup/SetupCommand.java` |
| How injuries and conditions are shown (tags, announcement, lists) | `messages/AfflictionTexts.java`, `messages/AfflictionLists.java`, `messages/LineWrapper.java` |
| Ancestry placeholders and sheet tags | `messages/AncestryPlaceholders.java`, `messages/AncestrySheetTags.java` |
| /injury, /condition | `commands/affliction/` (menus drawn by `menu/`) |
| /ancestry and the pending choices prompt | `commands/ancestry/AncestryCommand.java`, `commands/ancestry/AncestryPrompt.java` |
| /ssimport chattweaks | `commands/misc/ImportCommand`, the import itself in `importer/` |
| Downtime rules | `service/downtime/DowntimeService.java` |
| Stat commands, /modifier, generated stat commands and permissions | `commands/stat/` |
| /skills, /proficiency, /downtime, /profile, /char, /setup, /ssreload | `commands/<name>/` |
| /setup screens | `setup/` |
| LuckPerms skill nodes / proficiency nodes | `skill/`, `proficiency/` |
| Messages | `messages/Messages.java`, `messages/MessagesFile.java` |
| Placeholders | `placeholders/` |
| Height: reading/writing metres and feet, the player's scale | `height/` (`HeightText`, `HeightScaler`), `definition/HeightScale.java` |
| Public API for other plugins | `api/src/main/java/org/skysongdev/skysongstats/api/` (what other plugins see), `apiimpl/` (how SkysongStats answers it) |
| Events | `api/src/main/java/org/skysongdev/skysongstats/api/event/` |
| Database: stat, skill, proficiency tables | `storage/` |
| Database: profiles, setup, characters | `database/Database.java` |
| Skysong item tags | `items/` (`SkysongItemsTagReader` is the only class that calls the SkysongItems API; `ItemSourceRegistry` holds the other plugins' item sources) |
| Join handling, shift right click | `listeners/` |
