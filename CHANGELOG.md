# Changelog

All notable changes to Countable will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1/), and this project adheres to
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Version-only suffixes (like `-1.21.1`) are the Minecraft
version on the jar file, not part of the semver version.

## [Unreleased]

### Added

- Hard per-item stack limits: a cap on units per stack that does not depend on the stack itself. Sources (the strictest wins, a declared cap can never be raised):
  - `data/<namespace>/countable/stack_limits.json` (read on the server at startup and on `/reload`; clients receive it via the `countable:limits_sync` packet on login and after `/reload`), e.g. `{"minecraft:arrow": 100}`.
  - `CountableItem(Properties, long)` constructor for your own items.
  - `Countables.registerItemLimit(Item, long)` / `Countables.registerItemLimit(ResourceLocation, long)` in code (survives `/reload`).
- `Countables.itemLimitOf(ItemStack)` to read the item-level hard cap.
- The `countable:limit` component and `/countable give ... <limit>` are clamped to the item hard cap; success message reports the effective limit.

### Documentation

- Standardized `README.md` and `CHANGELOG.md` to the workspace documentation format.
- Added the CurseForge badge to `README.md` ahead of project approval.
- Documented hard stack limits (JSON, constructor, programmatic registration) and the "strictest wins" semantics.

## [1.0.0] - 2026-12-20

### Added

- Initial release of Countable library for NeoForge 1.21.1.
- `countable:amount` data component (`long`) for storing stack amount.
- `CountableItem` base class for custom countable items.
- `#countable:countable` item tag support for making items countable (including vanilla items).
- `Countables` utility API for creating, counting, moving, giving, and taking amounts.
- Event/mixin handling for container interactions, inventory pickup/placement, and dropped item merging.
- `ItemStack` behavior adjustments for countable stacks (unit-based grow/shrink/split/copy semantics).
- Client amount overlay and tooltip amount display.
- `/countable give` command for granting large amounts.
- Double-click collection in inventories (`PICKUP_ALL`) moves whole stacks of matching countable items instead of a single unit per slot, respecting hard stack limits.
