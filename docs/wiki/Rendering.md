# Block and item rendering

Back to [Home](Home.md); see also [Entities](Entities.md). The GL emulation is checked against a CPU OpenGL reference by the
[rendering oracle](Development.md#rendering-oracle-gl-emulation-against-a-cpu-reference).

- **Textures:** `registerBlockIcons`/`registerIcons` run when the resource pack is generated; icon names become sprite
  ids (vanilla 1.7.10 names map through a rename table to the 1.21 names). `TextureMap`/`TextureAtlasSprite` are real:
  sprites a mod builds itself with a custom loader (Railcraft's unstitched sheets, HBM's recoloured textures) are run
  at pack generation and written out as ordinary textures.
- **Modern leaves** (`textures.modernLeaves`, `ModernLeaves` + `LeafModernizer`): most mod trees recolour the old vanilla
  leaves, which 1.14 redrew. The icons legacy leaf blocks register (`BlockLeaves` subclasses, blocks of leaves material) are
  checked against the cut-out masks of the old oak (= birch, acacia, dark oak), spruce and jungle leaves, known only by
  their hashes (`leaf-fingerprints.txt`, `tools/gen_leaf_fingerprints.py`; no Mojang pixels are shipped). A texture whose
  mask matches, also after taking off its decoration pixels (berries, flowers, fruit: colours that do not follow the
  leaf's colour ramp), is a recolour and becomes the reference of that kind (other leaf-named block textures of the translated jars, such as plain copies of the old leaves, serve as references too); textures with edited holes are recolours when
  their brightness pattern correlates with a reference (rank correlation 0.7 or more, at most 64 mask pixels different).
  A recolour is rebuilt from the modern vanilla leaves of its kind: the mod's leaf colours sorted by brightness are laid on
  the modern texture's brightness ranks (so hue, saturation and brightness range are the mod's, and grey biome-tinted
  leaves stay grey), the cut-out is the modern one, and decoration pixels stay where the mod drew them. A fast (opaque)
  texture that is a filled copy of a converted fancy one (paired by pixels, and by name: `_fast`/`_fancy`, `_opaque`,
  `low`) gets the same pattern with its holes filled from its own hole colours. Hand-drawn leaves (other shapes or
  patterns), multi-coloured art, textures with fewer than 120 drawn pixels, animated textures and sizes other than 16x16
  or clean upscales of it are kept, and exact copies of old vanilla leaves are left to `modernizeTextures`. The log
  (`LegacyConnector/Leaves`) has a line per converted and per kept texture with the reason, and a summary; results go into
  the generated pack and are reused on reloads. `java -cp build/classes/java/main;src/main/resources
  org.kylepitcock.legacyconnector.core.pack.LeafModernizer <1.21.1 client jar> <out dir> <legacy jars...>` converts the
  leaf textures of jars offline and writes before/after pictures.
- **Blocks:** the generated block models cover cubes, partial blocks, plants, crops and stairs. Blocks drawn by an
  `ISimpleBlockRenderingHandler` get a model that runs the handler while the chunk is meshed: the Tessellator
  captures its quads (`RenderBlocks` implements the face renderers) and they become the block's baked quads.
  Tile entity special renderers (`TileEntitySpecialRenderer`) run in the render context like entity renderers.
- **Items:** Forge `IItemRenderer`s and 3D `ISimpleBlockRenderingHandler` inventory renders draw through a
  `builtin/entity` model. `AdvancedModelLoader` loads Wavefront OBJ models for renderers.
- **Display lists** (`glGenLists`/`glNewList`/`glCallList`) are recorded and replayed (`DisplayLists`) against the matrix, colour and texture current at the call; a finished list keeps its actions in an array (found by id without boxing) and its Tessellator draws as assembled quads with their face normals (from the second call on), so a call per frame only writes vertices. Lists with state changes replay those changes as they were recorded. `glIsList` answers whether an id was compiled,
  because model libraries (Traincraft's bundled TMT) call their cached list only while it is true and drop their geometry after compiling it.
- **Immediate mode in the core profile:** `GL11` emulates every vertex, texture coordinate, normal and colour overload (`glVertex2d`/`3i`/`4f`...,
  `glTexCoord2i`, `glNormal3b`, `glColor4b`...) and `glTexGeni`; an overload left out falls back to a no-op, which lost DragonAPI's GUI frames
  (`drawRectFrame` draws `GL_LINES` with `glVertex2d`). `glLineStipple` has no core counterpart and draws solid lines.
- **Mods' own texture objects:** a legacy `AbstractTexture` subclass given to `TextureManager.loadTexture` loads itself and is registered as a modern
  texture showing its GL texture (`LegacyGlTexture`); an `ITickableTextureObject` (a mod's own animated atlas, Shadow World's inventory tab) is ticked
  every client tick. `TextureUtil.allocateTextureImpl` allocates the texture with its mip levels pinned and nearest filters, as 1.7.10's upload set
  them: without it the texture was empty and drew black.
- **Carts:** a mod cart's legacy `posY` is the modern bottom plus its current `yOffset` field (Traincraft's rolling stock sets 0.65 after the constructor).
- **Vanilla behaviour constants** (render types, opacity of the vanilla block classes) come from a table generated
  from the 1.7.10 jar (`tools/extract_block_constants.sh`), since the vanilla classes are shells.
- **Lock order.** The capture lock comes before a legacy renderer's own monitor on every thread (`RenderContext.holdItemLock`/`holdCaptureLock`): chunk meshers capturing a block handler and the render thread drawing the same handler as an item (inside another legacy frame that already holds the capture lock) deadlocked when the order differed.
- **Vanilla render types of mod blocks** without a handler of their own are drawn by 1.7.10's own dispatcher (`RenderBlocks.renderBlockByRenderType`)
  as a built-in block handler (`VanillaBlockRenderers`): every type it draws is registered (liquids, redstone parts, pistons, cauldrons, brewing
  stands, cocoa, flower pots, beacons, anvils, hoppers, doors, panes, walls, torches, rails...). Only types a generated model draws (cube, plants,
  crops, chest, dragon egg) are left to the model. A block whose class does not fit the type it claims draws as a cube.
- Handler quads of one colour get modern face shading and ambient occlusion (1.7.10's baked-in face shade is divided out).
- The Tessellator keeps 1.7.10's `color` (ABGR) and `brightness` fields current, and `RenderBlocks` records each untinted face's shade in `color`: mods read
  them by reflection to cache lighting (AE2's cable bus parts restore the cached colour per face; an unreadable field drew them black).
- **Threads:** the emulated GL state (`RenderContext.State`: frames, colour, bound texture, enables, blend and depth state, matrix modes, glBegin vertices,
  polygon mode) is per thread, and `Tessellator.instance` is a static virtual field (`Tessellator.mcc$get$instance`): a chunk-meshing thread that
  captures a block renderer gets a Tessellator of its own, the render thread keeps the shared one. `ForgeHooksClient.worldRenderPass` is per thread too.
  The render thread never waits for chunk meshing; captures still run one at a time among themselves, as block renderers were written for 1.7.10's
  single chunk thread. `-Dlegacyconnector.renderLock=true` makes the render thread take that lock as well (a mod whose block renderer shares static
  scratch state with its tile or item renderer); the loader sets it by itself when a 1.4 to 1.7 jar holds a `CCRenderState` (CodeChickenLib, or a repackaged copy such as CoFH Core's), whose static pipeline raced between a chunk thread and the render thread (RedNet cables, Thermal Expansion cells flickered or threw NullPointerExceptions).
- **Tile entity culling:** a legacy tile entity renderer draws while the camera is closer than its `getMaxRenderDistanceSquared()` (64 blocks by
  default; renderers of big structures return more) and while its `getRenderBoundingBox()` is in the view (infinite boxes always), as 1.7.10 culled
  (1.12.2: the box joined with the block and its neighbours).
- **Zero-size quads** are dropped when a capture is baked: DragonAPI's renderers (all of ChromatiCraft's) end `renderWorldBlock` with four
  `addVertex(0, 0, 0)` so 1.7.10's chunk pass was never empty, which baked into a quad at the world origin in both layers of every such block.
- **Full opaque cubes have no holes:** for a block that is a full opaque cube in 1.7.10's terms (`isOpaqueCube`, `renderAsNormalBlock`, full bounds),
  modern neighbours cull their faces against it. After the handler ran, every face the modern pipeline shows (`Block.shouldRenderFace`) but no
  captured quad lies on is drawn as `RenderBlocks`' standard face with the block's world icon (logged once per block class). A face the handler
  skipped (its view of a neighbour, `isOpaqueCube`, disagreed with the modern occlusion shapes, or its pass logic left it out) showed the sky through
  the terrain (ChromatiCraft's crystalline stone under pylons and rune shrines).
- **Full-bright parts:** corners a block renderer drew with its own full block light (`setBrightness(240)`, the 1.7.10 idiom for glowing overlays) keep
  that light in the baked quad; the modern pipeline uses the larger of baked and world light, so they glow in the dark.
- **Sky renderers of vanilla dimensions:** a legacy `WorldProvider.setSkyRenderer` on a vanilla dimension (ChromatiCraft's
  `EndOverhaulManager` sets its End tendril sky, `Chroma_EndTendrils`) is only stored: legacy sky renderers are drawn only for legacy
  dimensions (`LegacyDimensionEffects.renderSky`, in the sky pass, logged as "Sky of dimension ..."), so the End keeps its modern sky.
- **Not ours, End in ATM10:** the green/purple band with vertical streaks drawn across the terrain is the Auroras mod (`config/auroras/the_end.json`):
  with Iris's `enableShaders` on it draws at the end of `LevelRenderer.renderLevel` with the depth test off, which covered the terrain when no
  shader pack was actually in use (fixed by the optional pack compat `compat.auroras.irisPackCheck`, see [Configuration](Configuration.md)).
  The small black squares floating everywhere in Nullscape's shadowlands are that biome's ambient `minecraft:ash` particles, as in basalt deltas.
  To find out whether a legacy handler draws something, skip it with `events.skip` (see [Configuration](Configuration.md)).
- **Empty slot icons:** a legacy slot's `getBackgroundIconIndex()` (armor outlines from `ItemArmor.func_94602_b`, a mod slot's own icon) is drawn by
  the modern slot as its no-item icon (`LegacySlot.getNoItemIcon`, the icon's sprite on the block atlas). A slot whose icon lives on a texture of
  the mod's own (`setBackgroundIconTexture` to a plain PNG) shows none.
- **Resource pack files by name:** `AbstractResourcePack.getInputStreamByName` on a player's pack reads `assets/<domain>/...` through the
  modern pack; a name modern locations reject (capital letters, a class-path folder such as a mod's HUD font) is read from the pack's own folder
  or zip entry, and a missing one is the usual `FileNotFoundException`, as on 1.7.10.
- **Light of dynamic blocks:** `getLightValue(world, x, y, z)` is asked with a view that holds the state the light engine asks about at that spot,
  so a block reading its own metadata back sees that state even before the level holds it (an ore's light table indexed by the block it replaces).
- Not yet: per-vertex colour of handler-drawn blocks, `IIcon`s of non-block atlases.

## Connected textures (Chisel, CTM)

The 1.12 Connected Textures Mod keeps its settings in `<texture>.png.mcmeta` (`"ctm": {"type": ..., "textures": [...], "extra": {...}}`) and its
own model loader picks the tile. The loader's `CtmBridge` cuts the sheets into tiles and writes them beside an OptiFine-format `ctm.properties`
under `assets/minecraft/optifine/ctm/legacyconnector/`; a texture that is a sheet itself keeps its first tile as the sprite. Animated sheets are cut
frame by frame.

| 1.12 type | Written as |
|---|---|
| `random` | `method=random` |
| `pattern` | `method=repeat` |
| `ar` | `method=repeat`, a fixed 8 x 8 field (columns alternate as in 1.12, rows are random) |
| `ctm` | `method=ctm_compact` |
| `ctmh` | `method=horizontal` |
| `pillar`, `ctmv` | `method=vertical` on the sides |
| `sctm` | `method=ctm` |

With Continuity installed, Continuity draws them. Without it the runtime does (`ConnectedTextures1122`): the tiles join the block atlas through the
sprite source `legacyconnector:connected_textures`, and the models of legacy blocks with such a texture pick the tile of each quad from the neighbours
when the chunk is compiled. Not done: `connect_to`, pillars lying on their side, the `edges` and `eldritch` types, `light` and `layer`.

## Legacy shader programs

1.7.10 and 1.12.2 mods compile their own GLSL (`#version 120` or none: `gl_Vertex`, `gl_Color`, `gl_MultiTexCoord0`,
`gl_ModelViewProjectionMatrix`, `ftransform()`, `texture2D`, `varying`/`attribute`, `gl_FragColor`, `gl_TexCoord[]`...) through `GL20`,
`ARBShaderObjects` and `OpenGlHelper` (Botania's Gaia Guardian, Avaritia's cosmic armour, Mystcraft's link panel, Betweenlands' world
shader, NTM's effects, Fisk's Superheroes). The game runs a GL 3.2 core context. `render.legacyShaders` (default on, see
[Configuration](Configuration.md)) makes them work; off, programs "link" and are never used and `ContextCapabilities`/`OpenGlHelper`
report no shader support (the old behaviour: mods draw their fixed-function fallbacks).

**Translator** (`core/glsl/GlslTranslator`, pure Java, unit tested with synthetic sources and, when the jars are around, the real
shaders of the mods). A program is translated as a pair at `glLinkProgram` (built-in varyings must agree between the stages) to `#version 150`:
`attribute`/`varying` become `in`/`out`, `texture2D`/`texture2DLod`/`textureCube`/`shadow2D`... become `texture*`, `gl_FragColor` and
`gl_FragData[n]` become declared outputs, `#extension` lines go. The fixed-function built-ins map to what the game's vertex formats
carry: `gl_Vertex` = `Position`, `gl_Color` = `Color`, `gl_Normal` = `Normal`, `gl_MultiTexCoord0` = `UV0`, `gl_MultiTexCoord1` = the lightmap `UV2`
(0..240 like the old raw coordinates), `gl_ModelViewMatrix`/`gl_ProjectionMatrix`/`gl_ModelViewProjectionMatrix`/`gl_NormalMatrix`/`ftransform()` =
the game's `ModelViewMat`/`ProjMat`, `gl_TextureMatrix[0]` = `TextureMat`, `gl_TextureMatrix[1]` = 1.7.10's lightmap matrix (0..240 to texture space), `gl_TexCoord[n]`, `gl_FrontColor`, `gl_FogFragCoord` are declared stage
interfaces, and `gl_Fog`, `gl_LightSource[]`, `gl_LightModel`, `gl_FrontMaterial`, `gl_FrontLightProduct[]` are uniform structs the layer sets
(fog from the game's fog; lights, material and light model from the emulated `glLight`/`glMaterial`/`glLightModel` state of `core/glsl/LegacyFixedState`, GL's initial values until legacy code sets them; light positions are kept in eye space, transformed by the modelview of the call). A fragment input the vertex stage never
writes becomes a plain variable (as undefined as it was), and a program with only one stage gets the other as the fixed-function pipeline did
(transform, colour, texture coordinate and fog; colour times texture).

**Programs** (`core/glsl/LegacyPrograms`, entry points `compat/jdk/GlCompat`, `OpenGlHelper` of both versions): shader and program objects are
virtual ids, valid on any thread (mods set programs up on loading threads, where a driver call would abort the JVM). Compile status is the
translation's; at link the render thread also compiles the translated program for real (entity vertex format) and reports the driver's log through
`glGetProgramInfoLog`/`glGetInfoLogARB`, so a mod's own "did it link" check is truthful. Uniform locations are virtual indices (only declared
uniforms have one, array elements and struct members are looked up by name); values are kept and uploaded to the real program whenever a draw applies
it. A program that does not translate or compile stays unshaded: its draws use the game's shader, it is logged once (`LegacyConnector/Shaders`,
first 40 problems) and nothing throws.

**Drawing** (`LegacyProgramTypes`, `LegacyProgramShader`): while a mod program is bound (`glUseProgram`), `RenderContext.stated` wraps the
render type the emulation chose into one whose setup, after the original's, replaces the shader by the program's real shader for that
type's vertex format. The real shader is a `ShaderInstance` subclass made from in-memory sources, so the game's own `BufferUploader` draws (vertex
array, `ModelViewMat`/`ProjMat`/`TextureMat`), Iris/Sodium paths are untouched and batching, sorting, depth and blend state stay the original type's.
On `apply` it uploads the mod's uniforms, fog and light structs, binds the textures behind the mod's `sampler2D` uniforms (a sampler set to unit 0
gets the texture legacy code bound, other units get what legacy code bound there with `glActiveTexture` + `glBindTexture`, unit 1 defaults to the
game's lightmap) and gives vertex elements the format lacks their fixed-function default (white colour). Legacy drawing is batched, so a uniform
or unit-texture change while geometry of that program is pending draws that geometry first, as immediate-mode GL drew at once. `gl_Vertex`
is the vertex after the legacy matrix stack (camera relative, as the layer builds its buffers), `gl_ModelViewMatrix` the game's view matrix.
The fixed-function alpha test ran after a mod's fragment shader, so it is kept: `GlslTranslator.withAlphaTest` discards what is not above the legacy
reference (`glAlphaFunc` `GL_GREATER`/`GL_GEQUAL`). `glGetInteger(GL_CURRENT_PROGRAM)` answers the bound legacy program.

**Draws without a render type** (`LegacyProgramDraw`):

- `Framebuffer.framebufferRender` (both versions), the full-screen pass of post-processing shaders, draws with the bound program; textures legacy
  code bound on other units are the pass's inputs;
- coremod hooks of 1.7.10's frame blit (`Minecraft.runGameLoop`), world draw (`EntityRenderer.updateCameraAndRender`) and terrain display-list call
  (`RenderList.callLists`): `CoremodSitesShader`. The terrain hook gets one list id per 1.21 section draw (`SectionLists`); its `glCallList` draws the
  section buffer with the program it bound, in the block vertex layout (section-local vertices, lightmap on unit 1). This needs vanilla's terrain
  renderer; Sodium draws terrain itself, so the hook does not run under it;
- the 1.12.2 coremod site after the world draw (`CoremodSitesModern1122.Client.WORLD_DRAWN`, before the outline pass, where the Betweenlands draws its
  world shader, lights and gas) runs in a screen render context: the hooks' own matrices apply and their plain textured copy back onto the frame
  skips the lightmap, as in 1.12.

**User vertex attributes** (`core/glsl/UserAttributes`): `glEnableVertexAttribArray`, `glVertexAttribPointer` (over the emulated buffer objects, or client memory),
`glVertexAttribDivisor`, `glVertexAttrib4f`, vertex array objects (emulated while `render.legacyShaders` is on) and instanced draws are recorded. A
`glDrawArrays`/`glDrawElements`/`glDrawArraysInstanced`/`glDrawElementsInstanced` while a program with user attributes is bound, and one of them has an
array behind it, is built as a mesh of its own instead of going through the immediate-mode emulation: Position, Color, UV0, Normal from the
fixed-function arrays plus one float element per attribute (named like the attribute; the index comes from `glBindAttribLocation`/`layout(location)`/the
program's `glGetAttribLocation`). Strips, fans, line strips/loops and quad strips are expanded to triangles/quads/lines, instances repeated (a divisor
reads element `instance / divisor`). It is drawn through the program's shader for that format under the render state the current legacy state picks for textured
geometry, with the game's view matrix times the legacy matrix stack as `ModelViewMat` (positions stay as the mod gave them). Not carried: points
(`GL_POINTS`), integer GLSL attributes, geometry shaders and uniform blocks (nothing in the local mod library but HydroEnergy's GL 3.3 water uses them),
`glDrawElementsInstanced` with a client-memory index buffer.
Lines and model-buffer draws (`RenderContext.modelBuffer`, GL lines) go through the bound program too. With Iris, a program never draws into the shadow pass.
Under an Iris shader pack a program draws into the pack's buffers, as mods' programs did under OptiFine: while a pack renders the level Iris drops
every draw of a shader that is not one of its own (unless its `allowUnknownShaders` option is on), so `LegacyProgramShader` answers Iris's
`iris$shouldSkipThis()` itself (no in the world, yes in the shadow pass). Before, every mod program drawn in the world vanished under a pack
(Botania's pylon glow and mana, checked with Complementary Reimagined r5.10.1 and BSL v10.1.9). A program that colours sky pixels (the
Betweenlands' starfield) stays hidden under packs that compute their own sky in the composite passes, as vanilla's stars do.

**1.16.5** mods reach the same programs: `ShaderLoader`/`ShaderLinkHelper` programs through `v1_16_5/client/Shaders1165`, and programs
built with raw `GL20`, `ARBShaderObjects` or `GlStateManager` shader calls through `RawPrograms1165`, which keeps the real program (for
mods that draw their own vertex arrays with it) and gives it a virtual twin. A 1.16 mod binds its program in a render type's setup and
draws through `BufferUploader`, where 1.21.1's `ShaderInstance` replaces the bound program; `BufferUploaderLegacyProgramMixin` draws such a
draw with the bound program's shader for the draw's vertex format.

**Post-processing chains** (`assets/<mod>/shaders/post/*.json`, `shaders/program/*.json|vsh|fsh`; `EntityRenderer.loadShader`, `ShaderGroup`):
their JSON and conventions (`Position`, `ProjMat`, `InSize`, `OutSize`, `DiffuseSampler`) are the game's own `PostChain` format, only the GLSL was
old. `ProgramLegacyGlslMixin` hands every source `Program.compileShaderInternal` is about to compile to `LegacyShaderSources`, which translates
text with a version below 150 (or removed built-ins) stage by stage (`GlslTranslator.stage`) and leaves everything else alone.

**Vanilla post chains that 1.21.1 dropped.** Every legacy version (1.7.10 to 1.20.1) shipped 22 post chains and about 27 programs; 1.21.1
keeps only `invert`, `blur`, `entity_outline`, `spider`, `creeper` and `transparency`. Mods load vanilla chains by name (`desaturate`,
`flip`, `phosphor`, `scan_pincushion`, Quark's retro filters) and their own chains name vanilla programs (`deconverge`, `phosphor`,
`bumpy`, `outline_watercolor`, `ntsc_*`). The layer ships its own GLSL 150 versions under the old names: the chains in
`assets/minecraft/shaders/post`, the program definitions (same uniforms and defaults) in `assets/minecraft/shaders/program`, the
sources in `assets/legacyconnector/shaders/program/legacy_*`, and the 4x4 ordered-dither texture `textures/effect/dither.png` the `notch`
chain reads. They compute the same effects; they are written for the layer, not copied. Programs: `antialias`, `blobs`, `blobs2`, `bumpy`,
`deconverge`, `downscale`, `flip`, `fxaa`, `notch`, `ntsc_encode`, `ntsc_decode`, `outline`, `outline_combine`, `outline_soft`,
`outline_watercolor`, `overlay`, `phosphor`, `scan_pincushion`, `wobble` (`blur` and `sobel`: see the 1.12.2 fix for #553). A resource
pack or mod with its own copy of one of these files still wins.

1.12.2 and older lowercased resource paths, so a mod's shader JSON may name a program or texture with capitals (Thaumcraft 6's
`sunscorned` chain uses `"vertex": "bloomVertexBase"`), which 1.21.1 rejects. The loader lowercases the program names in a mod's
`shaders/program/*.json` (`vertex`, `fragment`) and `shaders/post/*.json` (pass names, texture auxtargets) when it converts the jar
(`LegacyShaderConverter.lowercaseShaderRefs`); the files are lowercased by the same conversion, target names are left alone.

Limits: geometry shaders, `#include`, uniform blocks, user vertex attributes fed by `glVertexAttribPointer` (no vertex arrays of the mod reach
the program), render targets a mod binds itself for a draw the layer batches (flushed on `glBindFramebuffer`), `gl_Fog` as a whole value,
`gl_ClipVertex`. Legacy `glLight`/`glMaterial` values do not reach `gl_LightSource`/`gl_FrontMaterial`. Draws that do not go through the
layer's render-type choice (`modelBuffer`, lines) stay unshaded. The shaders of mods that are not drawn by the emulated pipeline (a mod that renders
into its own framebuffer and blits it) work only as far as that rendering reaches the layer's draws.

Test: `./gradlew test --tests '*GlslDriverTest' -PglslDir=<dir of name.vert/name.frag pairs>` translates, compiles and links every pair with the real
driver (hidden window); `LegacyPrograms.census` does it for every program the installed mods made (Development, "Shader census").

## 1.20.1 core shaders

1.20.1 mods register core shaders (`RegisterShadersEvent`) the same way 1.21.1 mods do, so they run as modern `ShaderInstance`s. Two things
changed in between and are put back (loader `transform/Shaders1201`, runtime `v1_20_1/migrate/Blend1201`):

- `fog_distance(mat4, vec3, int)`, removed in 1.20.5, is added back behind the shader's `fog.glsl` import, word for word. The `IViewRotMat`
  uniform keeps its identity default: 1.21.1 hands entity positions over already without the view rotation, so `IViewRotMat * Position` and the
  old overload give the same distances as in 1.20.1, for both fog shapes.
- The definition's `"blend"` entry: 1.20.1 applied it every time the shader was bound; 1.21.1 no longer reads it. The loader copies it to
  `legacyconnector:blend_1201`, and the shader applies it on bind (`ShaderInstanceBlend1201Mixin`); the mixin accessor `ShaderInstance.blend`
  answers it too. Native shaders have no such key and are untouched. One 1.20.1 quirk is not kept: there a shader without the entry switched
  blending off on bind through a cache that render types bypassed, which could leave a translucent render type drawn after a blending shader
  without blending; here such shaders leave blending to their render type.

Shader attributes are bound the same way in both versions (the vertex format's names), and post-processing chains kept their file format.

## Iris and Sodium

Checked against Iris 1.8.14 and Sodium 0.8.13 (NeoForge 1.21.1) by reading their bytecode. While a shader pack is in use every legacy draw of
the level goes through a render type whose shader is one of vanilla's `GameRenderer` getters, which Iris overrides with the gbuffers program
of the current phase (the emulation's own fixed-function programs, see "Fixed-function state" below, are not used then), and through the batched buffer sources (nothing is drawn immediately with `BufferUploader` during the
level render). The adaptations below apply only while a shader pack is in use and can be switched off with `render.irisCompat`
(see [Configuration](Configuration.md)); Iris is optional and only reached by reflection (`compat/IrisState`).

| Legacy path | Without a shader pack | With a shader pack (Iris program) |
| --- | --- | --- |
| ISBRH blocks (`IsbrhBlockModel`) | baked quads through `ModelData`, cutout and translucent passes | the same: Sodium calls `getModelData` with its `LevelSlice`, `getRenderTypes` and `getQuads` with the data and each type (`NeoForgeModelAccess`) → gbuffers_terrain / water |
| Tile entity and entity renderers, opaque | `entityCutoutNoCull` | gbuffers_entities, gbuffers_block during the block entity phase |
| ... alpha blended | `entityTranslucent` | the same programs, translucent; a model drawn with plain alpha blending at full colour alpha, depth writes on, whose texture has only opaque and clear texels (`TextureAlpha`, read once per texture) draws as `entityCutoutNoCull`, which looks the same: Iris's translucent batch did not stay behind the opaque models drawn with it (Fisk's Heroes' claw lamp layer showed its whole eye cube through the claw) |
| ... additive (glows, halos, beams: `GL_SRC_ALPHA, GL_ONE` or `GL_ONE, GL_ONE`) | `additiveAlpha` / `eyes` | `glow`: the beacon beam shader → gbuffers_beaconbeam (falls back to gbuffers_textured; the same in every phase, while the eyes shader becomes the lit gbuffers_block while block entities draw) |
| ... without a depth test (overlays through walls) | `cutoutNoDepth`, `translucentNoDepth`, `untexturedNoDepth`, `additiveAlpha` no-depth | same programs; Iris's batched rendering draws them last (the class of vanilla's no-depth types) |
| ... untextured | `debugQuads` / `lightning` | gbuffers_basic / gbuffers_lightning (falls back to gbuffers_entities) |
| GL_LINES | `lines` | gbuffers_line, drawn with the other lines |
| Legacy particles (`AFTER_PARTICLES`) | entity types | `particle`: the particle shader → gbuffers_particles (falls back to gbuffers_textured_lit; gbuffers_weather in the rain phase); additive ones `glow` |
| Legacy sky renderers (`LegacyDimensionEffects.renderSky`, custom sky phase) | entity types | `skyTextured` / `skyUntextured`: position_tex_color / position_color → gbuffers_skytextured / skybasic, no depth writes |
| Legacy cloud and weather renderers, `RenderWorldLastEvent` (`AFTER_LEVEL`), DragonAPI's entity loop events | entity types | entity programs (drawn into the gbuffers before Iris's composite passes) |
| Screens and HUD (`guiUnlit`, `guiAdditive`, Stated wrappers) | position_tex_color, depth/blend state carried by the type | unchanged: Iris overrides nothing outside the level render |

**Shadow pass.** Iris draws entities and block entities a second time from the sun (`ShadowRenderer`: `renderEntity`,
`BlockEntityRenderDispatcher.render`; no render stage events), so legacy tile entity and entity renderers run twice a frame. Overlays
(no depth test), lines and additive glows are not drawn into the shadow map (they are no surfaces and shadowed everything), and particles legacy
renderers spawn while they draw (`EffectRenderer.addEffect`, `World.spawnParticle`, 1.12.2's `ParticleManager`) are dropped there, so they
are not doubled. Render contexts, matrix stacks and counters are per call and balanced, so the second run leaves nothing behind.

**GL state.** Legacy `glDisable(GL_DEPTH_TEST)`, `glDepthMask`, `glColorMask`, `glDisable(GL_CULL_FACE)`, blending, blend function and equation,
polygon offset, logic op, scissor and depth function go straight to `RenderSystem`. The value each had is saved from GlStateManager's cache
the first time legacy code changes it in a render context and put back when the outermost context ends (`LegacyGlState`): modern render types
set only what differs from the defaults, so a leftover depth or colour mask made later drawing (and Iris's passes) lose depth or colour.

**Fixed-function state.** What the modern render types cannot express is emulated as GL 1.x drew it (checked by the
[rendering oracle](Development.md#rendering-oracle-gl-emulation-against-a-cpu-reference)):
- *Alpha test and fog* (`LegacyFixedFunction`, shaders `legacy_ff*`): a type keeps its own shader while the legacy state is one it draws the
  same (the usual `GL_GREATER, 0.1` test; in the world `GL_FOG` on with the frame's fog). Any other alpha function or reference, the alpha
  test off (no 0.1 cutoff: transparent texels drawn with blending off come out opaque, as in 1.7.10), `GL_FOG` off in the world, and fog
  parameters legacy code set itself with `glFog*` (linear, exp or exp2 by eye depth, its colour; kept until the outermost render context
  ends) wrap the type with one of three fixed-function programs (entity, position/texture/colour and position/colour formats). Untextured
  world geometry with `GL_FOG` on is fogged by the frame's fog. Textured sky geometry drawn with `GL_FOG` on and fog parameters the legacy
  code set itself is fogged with them as well (the Betweenlands' rift overlay); the sky's own fog is unchanged. Not used under an Iris shader
  pack; the system property `-Dlegacyconnector.render.fixedFunction=false` turns the programs off.
- *Projective texture coordinates*: when `GL_TEXTURE_GEN_Q` is on or the texture matrix has a projective last row (a texture projected through
  a projection and model-view matrix, as the Betweenlands' rift projects the overworld sky onto a dome around the camera), the texgen planes
  and texture matrix go to the fixed-function program as two matrices and the coordinates are divided by q per fragment, as GL does. Dividing
  per vertex put corners behind the eye and the shared corners of large quads in the wrong place. Display-list capture and Iris packs keep
  the per-vertex path.
- *User clip planes*: `glClipPlane` and `GL_CLIP_PLANE0..5` (1.7.10 shim, inherited by 1.12.2 and the older versions). The plane is turned
  into eye space with the model-view at the call, as GL does, so a later `glRotatef` turns the geometry and not the plane; the enabled planes
  travel with the render type to the fixed-function programs, which discard what lies behind any of them. `glIsEnabled` reads them back,
  `glPushAttrib(GL_ENABLE_BIT | GL_TRANSFORM_BIT)` saves them. Fisk's Superheroes builds the suit in its fabricator and the glitching
  hologram this way; before, the whole model was drawn. Not under an Iris shader pack (no fixed-function programs there) and not for
  1.16.5+ code that calls LWJGL 3's `glClipPlane` itself (a core context has no such call).
- *Points*: `GL_POINTS` (immediate mode, the Tessellator and display lists; 1.7.10 shim, inherited by 1.12.2 and the older versions) draw
  as squares `glPointSize` window pixels wide, facing the camera, as GL rasterised them; `glPointSize` is kept as emulated state (reset with
  the rest) instead of being sent to a core context, which ignores it for the modern shaders. In a screen the square follows the GUI scale
  (JER's ore distribution graphs plot their curves as `glPointSize(1.3)` points). Not covered: points through a mod's own GLSL program
  (user-attribute path), round (`GL_POINT_SMOOTH`) points, and 1.16.5+ code calling LWJGL 3 directly.
- *Blending off*: no type blends while `GL_BLEND` is off, whatever the blend function or the alpha (solid untextured and screen types).
- *Culling*: `GL_CULL_FACE`, `glCullFace` and `glFrontFace` travel with the render type (raw geometry; model boxes stay two-sided). A
  render context starts with culling off, as the emulation always drew both sides; only legacy code that switches it on itself culls.
- *Depth function* in the world as well as in screens (`GL_GREATER`, `GL_EQUAL`...), carried by the type.
- *Flat shading*: `glShadeModel(GL_FLAT)` gives every corner of a primitive its provoking vertex's colour as it is emitted (the last vertex,
  the first of a `GL_POLYGON`).
- *Colour mask*: a `glColorMask` change draws what was batched first, in every context (an alpha-only clear after batched sky geometry kept
  only its alpha: the Betweenlands' sky rift).

**Sodium and model data.** Sodium meshes chunks with `BlockRenderer.renderModel`: `PlatformModelAccess.getModelData(slice, model, state, pos,
data)` (NeoForge: `BakedModel.getModelData` on the `LevelSlice`), `getModelRenderTypes` (`getRenderTypes(state, random, data)`) and per type
`getQuads(state, side, random, data, type)`, so legacy block renderers run once per block on the meshing thread exactly as with vanilla's
section compiler; quads without a cull face are never culled. The `LevelSlice` clones the blocks and block entities of the section and a
2-block border, the range legacy renderers read.

**Not covered.** Legacy code that binds a framebuffer of its own while the level is drawn (1.12.2 `Framebuffer.bindFramebuffer`) draws into
it only until the next draw: Iris binds its gbuffers when it applies a program. Iris's `block.properties` ids do not know legacy blocks, so a
pack treats them as plain blocks (no waving leaves, no emissive ores).

## Colored block light (RPLE colors for Colorful Lighting)

1.7.10 packs colored their lights with RPLE. It patches the old engine and is not hosted, but its colors are kept: with the modern Colorful
Lighting installed (`colorful_lighting`), the generated resource pack holds `light/emitters.json` and `light/filters.json` for the legacy
blocks (`compat/rple`). The colors come from, first match per block:

1. `config/rple/custom_colors.json`: the user's own file.
2. `config/rple/generated_colors.json`: the dump RPLE wrote in the 1.7.10 instance. Vanilla blocks listed with `light_value:N` are ignored (no color was chosen for them).
3. The colors mods register through RPLE's API in its registration event (`BlockColorRegistrationEvent`). Legacy Connector hosts RPLE's
   API (its own implementation under `com/falsepattern/rple/api`, bridge `bridges.rple.enabled`; RPLE itself never loads), posts the event once
   after every mod has loaded, and so also gets colors that mods register in loops or work out while loading.
4. The default table in the user's own RPLE jar and the calls of other mods' jars in `mods` or `mods/1.7.10`, read from the class files.
   The named colors (`DefaultColor`) take the values of the user's RPLE jar when it is there.

Colors worked out while the game runs: blocks that implement RPLE's `RPLECustomBlockBrightness` or `RPLECustomBlockTranslucency`, entities
with `RPLECustomEntityBrightness`, items with `RPLECustomItemBrightness`, and the entity and item color functions mods register, are asked
by Colorful Lighting each time it needs the color, through its light color provider API (`LightColorProviders`). A block's answer is cached per position and asked again when the block or its block entity changes, plus a slow
round-robin refresh. An upstream Colorful Lighting without that API keeps only the colors of the files (one log line says so). Colors given to
vanilla's block fields are still skipped.

Palette names, `light_value:N` and `0xRGB` work as in RPLE. Ids are the 1.7.10 ones (`Mod:block` or `Mod:block:meta`); renamed ids, subtypes that
became blocks of their own, deepslate twins of ores and vanilla's flattening are followed, and a metadata value becomes the state `meta=N`.

A resource pack that colors a block always wins. `custom_colors.json` wins over Colorful Lighting's built-in colors, the other sources do not.
A block nobody colors gets no entry, so Colorful Lighting takes its color from the texture. The log has one line on the sources and one per
file (`LegacyConnector/Light`), with the number of entries skipped. Jars without registrations are remembered in
`.legacyconnector/light-color-jars.txt`.

## Modernized vanilla art (`modernizeTextures`)

Legacy mods copy or paint on the vanilla art of their time. With `modernizeTextures = true` (default, see [Configuration](Configuration.md)) the
generated pack replaces exact copies of old vanilla block, item and GUI textures by the modern 1.21.1 texture of the same thing, and
the old vanilla base (stone, cobblestone, planks, furnace, wool...) under a mod's own painting by the modern base (the mod's pixels
stay). The matching uses a table of fingerprints, never Mojang's pixels: `src/main/resources/legacyconnector/legacy/texture-fingerprints.txt`,
written by `tools/gen_texture_fingerprints.py`. The log has a line per mod: `<mod>: modernized N textures (X exact copies, Y backgrounds)`.

Vanilla art covered (each version's textures that differ from the later ones are in the table, so a mod copying any of them is recognised):

| Version | Source of the old art | Where the mod's copies are looked for |
|---|---|---|
| Beta 1.7.3 | `terrain.png`, `gui/items.png`, `gui/*.png` of the b1.7.3 client (tile index -> 1.4.7 index table) | the sprites `AssetsB173` generates (sheet tiles, ModLoader overrides): `textures/block/b173/*` of the generated pack |
| 1.4.7 | `terrain.png`, `gui/items.png`, `gui/*.png` (index table `v1_6_4/sheet-terrain.tsv`, `sheet-items.tsv`) | the tiles `SheetCutter` cuts from the mod's sprite sheets (`assets/legacy147/textures/blocks/<sheet>/<n>.png`) and its single textures |
| 1.5.2 | `textures/blocks|items/*.png` (camelCase names matched to 1.7.10 names by name or pixels) | the mod's texture files |
| 1.6.4 | `assets/minecraft/textures/blocks|items|gui/container` | the mod's texture files |
| 1.7.10, 1.12.2 | the client jars | the mod's texture files |

Regenerate the table with the client jars from the Mojang version manifest (`https://launchermeta.mojang.com/mc/game/version_manifest_v2.json`;
download only from `launcher.mojang.com` / `piston-data.mojang.com` and check the sha1), extracted outside the repository:
`tools/gen_texture_fingerprints.py <1.7.10 jar> <1.12.2 jar> <1.21.1 jar> --b173 <jar> --147 <jar> --152 <jar> --164 <jar>`.
Not covered: entity (mob) textures (their layouts changed), animated textures (water, lava, fire, portal keep their frames) and
sheets of 1.5.2/1.6.4 mods that have no vanilla counterpart. Offline report: `./gradlew checkLegacyMod -PlegacyJar=... -PkeepDir=<dir>`
keeps the translated jars, then `./gradlew textureReport -PlegacyJar=<dir>/a.translated.jar`. Pictures: `docs/screenshots/modernize/`.

## The player's eye in legacy rendering (1.7.10)

1.7.10's client player stood at eye level: its `posY` is the feet plus 1.62 (and `yOffset` 1.62), and legacy renderers place things
relative to it (particle renderers that set their own camera offset from the viewer, world-space effects translated by `-posY`). The
modern camera lowers the eye when the player sneaks (1.27), swims or crawls (0.4) or sleeps; with `posY` kept at 1.62 everything those
renderers drew sank by the difference (ChromatiCraft's particles dropped when the player pressed shift). So during each frame's world
render (from the sky stage to the end of `RenderWorldLastEvent`) the local player's `posY` and `yOffset` follow the camera's own eye height
(`EntityPlayerSP.mcc$pinEye`, set in `RenderEvents1710`), the same value for every legacy renderer; outside it, and before every client tick,
they are 1.62 again for game logic.

1.12.2 `RenderWorldLastEvent` handlers draw from the view entity's interpolated feet, at world height. A mod that draws positions its
own shifted deep-layer generator recorded (legacy y, floor at 0) would need its drawing moved down by the dimension floor, but the
layer cannot tell those positions from world ones, so it moves none (`RenderShift1122.shiftsWorldLast`; a compatibility patch may name
a mod: CustomOreGen's debug wireframes, #295, sit 64 blocks above their veins without one). Until 2026-12 every mod with a shifted
generator was moved, which hid the world-last effects of ore-adding mods 64 blocks under the ground (Embers' glow particles).

## Legacy HUD overlays: automatic layout and the editor

Old mods drew their meters and readouts where the 1.7.10 or 1.12.2 HUD was empty, usually the top left corner, so a pack of them drew on
top of each other. `client/hud/HudLayout` finds every legacy HUD overlay by itself and keeps them apart:

- **Finding them.** Every handler of a legacy HUD event (`RenderGameOverlayEvent` of 1.7.10 and 1.12.2, per element type, and the
  `RenderTickEvent` many 1.7.10 mods drew their HUD from) is one overlay. The event bus calls a hook around each such handler
  (`ReflectiveEventBus.HudHook`). While the handler runs, its drawing is measured: legacy tessellator quads (`RenderContext.quad`) and every
  `GuiGraphics` fill, gradient, blit, string and item (`GuiGraphicsHudMeasureMixin`). An overlay's shape is a list of pieces: draws within
  4 pixels of each other join one piece, draws apart stay apart (at most 12 pieces, then the closest merge), so a handler that draws a meter in
  one corner and a label in another is two small pieces, not one box over half the screen. The shape is what it drew over the last one to two
  seconds, so a number that changes width doesn't make it jump; one not drawn for a second is inactive (it is shown only sometimes).
- **Grouping.** One mod's overlays whose pieces touch move together (the mod drew them as one, e.g. a frame in one handler and text in
  another). A mod is its id and its version: a 1.7.10 mod and its 1.12.2 version in one pack are two mods.
- **Pinned.** Pieces over more than a quarter of the screen (vignettes, helmet, portal and scope views) are no part of the shape, and their
  overlay stays where its mod draws it (a move would shift the vignette off the edge). So does one with a small piece centred on the
  crosshair (a charge ring). Pinned overlays still keep the others away; anything else drawn in the middle of the screen is laid out like the rest.
- **Automatic layout** (on by default). Clusters are placed in a fixed order: hand-placed ones, then pinned ones, then the rest. One whose pieces
  overlap pieces already placed moves by the smallest step that clears all of them (a piece beside the edge of what is in its way, or the
  shape against a screen edge). Whole-HUD overlays (ALL, TEXT, render tick) also avoid the hotbar and status bars and the effect
  icons in the top right corner. Overlays drawn for one vanilla element (they replace or decorate that element) only avoid each other.
- **Before they show.** Which handlers exist is known from the event buses (`ReflectiveEventBus.handlers`) as soon as the mods have loaded, but
  not where they draw: a mod works that out while drawing. So each overlay's last shape is saved in `config/legacyconnector-hud-shapes.json`
  (with the GUI size it was measured at; at another size each piece keeps its distance to the nearest screen edge or the middle), and the layout
  finds a place for every remembered hidden overlay against what is on the screen, so it appears there from its first frame. Hidden overlays
  take no room. One that appears goes around the overlays already showing, they don't move for it. The first time an overlay ever draws it can
  still overlap another for one frame, and so can two hidden ones that appear together.
- **Moving** is a translation of the GUI pose around the handler, in a render frame of its own (legacy code that reloads the frame's matrix
  keeps the move), so the mod still draws everything itself.
- **Editor.** Options > "Legacy HUD..." (also in Legacy Connector's config screen) opens `HudLayoutScreen`: every overlay drawn this session is
  a set of boxes (its pieces) over the live HUD (white: in place, blue: moved by the layout, yellow: placed by hand, grey: pinned; pinned ones
  can still be dragged). Overlays not drawn yet this session are outlines without fill where they were last
  time, and "Not seen yet" lists the handlers that have never drawn (some never will: mods use these events for other things too).
  Drag a box to place it, right-click to hand it
  back to the layout, "Auto arrange" turns the automatic layout off, "Reset all" clears every placement.
- Placements and the auto switch are saved in `config/legacyconnector-hud.json` (`{"auto": true, "offsets": {"<handler>#<element>": [dx, dy]}}`,
  GUI pixels from where the mod draws it; a placement is kept on screen when the window gets smaller).

Not covered: the boss bar and the chat are not obstacles, and modern mods' HUD layers are not measured (only legacy overlays move).

## Legacy loading screen (early window)

The loader jar also offers FML's early loading window dressed as the Forge loading screen of 1.7.10 and 1.12.2: a white page, the old
Mojang logo in the middle, Forge's animated anvil in the bottom right corner, the memory bar and the progress bars in black. Turn it on in
`config/fml.toml`:

```toml
earlyWindowProvider = "legacyconnector"
```

The window itself is FML's (`DisplayWindow`: the window, bars, memory bar, font, the hand-over to the game and the loading overlay).
`loader/.../earlywindow/LegacySplashWindow` sets FML's colour schemes before the window starts (the light one white and black, the dark
Mojang Studios background one black and white) and swaps FML's elements for its own: the old Mojang logo where FML draws the Mojang Studios
one (NeoForge's loading overlay, which adds that logo when the game's first resource reload starts, is kept from adding it on top), Forge's
anvil in the bottom right corner where FML draws its fox (FML's NeoForge version line is left out), and `LegacySplashBars` for FML's memory
and progress bars: three quarters of the window wide (FML's are a fixed 400 pixels), and above FML's two progress bars a first one with the
legacy FML stage ("Construction 1/7", "PreInit 2/7", "Init 3/7", "IMC 4/7", "PostInit 5/7", "LoadComplete 6/7", "Available 7/7"). Legacy
mods' own phases give their stage; NeoForge's steps are mapped onto them (mod construction: Construction; registry initialization, config
loading, registration: PreInit; common and sided setup: Init; IMC: IMC; complete loading: LoadComplete; registry lock: Available), and the
stage never goes back (legacy mods load inside NeoForge's registration step). The old Mojang logo is Mojang's art and is not shipped: it is read from the
player's own Minecraft 1.12.2 (else 1.7.10) client jar wherever a launcher keeps it (the same lookup as the coremod hooks, without the
download); without one, FML's Mojang Studios logo stays. Forge's anvil (`legacyconnector/earlywindow/forge.png`, from Forge 1.12.2) is
LGPL 2.1 and ships with its notice. Under this window the game also shows Forge 1.12's "ModelLoader" bars for 1.21.1's model loading
(`client/ModelLoaderProgress`: block states, item models, baking, each labelled with the model at work). If anything fails, FML's own
screen stays and the log says why. The default stays `fmlearlywindow`.

To look at it without watching a launch: set the provider in `run-clienttest/config/fml.toml` and run
`./gradlew runClientTest -PtestWindow=visible -PsplashShots=<dir>`; the screen saves what it shows every two seconds as
`<dir>/splash_NNN.png` (`-Dlegacyconnector.splashShots`).

## Old or new style textures (`textures.style`)

`modern` modernizes legacy mods' copies of old vanilla art (`modernizeTextures`), their ore backgrounds (`oreBackgrounds.*`) and leaves
(`textures.modernLeaves`). `legacy` is the reverse: those passes are skipped, so legacy textures keep their old art, and modern mods' ore
textures drawn on the modern stone get Programmer Art's stone in its place (`core/emulation/OreTextureSweep`, pixels that equal the modern
stone at the same place, when at least 30% of the texture does). `auto` (the default) is `legacy` while the Programmer Art resource pack
is on and `modern` otherwise; switching the pack rebuilds the generated pack with the other style.
