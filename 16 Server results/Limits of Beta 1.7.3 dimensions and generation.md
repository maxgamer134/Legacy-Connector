# Beta 1.7.3: what is supported, and where it ends

Read from the wiki and the code, not measured.

## Dimensions

- Supported: dimensions a mod makes with ShockAhPI's `DimensionBase`. No other way of making one is hosted.
- A mod's dimension is 128 blocks high (0 to 127), as in Beta.
- Shown in a game: the Aether and Mars. Dimensions of other mods have not been seen in a game.

## World generation

- Nothing of today's game (terrain, caves, features, structures) is added to a Beta dimension. Features that another mod adds through NeoForge's biome modifiers can appear.
- Spawns follow Beta's counts: when the limit of a kind is reached nothing more spawns, so no kind is certain to turn up in a given time.
- The dimensions of one mod are generated one chunk at a time.
- Entities a generator places in land that is not loaded yet wait in the save: at most 4096 per dimension, 256 KB each, 16 MB together. More are not taken.
- A mod's spawn check that looks into land not generated yet gets no answer from it.
- A ModLoader spawn named for a mod's biome that the layer does not know is written to the log and left out.
- Land generated before an update stays as it was, so new land beside it can show an edge.
