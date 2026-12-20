# Countable

Countable is a NeoForge 1.21.1 library mod for items that stack without an explicit limit. It adds no content by itself.

This README assumes Countable is already installed (as a mod in-game, or as a dependency in your development environment).

The mod stores the real amount in the `countable:amount` data component (`long`) while keeping the vanilla item stack count at `1`. This lets a single stack represent very large quantities without relying on vanilla stack sizes.

## What you get

- Tag-based support: any item in `#countable:countable` becomes countable (including vanilla items).
- Optional base class for your own items: `CountableItem`.
- A `long`-backed amount stored in `countable:amount` (vanilla stack count stays `1`).
- Common inventory/menu interactions adapted for countable stacks (pickup merge, clicks, drag, double-click collect, shift-click).
- Dropped countable item entities can merge.
- Compact amount overlay on item icons and a tooltip with the full amount for large values.
- `/countable give <players> <item> <amount>` command (vanilla `/give` is limited for `maxStackSize=1` items).

## Make an item countable

### 1) Use the item tag (works for vanilla/modded items)

Add the item to `data/countable/tags/item/countable.json` (in a datapack or in your mod resources):

```json
{
  "replace": false,
  "values": [
    "minecraft:arrow",
    "mymod:coin"
  ]
}
```

After changing tags/data, use `/reload` as usual.

### 2) Extend `CountableItem` (for your own items)

```java
public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

public static final DeferredItem<CountableItem> COIN =
        ITEMS.registerItem("coin", CountableItem::new);
```

## How it works

- A countable stack keeps vanilla `count = 1`.
- The actual quantity is stored in `countable:amount` (`long`).
- Missing `countable:amount` means `1`.
- For countable stacks, vanilla-style count operations are interpreted as units of the stored amount (for `grow`/`shrink`, `split`, `copyWithCount`, etc.). This allows many vanilla "use one item" flows to consume one unit instead of the whole pile.
- Container interactions are also handled for countable stacks (menu/inventory mixins and event handlers), so pickup merging, clicking, quick-move, drag distribution, and double-click collect work with the stored amount.

## API (for mod developers)

```java
import ru.b4lmor.countable.Countables;

Countables.give(player, item, 5_000);

long balance = Countables.countIn(player.getInventory(), item);

boolean paid = Countables.tryTake(player.getInventory(), item, 120); // all-or-nothing

// Optional per-stack limit (example: arrows up to 100 per stack)
Countables.give(player, item, 250, 100);
```

Useful methods:
- `Countables.isCountable(stack)`
- `Countables.total(stack)` / `Countables.setTotal(stack, amount)`
- `Countables.limitOf(stack)` / `Countables.space(stack)` / `Countables.setLimit(stack, limit)`
- `Countables.of(item, amount)` / `Countables.of(item, amount, limit)`
- `Countables.copyWithTotal(stack, amount)` / `Countables.copyWithTotal(stack, amount, limit)`
- `Countables.canMerge(a, b)` / `Countables.move(from, to, max)`
- `Countables.countIn(inventory, item)`
- `Countables.tryTake(inventory, item, amount)`
- `Countables.give(player, item, amount)` / `Countables.give(player, prototypeStack, amount)`
- `Countables.format(value)` (`999`, `1.2k`, `3.4M`, ...)

## Command

```mcfunction
/countable give <targets> <item> <amount>
/countable give <targets> <item> <amount> <limit>
```

- Requires permission level 2 (same level as typical give commands).
- The target item must be countable (for example by being in `#countable:countable`).
- `<limit>` sets a per-stack limit (in units) for the created stacks. Example: `/countable give @s minecraft:arrow 250 100` creates arrow piles of at most 100.

## Limitations / compatibility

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
- **Max amount is `Long.MAX_VALUE`.** Overflow is saturated (extra units are not lost by overflowing the counter).
- **Both server and client must have the mod installed** (and matching item/tag behavior is required for consistent results).
- **Only identical items/components merge** (same item and same components except the amount). This is intentional to avoid losing item data.

## Items you should NOT make countable

Do **not** add these to `#countable:countable` (and do not implement them as countable) unless you have tested the exact gameplay path and added custom handling:

- **Damageable items** (tools, weapons, armor, fishing rods, etc.). Damage is per item; stacking/merging them by amount is not safe.
- **Items with container/remainder behavior** (e.g. buckets, milk/water/lava buckets, honey bottles, soups/stews, potions where bottle return matters). Vanilla remainder logic can consume or replace the whole pile incorrectly.
- **Items used by vanilla mechanics that read raw stack count directly** (see above), especially if correctness matters:
  - villager trade inputs/outputs/currencies
  - anvil repair materials
  - enchanting lapis
  - items you plan to remove with vanilla `/clear`
- **Items with special per-use/per-stack vanilla logic you have not verified.** If a mechanic expects normal vanilla stack counts, it may consume too much, too little, or reject the action.
- **Unstackable/special items with unique state expectations** where combining into one logical pile would be confusing or unsafe.

### Usually safe candidates (still test)

- Simple resources/currency-like items with no durability and no special remainder logic.
- Ammo/items where one-unit consumption paths are covered and you have tested use/pickup/drop behavior (for example arrows, after testing in your setup).

When in doubt, make a dedicated custom item (`CountableItem`) and handle spending with `Countables.tryTake(...)` / `Countables.give(...)` instead of tagging a sensitive vanilla item.

## Dependency setup (for mod developers)

`build.gradle`:
```gradle
repositories {
    maven { url "file:///${project.projectDir}/repo" } // path to Countable local maven repo
}

dependencies {
    implementation "ru.b4lmor.countable:countable:1.0.0"
}
```

`neoforge.mods.toml`:
```toml
[[dependencies.<your_mod_id>]]
    modId="countable"
    type="required"
    versionRange="[1.0.0,)"
    ordering="NONE"
    side="BOTH"
```

Local publish (from Countable source):
```bash
./gradlew publish
```

## Development

- Minecraft: `1.21.1`
- NeoForge: `21.1.268`
- Java: `21`

## License

MIT. See [LICENSE](LICENSE).
