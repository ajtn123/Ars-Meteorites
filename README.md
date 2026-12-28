# Ars Meteorites

This is a fork by [GTOCEuM](https://github.com/ajtn123/GTOCEuM/).

## About

An [Ars Nouveau](https://github.com/baileyholl/Ars-Nouveau) add-on that lets you summon resource-rich meteorites. Use Source to form a mineable body of blocks above a Ritual Brazier.

## Rituals and data packs

In GTOCEuM, place a reusable attunement on an Arcane Pedestal touching the brazier. Leave it out for ordinary stone. Use a compass on the brazier to select a size category and horizontal offsets. A field generator on each of four pedestals three blocks away in the cardinal directions unlocks larger sizes. The weakest generator sets the limit. Save the setup for dispenser use, or insert a tablet and start by hand. One tablet is consumed per cast.

Outside the pack the basic brazier accepts selectors and optional offset pods directly. A host can enable arrays by registering a field generator tier provider with `RecipeRegistry.setFieldGenerators`, supplying attunement crafting recipes and the array control translations. Each shell is paid for before placement. Industrial mixes prepay the share of the ore rolls in each shell so interrupting a cast cannot save the cost of the crust. Construction pauses at unloaded chunks and resumes from saved progress.

Recipes in `data/<namespace>/meteorite_recipes/` specify `input`, `source` per position, `catalysts` for attunement crafting, `meteorites` and `weights`. The input `minecraft:air` selects the default recipe. The optional `model` and `layer` settings control distribution. JEI receives the active recipes on login and data reload.

For a surveyed destination, set `survey` to the dimension ID. The host mod supplies the matching item and components with `RecipeRegistry.setSurveyProvider(Function<Identifier, ItemStack>)` on both sides. Place the record on an adjacent Arcane Pedestal. The server checks the dimension and record at startup and leaves the item in place. Without a provider or a matching record, surveyed recipes stay locked.

The world border limits construction. A host pack can add claim checks with `RecipeRegistry.setPlacementPolicy`. The center must be allowed before startup, and each position is checked again when its shell is built. A redstone start has no player identity.

## Licensing & Credits

* [Ars Meteorites](https://github.com/wanggugu197/Ars-Meteorites) by maple197 and contributors
  - [![License](https://img.shields.io/badge/License-LGPLv3-blue.svg)](COPYING.LESSER)
  - [GPLv3 terms](COPYING) and [notices](NOTICE.md)

Thanks to all of the [contributors](https://github.com/wanggugu197/Ars-Meteorites/graphs/contributors)!
