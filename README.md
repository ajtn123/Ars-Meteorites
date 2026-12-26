# Ars Meteorites

This is a fork by [GTOCEuM](https://github.com/ajtn123/GTOCEuM/).

## About

An [Ars Nouveau](https://github.com/baileyholl/Ars-Nouveau) add-on that lets you summon resource-rich meteorites. Choose a catalyst to determine the meteorite’s composition and supply Source to power the ritual.

## Rituals and data packs

Put a Conjure Meteorites tablet in the Ritual Brazier. Add one selector if desired, then the recipe's optional size ingredients and any offset pods. Start by hand or redstone. Supply Source and clear space above the brazier. Each shell is paid for before placement. Construction pauses at unloaded chunks and resumes from the brazier’s saved progress.

Recipes in `data/<namespace>/meteorite_recipes/` specify `input`, `source` per position, `catalysts` for extra radius, `meteorites` and `weights`. The input `minecraft:air` selects the default recipe. The optional `model` and `layer` settings control distribution. JEI receives the active recipes on login and data reload.

For a surveyed destination, set `survey` to the dimension ID. The host mod supplies the matching item and components with `RecipeRegistry.setSurveyProvider(Function<Identifier, ItemStack>)` on both sides. Place the record on an adjacent Arcane Pedestal. The server checks the dimension and record at startup and leaves the item in place. Without a provider or a matching record, surveyed recipes stay locked.

The world border limits construction. A host pack can add claim checks with `RecipeRegistry.setPlacementPolicy`. The center must be allowed before startup, and each position is checked again when its shell is built. A redstone start has no player identity.

## Licensing & Credits

* [Ars Meteorites](https://github.com/wanggugu197/Ars-Meteorites) by maple197 and contributors
  - [![License](https://img.shields.io/badge/License-LGPLv3-blue.svg)](COPYING.LESSER)
  - [GPLv3 terms](COPYING) and [notices](NOTICE.md)

Thanks to all of the [contributors](https://github.com/wanggugu197/Ars-Meteorites/graphs/contributors)!
