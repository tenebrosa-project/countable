# Countable

[![Release](https://img.shields.io/github/v/release/tenebrosa-project/countable?label=version)](https://github.com/tenebrosa-project/countable/releases)
[![Build](https://github.com/tenebrosa-project/countable/actions/workflows/build.yml/badge.svg)](https://github.com/tenebrosa-project/countable/actions/workflows/build.yml)
[![License](https://img.shields.io/github/license/tenebrosa-project/countable)](LICENSE)
[![CurseForge](https://img.shields.io/badge/CurseForge-Download-orange?logo=curseforge)](https://www.curseforge.com/minecraft/mc-mods/countable)

A NeoForge 1.21.1 library mod for items that stack without an explicit limit. It adds no content by itself. The mod stores the real amount in the `countable:amount` data component (`long`) while keeping the vanilla item stack count at `1`, letting a single stack represent very large quantities.

[Changelog](CHANGELOG.md)

## Overview

This README assumes Countable is already installed (as a mod in-game, or as a dependency in your development environment).

### Features

- Tag-based support: any item in `#countable:countable` becomes countable (including vanilla items).
- Optional base class for your own items: `CountableItem`.
- A `long`-backed amount stored in `countable:amount` (vanilla stack count stays `1`).
- Common inventory/menu interactions adapted for countable stacks (pickup merge, clicks, drag, double-click collect, shift-click).
- Dropped countable item entities can merge.
- Compact amount overlay on item icons and a tooltip with the full amount for large values.
- `/countable give` command (vanilla `/give` is limited for `maxStackSize=1` items).

## Requirements

- Minecraft `1.21.1`
- NeoForge `21.1.268+`
- Must be installed on both the server and the client, with matching item/tag behavior for consistent results.

## Usage

### Commands

```mcfunction
/countable give <targets> <item> <amount>
/countable give <targets> <item> <amount> <limit>
```

- Requires permission level 2 (same level as typical give commands).
- The target item must be countable (for example by being in `#countable:countable`).
- `<limit>` sets a per-stack limit (in units) for the created stacks. Example: `/countable give @s minecraft:arrow 250 100` creates arrow piles of at most 100.

## Data-driven customization

### Tags

Add items to `data/countable/tags/item/countable.json` (in a datapack or in your mod resources):

```json
{
  "replace": false,
  "values": [
    "minecraft:arrow",
    "mymod:coin"
  ]
}
```

After changing tags/data, use `/reload` as usual. Placing an item in this tag makes it countable without changing its class.

### Hard stack limits (`countable/stack_limits.json`)

A per-item hard cap on units in one stack, declared in JSON. It does not live on the stack (no component),
so it applies to every stack of the item regardless of how the stack was created, and it cannot be exceeded
by the `countable:limit` component or by `/countable give ... <limit>` — those can only restrict further.
The strictest declared value wins across all sources (JSON files in every namespace, `Countables.registerItemLimit`, the `CountableItem` constructor).

`data/<namespace>/countable/stack_limits.json`:

```json
{
  "minecraft:arrow": 100,
  "mymod:coin": 9999
}
```

- Keys are full item ids (`namespace:path`), values are `long >= 1`.
- The file is read on the **server** at startup and on every `/reload`; clients receive the parsed
  limits in a `countable:limits_sync` packet on login and after `/reload` (the client resource manager
  does not expose datapack data files, so the JSON is not read there).
- A datapack adds entries by shipping its own namespace file (`data/<datapack>/countable/stack_limits.json`);
  to change an existing entry, ship a file for the same namespace with the new value (strictest value wins across namespaces).
- The cap only takes effect for countable items (in `#countable:countable` or a `CountableItem` subclass).
- Existing stacks created above the cap are clamped down on the next normalization (slot interaction, player tick).
- The mod ships `minecraft:arrow` capped at 100 as an example.

## API / For Mod Developers

### Public API

Main entry point: `ru.b4lmor.countable.Countables`.

Useful methods:

- `Countables.isCountable(stack)`
- `Countables.total(stack)` / `Countables.setTotal(stack, amount)`
- `Countables.limitOf(stack)` / `Countables.space(stack)` / `Countables.setLimit(stack, limit)`
- `Countables.of(item, amount)` / `Countables.of(item, amount, limit)` — the explicit `limit` is capped by the item's hard cap.
- `Countables.itemLimitOf(ItemStack)` — item-level hard cap (JSON / `registerItemLimit` / `CountableItem` constructor), `Long.MAX_VALUE` when none; independent of the stack.
- `Countables.registerItemLimit(Item, long)` / `Countables.registerItemLimit(ResourceLocation, long)` — register a hard per-item stack limit in code (strictest value wins; survives `/reload`).
- Server → client sync: limits from JSON and code are sent to clients on login and after `/reload` (`countable:limits_sync`), so client-side behavior matches the server.
- `Countables.copyWithTotal(stack, amount)` / `Countables.copyWithTotal(stack, amount, limit)`
- `Countables.canMerge(a, b)` / `Countables.move(from, to, max)`
- `Countables.countIn(inventory, item)`
- `Countables.tryTake(inventory, item, amount)` — all-or-nothing
- `Countables.give(player, item, amount)` / `Countables.give(player, prototypeStack, amount)` / `Countables.give(player, item, amount, limit)`
- `Countables.format(value)` (`999`, `1.2k`, `3.4M`, ...)

### Usage examples

```java
import ru.b4lmor.countable.Countables;

Countables.give(player, item, 5_000);

long balance = Countables.countIn(player.getInventory(), item);

boolean paid = Countables.tryTake(player.getInventory(), item, 120); // all-or-nothing

// Optional per-stack limit (example: arrows up to 100 per stack)
Countables.give(player, item, 250, 100);
```

### Extension points

For your own items, extend `CountableItem` instead of (or in addition to) using the tag:

```java
public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

public static final DeferredItem<CountableItem> COIN =
        ITEMS.registerItem("coin", CountableItem::new);
```

A hard per-item stack limit can be declared right in the constructor (it is then independent of any stack):

```java
public static final DeferredItem<CountableItem> COIN =
        ITEMS.registerItem("coin", props -> new CountableItem(props, 9999));
```

or programmatically for any item (including vanilla ones, same effect as the JSON file):

```java
Countables.registerItemLimit(Items.ARROW, 100);          // by item instance
Countables.registerItemLimit(ResourceLocation.parse("minecraft:arrow"), 100); // by id
```

When in doubt, use a dedicated `CountableItem` and handle spending with `Countables.tryTake(...)` / `Countables.give(...)` instead of tagging a sensitive vanilla item.

## How it works

- A countable stack keeps vanilla `count = 1`.
- The actual quantity is stored in `countable:amount` (`long`); missing `countable:amount` means `1`.
- For countable stacks, vanilla-style count operations are interpreted as units of the stored amount (for `grow`/`shrink`, `split`, `copyWithCount`, etc.). This allows many vanilla "use one item" flows to consume one unit instead of the whole pile.
- Container interactions are handled via mixins and event handlers, so pickup merging, clicking, quick-move, drag distribution, and double-click collect work with the stored amount.
- Max amount is `Long.MAX_VALUE`; overflow is saturated (extra units are not lost by overflowing the counter).
- Only identical items/components merge (same item and same components except the amount). This is intentional to avoid losing item data.
- An item can declare a hard per-item stack limit (JSON `countable/stack_limits.json`, `CountableItem` constructor, `Countables.registerItemLimit`). The limit is resolved from the item, not the stack, and every write path (`setTotal`, `setLimit`, `give`, clicks, shift-click, drag, pickup, entity merge) clamps to it; the `countable:limit` component and `/countable give ... <limit>` can only restrict further, never raise it.

## Limitations & compatibility

Countable changes how a stack represents quantity (`count=1`, amount in component) and patches common vanilla paths, but it cannot make every vanilla mechanic fully count-aware.

- **Vanilla code that reads `getCount()` directly sees `1`.** This is the main compatibility limit. Affected mechanics may undercount or behave incorrectly. Known examples:
  - villager trading checks/costs when the traded item is countable
  - anvil repair material count checks
  - enchanting table lapis cost checks
  - `/clear` (vanilla command)
- **Automation/hoppers are limited.** Hopper/container automation may move only one unit at a time and may not merge moved units into a single pile. Manual inventory actions (pickup, shift-click, drag, double-click collect) merge as expected.
- **Dropping items:** `Q` and `Ctrl+Q` drop one unit at a time (not the whole amount).
- **Output/result slots:** vanilla result/output slots (e.g. crafting/furnace result-style slots) are mostly vanilla-handled. As a supported case, taking a crafting/result item onto an existing matching countable pile on the cursor is handled, so you can click the result repeatedly to accumulate output into the same pile.
- **Creative mode behavior:** picking items from creative tabs gives one unit. Use `/countable give` for large amounts.
- **Tag changes at runtime (`/reload`):**
  - if a tag is added, existing old stacks are preserved; player inventory stacks are normalized periodically, and container stacks normalize when interacted with
  - if a tag is removed, the amount component may remain on the stack (it can look like 1 item until the tag is restored)
- **Both server and client must have the mod installed.**

### Items / mechanics not to use

Do **not** add these to `#countable:countable` (and do not implement them as countable) unless you have tested the exact gameplay path and added custom handling:

- **Damageable items** (tools, weapons, armor, fishing rods, etc.). Damage is per item; stacking/merging them by amount is not safe.
- **Items with container/remainder behavior** (e.g. buckets, milk/water/lava buckets, honey bottles, soups/stews, potions where bottle return matters). Vanilla remainder logic can consume or replace the whole pile incorrectly.
- **Items used by vanilla mechanics that read raw stack count directly** (see above), especially if correctness matters: villager trade inputs/outputs/currencies, anvil repair materials, enchanting lapis, items you plan to remove with vanilla `/clear`.
- **Items with special per-use/per-stack vanilla logic you have not verified.** If a mechanic expects normal vanilla stack counts, it may consume too much, too little, or reject the action.
- **Unstackable/special items with unique state expectations** where combining into one logical pile would be confusing or unsafe.

Usually safe candidates (still test): simple resources/currency-like items with no durability and no special remainder logic, and ammo/items where one-unit consumption paths are covered.

## License

MIT — see [LICENSE](LICENSE).
