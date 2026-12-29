# 1.16.5: what cannot be kept on 1.21.1

## Biomes

- The land follows 1.21.1's climate, not the biome: a 1.16 biome's `depth` and `scale` do not shape it.
- 1.16's layer stack does not run. Biomes a mod hooked into it (hills, edges, beaches, rivers, islands) come up in the right amounts, but not at the same places for a seed.
- `BiomeBuilder.optimalParameters` (the climate of a Nether biome) is accepted and not used.
- Of a data pack's changed copy of a vanilla biome only added features, modded spawns and structure starts are taken; its colours, weights and removed features are not.

## Structures

- A data pack's structure on a vanilla village, outpost or bastion feature gets a grid of its own and does not share vanilla's cell.
- A spacing that is added only when a world loads comes too late.
- Vanilla's own structures follow 1.21.1's spacing.

## Dimensions

- A 1.16 save cannot be opened in place. A mod's dimensions reach a new world as data.
- The Overworld is 384 blocks high, from -64; in 1.16 it was 256, from 0.
- A config that Oh The Biomes You'll Go wrote before the fix lacks the game's own Nether and End biomes. Delete that config once.
