# Blue Archive Plushies Plus

**English** · [简体中文](README_ZH.md)　|　[Player guide](docs/PLAYER_GUIDE.md#english) · [Changelog](CHANGELOG.md) · [Credits](CREDITS.md)

**Minecraft Java 1.21.1 · NeoForge 21.1.x · Java 21 · 1.0.0-rc.1**

<a id="english"></a>

Sew a plush of your favorite student, wear it as a hat or let it dance beside a jukebox. Register it as a companion and the SCHALE Tablet will remember the day you met, the places you explored and the times your plush saved you.

![Plushies on the riverbank in an earlier build. Scale and materials have since changed.](docs/media/riverbank.png)

| Mod information | Details |
|---|---|
| Mod ID | `blue_archive_plushies_plus` |
| Features | Unofficial Blue Archive fan mod for decorating, collecting, companionship and multiplayer gifts |
| Collection | 26 students from 4 schools, 34 designs: 27 learned with blank patterns and 7 discovered through play |
| Requirements | Minecraft Java 1.21.1, Java 21, NeoForge 21.1.x (tested on 21.1.268) |
| Installation | Same mod version on client and server. JEI is optional. |
| Languages and assets | English, Simplified Chinese, Japanese and Korean. Models and textures are included. Regular builds contain no character recordings. |

[Download RC.1 JAR](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/releases/download/v1.0.0-rc.1/BlueArchivePlushiesPlus-neoforge-1.21.1-1.0.0-rc.1.jar) · [Pre-release notes and checksum](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/releases/tag/v1.0.0-rc.1)

> **Release candidate under testing.** Replace any older BAPP JAR in `mods` on both client and server with this same build. Studio and voice packs are optional. Back up the whole world first. Use a fresh world or an isolated schema-3 copy. Beta.1 schema-2 companion ledgers cannot be upgraded directly. For rollback, restore the matching mod and world backup together, including player data, dimensions and transfer journals. See the [technical review](docs/BETA_REVIEW.md).

**RC.1 · Variant events.** All 34 designs and the eight default unlocks are unchanged. Content authors can [configure additional actions and conditions](docs/STUDIO_UNLOCKS.md) such as riding a minecart at night. The regular JAR works without recordings. For local tests, use it with an [optional voice ZIP](docs/VOICE_PACK.md) **or** install the voiced JAR alone. See [local build instructions](docs/development.md#local-integration-build).

<details>
<summary>For content creators: variant events and safe edits</summary>

The mod-side tools work on [Content 1.0 snapshots](docs/STUDIO_CONTENT.md). Use the [event editor](docs/STUDIO_UNLOCKS.md) to combine conditions for pressing a plush, or [preview a design edit](docs/STUDIO_LIFECYCLE.md) to see which variants, translations and shared assets it affects. Hide a design to pause crafting temporarily. Archive it to keep its registered ID after removing its original assets.

These are command-line tools, not a bundled Studio interface. Changes require a reviewed build and a restart on both ends.

</details>

## Contents

| I want to… | Go to |
|---|---|
| Get started | [Your first plush](#start) · [Items and recipes](#recipes) · [Ordinary or companion?](#types) |
| Collect every design | [All 34 designs](#catalogue) · [Interactions and dancing](#play) · [Tablet and voices](#tablet) |
| Raise a companion | [Profiles and bond](#companions-and-memories) · [Buffs and totems](#upgrades) · [Special memories](#memories) |
| Play on a server | [Gifts and recovery](#mail) · [Settings and commands](#server) · [FAQ](#faq) |
| Find more information | [简体中文](README_ZH.md) · [Build from source](#guides) · [Asset credits](CREDITS.md) |

<a id="start"></a>

## Installation and your first plush

Put one mod JAR in your instance’s `mods/` folder. Remove the old version when updating. Don’t install the source ZIP or load two builds of the same version. To compile a JAR yourself, see [Build from source](#guides).

**Optional: JEI** — Click the sewing station’s title bar to look up its recipes. The station works without JEI. Starting with `1.2.0-beta.2`, BAPP accepts any installed JEI version and skips its recipe integration if the necessary APIs are missing. JEI’s own dependencies still apply. See [compatibility notes](docs/COMPATIBILITY.md).

![Digital Sewing Station crafting grid and materials](docs/media/first-stitch.svg)

**Shopping list for your first ordinary plush:** With a crafting table and default recipes, gather 2 iron ingots, 1 redstone dust, 3 planks, 1 paper, 5 string and 2 wool. One string goes into the pattern and the other four go into the plush.

![Learn a pattern, sew Shiroko and take the finished plush](docs/media/workshop.png)

*The bilingual diagrams use offline renders of the mod’s models, scaled for clarity. They are not screenshots of the game interface.*

1. **Craft a sewing station.** Place two iron ingots in the top-left and middle-left slots, one redstone dust in the middle-right slot, and three planks along the bottom row (any mix of wood types works). Place the station and right-click it.
2. **Learn a pattern.** Leave the work slot empty, choose a standard design, and select **Learn**. Every standard design, including your first, needs one blank pattern, crafted shapelessly from one paper and one string. Learned patterns are reusable.
3. **Sew.** By default, keep two wool of any colors (mixed colors are fine) and four string in your main inventory or hotbar, per plush. Use − / + for a batch of 1–16 ordinary plushies or toggle to make a single companion. Servers can customize materials per design. Check the displayed cost: the station takes materials for the whole batch at once. Take the finished plush out of the work slot to sew another, or leave a companion there for upgrades. If you close the screen, the plush returns to your inventory or drops nearby if it does not fit.

For example, once you know Shiroko’s pattern, set the quantity to 2 and bring 4 wool and 8 string for a pair of decorations. To send them as formal gifts, register each as a companion and prepare a gift box for each one.

<a id="recipes"></a>

## Items and recipes

The station and slate have shaped recipes. Other craftable items in this table are shapeless. Add `blue_archive_plushies_plus:` before each ID in commands.

| Item | Ingredients | Use |
|---|---|---|
| [Digital Sewing Station](src/main/resources/data/blue_archive_plushies_plus/recipe/sewing_station.json) `sewing_station` | 2 iron ingots, 1 redstone dust, 3 planks | Learn patterns, sew, upgrade and charge |
| Blank Pattern `blank_pattern` | 1 paper, 1 string | Learn one pattern or craft a tablet |
| SCHALE Tablet `schale_tablet` | 1 book, 1 blank pattern | Browse profiles, manage companions, send gifts and recover lost items |
| Plush Gift Box `gift_box` | 2 paper, 1 string | Consumed when you send a gift |
| Pose Pin `pose_pin` | 1 iron nugget, 1 lapis lazuli | Lock or release a pose. Reusable. |
| Dance Cue Slate `action_controller` | 1 lapis lazuli, 2 amethyst shards, 1 copper ingot, 1 string | Select or replay an action |
| Bond Stamps (+ / −) | No survival recipe | [Testing only](#server). Changes actual bond points. |

**Dance Cue Slate crafting grid** ([recipe file](src/main/resources/data/blue_archive_plushies_plus/recipe/action_controller.json)):

| Left | Center | Right |
|:---:|:---:|:---:|
| — | Lapis lazuli | — |
| Amethyst shard | Copper ingot | Amethyst shard |
| — | String | — |

<a id="types"></a>

## Ordinary plushies and registered companions

| Feature | Ordinary plush | Registered companion |
|---|---|---|
| Sewing | Default mode, 1–16 at a time | Companion mode, one at a time |
| Stacking | Up to 16 of the same design with matching components | Unique serial, never stacks |
| Placing, wearing, squeezing and dancing | Yes | Yes |
| Discovering variant patterns | Yes | Yes |
| Personal bond, memories and location | No | Available to the registered holder |
| Buffs, totem charges and formal gifts | Register first | Yes |
| Lost items | Normal item rules, including fire and despawning | Conditional protection, not guaranteed recovery |

**Adoption:** Put an ordinary plush in your offhand, then open **My companions → + Adopt offhand plush**. Each confirmation registers one plush. Leave a free inventory slot when splitting a stack. The rest stay ordinary. You can register another without reopening the tablet. Registration does not invent a maker or crafting date.

![Hold Hoshino in your offhand and register her with the tablet](docs/media/adoption.png)

**Collection history and pattern knowledge are tracked separately.** Sewing a plush, accepting a formal gift or registering it with the tablet records it in your collection. Ordinary plushies never get an ID just by being carried. Gifts do not teach the pattern. Learning a pattern alone does not count as collecting the plush. Previously learned patterns stay valid.

<a id="catalogue"></a>

## All 34 designs

**Profiles belong to students, patterns and collection entries to designs, and bond to a player and an individual plush.** Two Hoshino plushies can have different bonds even though you learned the pattern only once. Eight variants share a base student’s profile. Beena shares Hina’s profile but has a separate pattern.

“Pattern” costs one blank pattern with an empty work slot. Press a placed base plush with an empty main hand. Holding works in either hand; biome and minecart checks run once per second. No companion registration is required. The plush and offhand item are not consumed. Learned patterns stay unlocked. The two Hoshino designs unlock separately. Suggested buffs are optional.

<details>
<summary>Show all 34 designs, item IDs, unlock methods and suggested buffs</summary>

| School | Design | ID | Unlock | Suggested buff |
|---|---|---|---|---|
| Abydos | Shiroko | `shiroko` | Pattern | Speed |
| Abydos | Hoshino | `hoshino` | Pattern | Resistance |
| Abydos | Hoshino-Wandering | `hoshino-wandering` | Hold Hoshino in 3 distinct biomes | Resistance |
| Abydos | Hoshino-Classic | `hoshino-classic` | Press dancing Hoshino | Resistance |
| Abydos | Serika | `serika` | Pattern | Haste |
| Abydos | Nonomi | `nonomi` | Pattern | Strength |
| Abydos | Ayane | `ayane` | Pattern | Night Vision |
| Abydos | Ayane-II | `ayane-ii` | Press Ayane with an empty map in the offhand | Night Vision |
| Gehenna | Hina | `hina` | Pattern | Strength |
| Gehenna | Beena | `beena` | Separate pattern | Strength |
| Gehenna | Mutsuki | `mutsuki` | Pattern | Invisibility |
| Gehenna | Mutsuki-II | `mutsuki-ii` | Press Mutsuki with a firework rocket in the offhand | Invisibility |
| Gehenna | Haruka | `haruka` | Pattern | Fire Resistance |
| Gehenna | Kayoko | `kayoko` | Pattern | Invisibility |
| Gehenna | Aru | `aru` | Pattern | Strength |
| Gehenna | Aru-Shocked | `aru-shocked` | Hold Aru within 8 blocks of an explosion | Strength |
| Gehenna | Ako | `ako` | Pattern | Absorption |
| Gehenna | Chinatsu | `chinatsu` | Pattern | Regeneration |
| Gehenna | Iori | `iori` | Pattern | Night Vision |
| Millennium | Yuuka | `yuuka` | Pattern | Haste |
| Millennium | Yuuka-Motors | `yuuka-motors` | Ride a minecart holding Yuuka | Haste |
| Millennium | Koyuki | `koyuki` | Pattern | Luck |
| Millennium | Koyuki-Ice | `koyuki-ice` | Stand in powder snow and press Koyuki | Luck |
| Millennium | Rio | `rio` | Pattern | Haste |
| Millennium | Noa | `noa` | Pattern | Night Vision |
| Millennium | Toki | `toki` | Pattern | Speed |
| Millennium | Asuna | `asuna` | Pattern | Jump Boost |
| Millennium | Karin | `karin` | Pattern | Strength |
| Millennium | Neru | `neru` | Pattern | Strength |
| Millennium | Akane | `akane` | Pattern | Haste |
| Arius | Atsuko | `atsuko` | Pattern | Health Boost |
| Arius | Saori | `saori` | Pattern | Water Breathing |
| Arius | Hiyori | `hiyori` | Pattern | Slow Falling |
| Arius | Misaki | `misaki` | Pattern | Regeneration |

</details>

<a id="play"></a>

## Placing, squeezing and dancing

<img src="docs/media/squeeze.gif" width="35%" alt="Squeezing Shiroko"> <img src="docs/media/dance.gif" width="61.6%" alt="Plushies dancing together">

*Left: Shiroko bends sideways and springs back. Right: three plushies dance to the same music.*

| Want to… | How it works |
| --- | --- |
| Squeeze one by hand | Hold Use while holding the plush. It randomly squashes vertically or bends left or right, then springs back when you let go. |
| Press a placed plush | With your main hand empty, hold Use on a placed plush. It compresses to roughly two-thirds of its height and **stays compressed** until you release the button, look away, or open a screen, then bounces back. Other players see the motion too. |
| Place or pick up | Right-click a solid support surface or the top of a dry bottom slab to place it. To pick one up, keep your **main hand empty**, sneak, and right-click. Your off hand may still hold an item. |
| Wear it | Put it in the helmet slot. A companion can supply its installed buff if neither hand has an active one. Wearing it grants no armor, totem protection or dancing. |
| Pose Pin | Combine one iron nugget and one lapis lazuli. Use the reusable pin on a placed plush to keep its current facing and relax to normal size. It stops dancing but still responds to squeezes. Pin it again to resume. The lock survives pickup. |
| Dance together | Play a record within 16 blocks, or trigger a note block at least three times in a row. Plushies sharing the same music source spin and bounce in sync; ones placed later join in too. Place them facing the same direction for a matching line-up. |
| Optional music mods (1.1 beta only) | Try a NetMusic player or broadcasting megaphone, or an Iam Music Player Renewed boombox, within 16 blocks. Plushies use a fixed beat while the server reports playback. This counts for music conditions. Specific disc requirements still need the named record. The RC.1 download above predates this feature. |

**Not dancing to a note block?** A chord counts as one pulse. Space the pulses 2–24 game ticks apart (0.1–1.2 seconds at 20 TPS). Try three pulses half a second apart. Check the Pose Pin, distance and client setting `musicDance`. Turn off `musicRotation` to keep the bounce without the spin.

### Dance Cue Slate

![Select a motion, replay it and pin the pose](docs/media/cue.png)

- **Select:** Hold the slate in your main hand and right-click a placed plush. Left-click or press Enter to confirm, or right-click or press Esc to cancel. The wheel has eight slots by default, with a scrollable list for extra actions.
- **Play and replay:** Every design has the default dance. Haruka and Rio each have a special one-shot action in regular builds. It plays immediately without music, then the plush resumes dancing or resting. Sneak-use to replay.
- **Save a choice:** With one plush in your offhand, use the slate in the air. This only saves the selection. Trigger the one-shot manually after placing the plush. Pinning it interrupts the action.

<a id="tablet"></a>

## SCHALE Tablet

This development build uses `blue_archive_plushies_plus:schale_tablet` without migrating older tablets. Back up the entire test world first. Old tablets may disappear. Craft a replacement with one book and one blank pattern. Update clients and servers together.

Right-click with the tablet to open the home screen. Press Esc to go back one screen or to close the tablet from home.

| Icon | App | What you can do |
|:---:|---|---|
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/roster.png" width="54" alt="Roster"> | **Roster** | Filter by school, favorites, collection status or variant. Open profiles and voice clips. |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/partners.png" width="54" alt="My companions"> | **My companions** | Adopt an offhand plush, star or locate a companion, and check bond, memories and gifts. |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/compose.png" width="54" alt="Send a gift"> | **Send a gift** | Pick an online recipient, choose a ribbon color and write a note. |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/office.png" width="54" alt="Mail & returns"> | **Mail & returns** | Accept, return or withdraw gifts. Check lost items and pending returns. |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/goals.png" width="54" alt="Progress"> | **Progress** | Open the vanilla advancements screen and find **Days Together**. |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/preferences.png" width="54" alt="Settings"> | **Settings** | Configure voices, particles, notifications, render distance and more. |

### Roster and student profiles

Search by name or ID. Use the mouse wheel or arrows to browse pages. Drag the large preview to rotate it and right-click to reset. Select a related design to see another version of the same student. Favoriting a design in the roster is separate from starring an individual companion.

| Page | Access | Controls |
|---|---|---|
| Profile | No collection required | Open Details. Scroll continuously with the wheel, ↑/↓ or scrollbar. Page Up/Down moves by a screen; Home/End jumps to either end. |
| Voices | Collect the design. No companion registration required. | Change categories with the arrows, turn pages with the wheel or Page Up/Down, and press Space to play or stop. Up to 30 clips per design. |
| Both | — | Use ←/→ to switch students and Esc to return. Captions use the selected language. Older packs without translations play without captions. |

### Ambient voices

Regular builds contain no recordings. With matching voice resources installed, only you hear your equipped plushies’ automatic lines. The first matching voice pool wins, in order: main hand, offhand, helmet. Plushies in your backpack do not trigger lines. Opening a screen or previewing a clip pauses new automatic lines.

| Event | Conditions and timing at 20 TPS |
|---|---|
| Idle chatter | Randomly every 90–150 seconds by default. Choose 180–300 seconds, 30–60 seconds or off. Pauses near monsters. |
| Encounter | A visible, non-allied monster within 10 blocks. A new approach requires at least 5 seconds clear of monsters. Cooldown: 45 seconds. |
| Eating | Finish eating; interrupted meals do not count. A regular eating line takes priority. If unavailable, a moving player can trigger a moving-meal line. Cooldown: 30 seconds. |

Timers are shared across equipment slots and designs. Playback starts a 10-second quiet period. Turning off idle chatter leaves encounter and meal lines enabled unless you also disable `voiceEvents`.

## Companions and memories

Open **My companions** on the tablet. Search by name, nickname or serial, sort by recency, bond, time together or first meeting, and filter carried or previously gifted companions. **Profile** shows personal and lifetime history. The serial appears once, in the profile, and can be hidden, shortened or shown in full. Copying always uses the full UUID. **Memories** lists milestones by in-game day. Hover over one to see its condition. The tablet prioritizes carried companions and loads records in batches of 64. Keep paging to access later records. The service desk also supports paging across batches. Older plushies get an ID when acquired. Unknown crafting details appear as a dash.

**Ownership** · Only the current registered holder can locate or unlink a plush. Accepting a gift or registering the offhand plush when permitted transfers that authority. Carrying or placing a plush does not. Previous holders can still read, star or clear their own history.

**Stars and the home screen:** Starred companions appear first. The first starred companion appears on the home screen.

### Building bond

Bond is personal to each player and individual plush. It does not decay. These base rates exclude first-time memories and other bonuses.

| Where the plush is | Bond per minute |
| --- | ---: |
| Either hand or worn on your head | 2 |
| Another hotbar slot | 1 |
| Your registered companion placed within 8 blocks, up to eight at once | 0.5 |
| Main inventory or storage | 0 |

| Bond level | 1 | 2 | 3 | 4 | 5 |
|---|---:|---:|---:|---:|---:|
| Points required | 0 | 100 | 350 | 900 | 2,000 |
| Highest possible buff tier | I | I | II | II | III |

Squeezing gives 2 extra points at most once a minute. Music gives 3 extra points at most once every five minutes. A successful totem rescue earns 50 points. Carrying a companion into a new dimension other than the Overworld earns 30 points the first time it is recorded. First-time memories can add more. At the base rate, holding a companion for 50 minutes earns 100 points.

Profiles offer two management actions. **Clear personal record** resets the current player's bond, memories and companionship statistics while keeping the plush, buffs, serial, maker details and gift history. Picking up the plush or interacting with it later starts a fresh personal record. Its maker and crafting date remain available from the shared history.

**Unlink** requires the registered holder to keep the original in the offhand and confirm twice. A paid buff (even disabled), a charge, pending custody or a conflict blocks unlinking. The plush becomes ordinary and keeps its custom name. Its old ID, bond and shared history become inaccessible. Registering again starts fresh with a new ID. If the plush is lost, you can clear your record but cannot remotely destroy or replace the item.

<a id="upgrades"></a>

## Buffs and totem protection

Leave a companion in the sewing station’s work slot to choose its upgrades. New plushies start with **no held buff and no charge**.

| Upgrade | Cost | Effect |
| --- | --- | --- |
| Install a buff | 1 amethyst shard and 2 string the first time per plush | Choose one of 14 effects. Switching, disabling and re-enabling are free. |
| Totem charge | 1 Totem of Undying per charge | Stores one guard, at most one at a time. While held, it automatically blocks one fatal hit that a vanilla totem could prevent, consumes the charge, and keeps both the plush and its buff. You can also hold the plush and a totem in opposite hands and sneak-use in the air to charge it. |

**Buff priority: main hand → offhand → helmet.** Only the first usable buff applies. Effects do not stack, and a higher-level companion does not automatically take priority. Placed plushies, item frames, storage and ordinary backpack slots give no buffs.

| Maximum tier | Available effects |
|---|---|
| III | Speed, Haste, Luck, Jump Boost |
| II | Resistance, Strength, Absorption, Regeneration, Health Boost |
| I | Invisibility, Fire Resistance, Night Vision, Water Breathing, Slow Falling |

**Example:** A Shiroko with Speed at bond level 3 gives Speed II in the helmet slot. Hold a companion with Night Vision in your main hand and you get only Night Vision I from your plushies. Disable its buff to bring back Speed II. After a gift, the recipient’s own bond determines the tier.

**Only your hands count for totem protection.** A vanilla totem is used first. If both hands hold charged plushies, the main hand takes priority. A rescue consumes one charge, keeps the plush and buff, sets health to 1 point (half a heart), and grants Regeneration II for 45 seconds, Absorption II for 5 seconds and Fire Resistance I for 40 seconds. Damage that bypasses invulnerability, such as the void, cannot trigger a rescue. A charged plush worn as a hat cannot save you.

<a id="memories"></a>

## Advancements and special memories

Open **Progress** on the tablet for vanilla advancements. Collection milestones count 5, 15 and 34 distinct designs. Each companion tracks time together at 1, 10 and 100 hours, and travel at 1, 10 and 100 km. A nearby placed companion earns time but not travel distance.

<details>
<summary>Reveal eight special memory conditions (spoilers)</summary>

Use companions registered to you. “Equip” means either hand or the helmet slot.

| Memory | How to unlock it |
|---|---|
| Nap Time | Equip any Hoshino design and right-click a bed during the day in a dimension where beds work. |
| Within Budget | Equip any Yuuka design and trade with a villager. |
| Wolf Friends | Equip Shiroko and tame a wolf. |
| Double Freeze | Enter powder snow with Koyuki-Ice in the hotbar, either hand or the helmet slot. |
| Mini Festival | Have at least five of your unpinned companions dancing to music at the same time within 8 blocks of you. |
| Witnesses | Equip a companion and be less than 128 blocks from the Ender Dragon when it dies. |
| Five Miracles | Have the same companion save you five times. |
| On Day One | Have a companion save you on the in-game day you first met. |

</details>

<a id="mail"></a>

## Gifts and lost items

### Sending a gift

![Gift box in inventory, companion in offhand and tablet in main hand](docs/media/parcel.gif)

1. Craft a **Plush Gift Box** shapelessly with two paper and one string. Hold the tablet in your main hand and a companion registered to you in your off hand. Keep the box in your inventory.
2. Choose **Send a gift**, enter an online player's username, add up to 80 characters and choose a ribbon color. Confirm twice. Sending consumes the box even if the parcel is returned. The server stores the original plush.
3. Open **Mail & returns** to claim, decline or withdraw an unclaimed gift. Leave a free inventory slot. Each recipient can have up to 24 incoming gifts. Serial, charge, upgrades and maker details survive transfers. Each player's bond stays personal. **My companions → Gifts** shows the eight latest exchanges you participated in. Reuniting with a companion unlocks a memory.

**Example:** Letting a friend carry a plush does not transfer the right to locate it. Accepting a formal gift does. The plush keeps its charge, but the two players’ bond scores are never added together.

### Finding a missing companion

1. **Check the type.** Ordinary plushies have no locator or recovery service. Check the last known position, inventory, ender chest, frames and containers.
2. **Locate** · Choose a companion and select **Profile → Locate** to search within 64 blocks in the same dimension for up to 60 seconds. The HUD shows the inventory location or nearby world coordinates and distance. It checks item frames, nearby players, mob equipment and readable storage subject to depth and size limits. Your ender chest, cursor, the service desk and queued returns have separate status messages. Open your inventory or the matching chest to see the highlighted slot. Recovering the plush ends the search with a brief confirmation. Unloaded chunks, offline inventories and third-party storage networks are not searched.
3. **Check Mail & returns.** By default the registered holder can claim an expired drop for free. Void losses and eligible max-bond death drops enter the automatic return queue. Free up inventory space and revisit the indicated death location if the area is unloaded.
4. **Recovery** · Only actual stored items can be returned. A last sighting or journal entry cannot recreate a lost plush. Conflicting copies are put on hold. Check chests, graves, offline inventories and storage networks. Give an operator the full UUID. Back up the entire world before intervention; never roll back player files separately.

Companion drops resist fire, lava, explosions and cacti. Recovery is not guaranteed after deliberate destruction, third-party removal or a partial rollback. If a grave or inventory restoration mod handles deaths, consider turning off `keepMaxBond` to avoid two systems taking custody.

<a id="server"></a>

## Settings and commands

<details>
<summary>Server options and bond testing stamps</summary>

Server options (both on by default): `allowCompanionRegistration` controls companion sewing and registration of unowned plushies, not existing companions; when disabled, creative placement in the world or in an item frame keeps the original identity on display and leaves an ordinary plush in hand. Turning off `detailedCompanionHistory` pauses new shared dimension records and adventure dates. Time and distance belong to each player's profile, not the world ledger. New gifts count without storing letters in history; previous letters are hidden, not erased. Personal bond progress and custody receipts remain.

**Servers** allow free exchange by default. Enable `bindOwner` to limit direct pickup, use, pinning, retrieval and breaking to the holder. Formal gifts still transfer ownership. This does not secure land or third-party logistics. Use `keepMaxBond` for level 5 death protection and `autoReturnExpired` for automatic expiry returns. Cleaners supporting item tags can whitelist `#blue_archive_plushies_plus:plushies`.

**Bond testing stamps** are disabled by default. Enable them in the tablet's **Settings**. Creative singleplayer can use them directly once enabled. Dedicated servers still require permission level 2 by default. Turning off the operator requirement lets any player holding a stamp change bond, so reserve that for trusted test environments.

The positive and negative bond stamps are reusable bond testing tools with no recipes, available through creative inventory or commands. Hold a stamp in the main hand and one companion registered to you in the offhand. Right-click in the air to add or remove 1 bond point, or sneak to adjust 100 points. These tools change the player's actual bond with that plush, so use a test world.

</details>

<details>
<summary><strong>Creative commands</strong></summary>

```mcfunction
/give @s blue_archive_plushies_plus:sewing_station
/give @s blue_archive_plushies_plus:blank_pattern
/give @s blue_archive_plushies_plus:schale_tablet
/give @s blue_archive_plushies_plus:gift_box
/give @s blue_archive_plushies_plus:pose_pin
/give @s blue_archive_plushies_plus:bond_test_plus
/give @s blue_archive_plushies_plus:bond_test_minus
/give @s blue_archive_plushies_plus:action_controller
/give @s blue_archive_plushies_plus:hoshino
```

</details>

<details>
<summary>Client settings and defaults</summary>

Open **Mods → Blue Archive Plushies Plus → Config**.

SERVER: `allowCompanionRegistration=true`, `detailedCompanionHistory=true`, `bindOwner=false`, `keepMaxBond=true`, `autoReturnExpired=false`.

COMMON (bond testing): `enableBondTools=false`, `bondToolsRequireOp=true`.

`config/blue_archive_plushies_plus-client.toml`

| Setting | Default | Purpose |
|---|---|---|
| `voiceVolume` | `0.85` | Voice volume from 0 to 1 |
| `voices` | `true` | Character voices |
| `voiceRate` | `NORMAL` | Idle chatter interval (seconds at 20 TPS): `OFF` off, `RARE` 180–300, `NORMAL` 90–150, `FREQUENT` 30–60 |
| `voiceEvents` | `true` | Encounter and finished-meal lines, independent of idle chatter |
| `musicDance` | `true` | Music dance |
| `musicRotation` | `true` | Disable spin for bounce only. The pin still stops all dance motion. |
| `sideSqueeze` | `true` | Random sideways squeeze |
| `musicParticles` | `true` | Dancing notes and stars |
| `musicParticleDensity` | `STANDARD` | LIGHT, STANDARD, LIVELY |
| `musicParticleDistance` | `24` | Music particle range (4–64 blocks) |
| `musicParticleLimit` | `12` | Shared live music particle limit (1–48) |
| `rescueParticles` | `true` | Rescue star ring |
| `rescueParticleCount` | `16` | Rescue burst count (2–48) |
| `particleSize` | `1.0` | Particle scale (0.5–2) |
| `plushRenderDistance` | `64` | Render distance (16–128 blocks) |
| `fullDanceDistance` | `128` | Standard dance updates once per tick beyond this distance (8–128 blocks) |
| `bondNotices` / `anniversaryNotices` | `true` | Independent bond and anniversary notices |
| `noticeDuration` | `1.0` | Notice duration multiplier (0.5–3) |
| `partnerSort` | `RECENT` | Default partner order (RECENT, BOND, TIME, MET) |
| `partnerCarriedOnly` / `partnerSentOnly` | `false` | Default filters for carried and previously sent partners. Both apply if enabled. |
| `partnerSerialDisplay` | `SHORT` | Profile ID: HIDDEN, SHORT, FULL |
| `companionLocateEffect` | `true` | Locator outlines and slot highlights |
| `companionLocateHud` | `true` | Locator HUD |
| `favorites` | `[]` | Local favorite IDs |

</details>

<details>
<summary>Diagnostics, recovery and ledger maintenance (permission level 3)</summary>

Back up the whole world, load the last known area and ask the relevant players to come online. Changes are logged. Always verify ownership and physical copies yourself.

- `/bapp inspect <uuid>`: check registration, hold reason, custody and journal status without issuing an item.
- `/bapp reconcile <online_player> <uuid> confirm`: have the player hold the only trusted original in their offhand to verify registration and receipt. This can also verify a single item held by the desk or return queue, or clear an identical queued copy after a grave mod returned the original.

**Save maintenance** — Update both sides together. Back up the entire world including player files, dimensions and `data/blue_archive_plushies_plus_journal/`. Roll back the matching world and binary together. Archived designs keep their original IDs and a common appearance; they cannot be crafted. All 34 current designs are still active.

With permission level 3, use `/bapp storage status` for counts, `audit` for receipt and custody inconsistencies, and `cleanup preview` then `cleanup confirm` for empty queues. Back up first. These commands do not scan offline inventories or create items.

</details>

<a id="faq"></a>

## FAQ

| Question | What to check |
|---|---|
| Why can’t I sew with enough materials? | Empty the work slot, learn the pattern and keep enough materials for the whole batch in the main inventory or hotbar. Check for server recipe changes. |
| Why can’t I make another copy of a gift? | Collecting a design does not teach its pattern. Check the [catalogue](#catalogue). |
| Why did my hat give a buff but not save me? | A rescue needs a charge and a plush in either hand. The helmet slot only supplies buffs. |
| Why did adoption fail? | Leave room for a split stack and check server registration settings. Check whether it succeeded before reopening the tablet to refresh the offhand preview. |
| Why are unlocked voices silent? | Unlocking only checks collection progress. Regular builds have no recordings. With matching resources, check voice settings, volume and category. |
| What if a claim, record reset or unlink request gets no reply? | Check the actual item and profile first. Do not repeat irreversible actions. Ask an operator to inspect the ledger if needed. |
| Can I change sewing costs? | See the [custom ingredient contract](docs/RESOURCE_CONTRACT.md#自定义缝制材料). Avoid ingredients that can hold other items in this build. |

<a id="guides"></a>

## Build from source

Use JDK 21 and run the wrapper from the project root. The regular JAR will be in `build/libs/`.

| Windows | macOS / Linux |
|---|---|
| `.\gradlew.bat build` | `./gradlew build` |

[Source layout](docs/ARCHITECTURE.md#layout) · [Development and tests](docs/development.md) · [Compatibility](docs/COMPATIBILITY.md) · [Design IDs](src/main/resources/bapp/plushies.json) · [Resource contract](docs/RESOURCE_CONTRACT.md) · [Project status](docs/DEVELOPMENT_STATUS.md)

## Credits and disclaimer

Original plush models and textures are by the [NKYS plush team](https://x.com/hitoriyama_san). This is an unofficial fan project; Blue Archive and its characters belong to their respective owners. Please respect the original asset terms.

Regular builds exclude character recordings. See [voice sources and disclaimer](CREDITS.md) and [student profile sources](docs/STUDENT_SOURCES.md). [Optional voice ZIP: installation and removal](docs/VOICE_PACK.md).

[Back to top](#blue-archive-plushies-plus) · [简体中文](README_ZH.md)
