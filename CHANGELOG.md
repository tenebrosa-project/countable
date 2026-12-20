# Changelog

All notable changes to this project will be documented in this file.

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
