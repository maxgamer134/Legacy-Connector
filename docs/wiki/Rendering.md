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
  org.kylebeep.legacyconnector.core.pack.LeafModernizer <1.21.1 client jar> <out dir> <legacy jars...>` converts the
  leaf textures of jars offline and writes before/after pictures.
- **Blocks:** the generated block models cover cubes, partial blocks, plants, crops and stairs. Blocks drawn by an
  `ISimpleBlockRenderingHandler` get a model that runs the handler while the chunk is meshed: the Tessellator
  captures its quads (`RenderBlocks` implements the face renderers) and they become the block's baked quads.
  Tile entity special renderers (`TileEntitySpecialRenderer`) run in the render context like entity renderers.
  A renderer a mod bound to the game's `TileEntitySign` draws the game's signs (`core/client/ReplacedSignRenderer`, 1.12.2 and 1.7.10 families); its `super`
  call draws the modern sign. For the game's other tile entities (chests, skulls, banners) a mod's renderer is not used yet.
- **Cracks:** while such a block is being broken its handler is asked once more with the crack picture set (`hasOverrideBlockTexture`), as 1.7.10
  did, and may draw another shape for them; no world pass runs then (`ForgeHooksClient.getWorldRenderPass()` is -1). One that fails then gets the
  cracks of its usual look (`Cracks1710`, `BlockCracksHandlerMixin`).
- **Items:** Forge `IItemRenderer`s and 3D `ISimpleBlockRenderingHandler` inventory renders draw through a
  `builtin/entity` model. `AdvancedModelLoader` loads Wavefront OBJ models for renderers. Items whose icon follows the stack
  draw through that model too; a tool among them (`isFull3D`, no item renderer) gets item/handheld's hand transforms, so it is held
  upright as 1.7.10's `RenderPlayer` held it. 1.12.2 Forge blockstate `transform`s become display sections read back as XYZ angles
  from the composed matrix, also at y = 90 degrees (gimbal lock), where a hand view such as `{y: -90}, {z: 25}` used to lose its
  second turn (a Thermal Innovation Fluxbore was drawn turned towards the camera). Scenarios `held-tools-1710` and `held-tools-1122`
  shoot held tools in first and third person.
- **Display lists** (`glGenLists`/`glNewList`/`glCallList`) are recorded and replayed (`DisplayLists`) against the matrix, colour and texture current at the call; a finished list keeps its actions in an array (found by id without boxing) and its Tessellator draws as assembled quads with their face normals (from the second call on), so a call per frame only writes vertices. Lists with state changes replay those changes as they were recorded. `glIsList` answers whether an id was compiled,
  because model libraries (Traincraft's bundled TMT) call their cached list only while it is true and drop their geometry after compiling it.
- **Immediate mode in the core profile:** `GL11` emulates every vertex, texture coordinate, normal and colour overload (`glVertex2d`/`3i`/`4f`...,
  `glTexCoord2i`, `glNormal3b`, `glColor4b`...) and `glTexGeni`; an overload left out falls back to a no-op, which lost DragonAPI's GUI frames
  (`drawRectFrame` draws `GL_LINES` with `glVertex2d`). `glLineStipple` has no core counterpart and draws solid lines.
  Lines are `glLineWidth` window pixels wide in a screen too, however far the mod has scaled it (a line one unit wide filled ChromatiCraft's
  scaled book pages), and lines in the world write depth when `glDepthMask` is on, so what lies behind them does not cover them later.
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
- **Render types with no shape.** 1.7.10's dispatcher drew 0 to 41 itself and sent every other id to FML's handlers, which drew nothing without one:
  so a negative type other than -1 (Wintercraft's snow globe uses -2) is a block only its tile entity renderer draws, like -1, not a cube.
- Handler quads of one colour get modern face shading and ambient occlusion (1.7.10's baked-in face shade is divided out).
- **Models larger than their block** (a two block high machine) are smooth-lit from the nearest corner of their own cell (`CellLight`, legacy blocks only). The
  game extrapolates past the cell, which overflowed the brightness and drew the top black; Forge's own light pipeline of 1.12.2 kept it in range.
- The Tessellator keeps 1.7.10's `color` (ABGR) and `brightness` fields current, and `RenderBlocks` records each untinted face's shade in `color`: mods read
  them by reflection to cache lighting (AE2's cable bus parts restore the cached colour per face; an unreadable field drew them black).
- **Threads:** the emulated GL state (`RenderContext.State`: frames, colour, bound texture, enables, blend and depth state, matrix modes, glBegin vertices,
  polygon mode) is per thread, and `Tessellator.instance` is a static virtual field (`Tessellator.mcc$get$instance`): a chunk-meshing thread that
  captures a block renderer gets a Tessellator of its own, the render thread keeps the shared one. `ForgeHooksClient.worldRenderPass` is per thread too.
  The render thread never waits for chunk meshing; captures still run one at a time among themselves, as block renderers were written for 1.7.10's
  single chunk thread. `-Dlegacyconnector.renderLock=true` makes the render thread take that lock as well (a mod whose block renderer shares static
  scratch state with its tile or item renderer); the loader sets it by itself when a 1.4 to 1.7 jar holds a `CCRenderState` (CodeChickenLib, or a repackaged copy such as CoFH Core's), whose static pipeline raced between a chunk thread and the render thread (RedNet cables, Thermal Expansion cells flickered or threw NullPointerExceptions).
- **Baked models' own caches** (1.12.2 and 1.13.2 to 1.20.1): a map that a mod's baked model keeps for its quads, made in its constructor or static block, is made as a
  locked one (loader `transform/ModelCaches`, maps in `core/client/ModelCacheMaps`). Chunk sections are meshed by several threads at once, and a plain
  `HashMap` or fastutil map breaks when two of them add to it (`ArrayIndexOutOfBoundsException` in a rehash). Values are made outside the lock, so two threads may make the same one twice.
  Not covered: a mod that walks through such a map while it fills, and caches kept in other classes than the model.
- **Fluid stacks as cache keys** (1.13.2 to 1.20.1): Forge's `FluidStack` was equal to another of the same fluid and tag, whatever the amount; NeoForge 1.21.1's
  compares by identity, so a cache keyed by stacks missed on every draw and grew without end, and filters in sets and records never matched. In translated mods `equals`, `hashCode`,
  records and map calls with a stack as key compare as before (loader `transform/FluidEquality1201`, runtime `migrate/FluidEquality`); NeoForge's own class stays as it is for native mods.
  Not covered: `List.contains`, a `Set<FluidStack>`, method references.
- **Tile entity culling:** a legacy tile entity renderer draws while the camera is closer than its `getMaxRenderDistanceSquared()` (64 blocks by
  default; renderers of big structures return more) and while its `getRenderBoundingBox()` is in the view (infinite boxes always), as 1.7.10 culled
  (1.12.2: the box joined with the block and its neighbours).
- **Zero-size quads** are dropped when a capture is baked: DragonAPI's renderers (all of ChromatiCraft's) end `renderWorldBlock` with four
  `addVertex(0, 0, 0)` so 1.7.10's chunk pass was never empty, which baked into a quad at the world origin in both layers of every such block.
- **Inherited shapes (1.7.10):** 1.7.10 asked `setBlockBoundsBasedOnState` before it drew any block, also when a mod's trapdoor, button, pressure plate or cake only
  inherits it from the game's class. `StateShapes1710` asks that class once per metadata value over a view that holds nothing but the block: a box that follows the
  metadata alone goes into the generated model of that value, one that looks at a neighbour (a portal) is drawn by place. Grass of a mod that inherits its icons is
  drawn by place only where they differ from its model, under snow.
- **Full opaque cubes have no holes:** for a block that is a full opaque cube in 1.7.10's terms (`isOpaqueCube`, `renderAsNormalBlock`, full bounds),
  modern neighbours cull their faces against it. After the handler ran, every face the modern pipeline shows (`Block.shouldRenderFace`) but no
  captured quad lies on is drawn as `RenderBlocks`' standard face with the block's world icon (logged once per block class). A face the handler
  skipped (its view of a neighbour, `isOpaqueCube`, disagreed with the modern occlusion shapes, or its pass logic left it out) showed the sky through
  the terrain (ChromatiCraft's crystalline stone under pylons and rune shrines).
- **Unlit parts:** a face a block renderer drew itself with a dim light of its own keeps that light by day too, down to none (`setBrightness(0)`, a lamp
  without power); a light it was given by the world is left to the game (`OwnLight`).
- **Full-bright parts:** corners a block renderer drew with its own full block light (`setBrightness(240)`, the 1.7.10 idiom for glowing overlays) keep
  that light in the baked quad; the modern pipeline uses the larger of baked and world light, so they glow in the dark.
- **Shadowed text has one depth:** the modern font puts letters 0.03 above their shadow; in 1.7.10 and 1.12.2 screens that step is scaled below the depth
  buffer's (`RenderContext.mcc$drawLevel`), so what a screen draws over a text afterwards covers the letters too.
- **Shimmer of icons the layer draws (1.7.10):** an item whose `IItemRenderer` declines a slot or a hand is drawn as its icon by `LegacyItemRenderer`, which adds
  1.7.10's shimmer for every pass `hasEffect(stack, pass)` names; the game adds none to an item that draws itself.
- **Sky, cloud and weather renderers of vanilla dimensions:** `WorldProvider.setSkyRenderer`, `setCloudRenderer` and `setWeatherRenderer` on the Overworld, the
  Nether or the End draw instead of the game's (1.7.10, 1.12.2 and the versions hosted on them: `LevelRendererProviderHandlersMixin`, one flag test while no
  mod set one; 1.13.2 to 1.15.2: `RenderHandlers1152.changed`, sky and clouds, only in the level they were set for). Mods' own dimensions ask their provider in
  `LegacyDimensionEffects`. A renderer that calls `RenderGlobal.renderSky` gets the game's sky at its own matrix (`VanillaSky`), also while it is still set.
- **Not ours, End in ATM10:** the green/purple band with vertical streaks drawn across the terrain is the Auroras mod (`config/auroras/the_end.json`):
  with Iris's `enableShaders` on it draws at the end of `LevelRenderer.renderLevel` with the depth test off, which covered the terrain when no
  shader pack was actually in use (fixed by the optional pack compat `compat.auroras.irisPackCheck`, see [Configuration](Configuration.md)).
  The small black squares floating everywhere in Nullscape's shadowlands are that biome's ambient `minecraft:ash` particles, as in basalt deltas.
  To find out whether a legacy handler draws something, skip it with `events.skip` (see [Configuration](Configuration.md)).
- **Brightness in slots:** up to 1.14.4 slots had lights of their own (`RenderHelper.enableGUIStandardItemLighting`; Beta turned them another way) and
  flat icons were drawn with lighting off. The shader's slot lights stand elsewhere since 1.15. `SlotLight` gives each vertex of an old item the normal
  that takes the old brightness from them: baked models, item renderers, block handlers, model boxes, and quads a legacy renderer has the game draw
  (`RenderContext.legacyLit`). In screens the lights follow RenderHelper's calls and their matrix. World brightness (`setBrightness`) has no effect in a slot.
  The numbers per way of drawing are in `docs/agent-notes/worker-ndark-2026-12-23.md`; tests `SlotLightTest`, `SlotBrightnessTest`, scenarios `slotlight1710`, `slotlight1122`.
- **Empty slot icons:** a legacy slot's `getBackgroundIconIndex()` (armor outlines from `ItemArmor.func_94602_b`, a mod slot's own icon) is drawn by
  the modern slot as its no-item icon (`LegacySlot.getNoItemIcon`, the icon's sprite on the block atlas). A slot whose icon lives on a texture of
  the mod's own (`setBackgroundIconTexture` to a plain PNG) shows none.
- **Packs mods add at run time (1.7.10 family, 1.12.2 family):** `Minecraft.defaultResourcePacks` and FML's `resourcePackList` are one list, as in the
  original. On the client it holds the pack of every loaded mod before preInit (mods search it, or walk each jar's open zip); those packs are not served
  from there, since the mods' files are in the game translated. Packs a mod adds are served by `legacyconnector_runtime_packs_1710`/`_1122`: above the mods'
  files, below the player's packs (`GeneratedPackOrder`, whatever options.txt says). Coremod hooks in `refreshResources` are asked at each resource load: packs
  added behind the default ones join those, packs added right before the list is loaded (`RESOURCE_PACKS_FORCED`) win over everything
  (`legacyconnector_forced_packs_*`, present only when such a hook is listed).
- **Resource pack files by name:** `AbstractResourcePack.getInputStreamByName` on a player's pack reads `assets/<domain>/...` through the
  modern pack; a name modern locations reject (capital letters, a class-path folder such as a mod's HUD font) is read from the pack's own folder
  or zip entry, and a missing one is the usual `FileNotFoundException`, as on 1.7.10.
- **Light of dynamic blocks:** `getLightValue(world, x, y, z)` is asked with a view that holds the state the light engine asks about at that spot,
  so a block reading its own metadata back sees that state even before the level holds it (an ore's light table indexed by the block it replaces).
- **Drawing from tick events:** old mods draw at any time, also from `ClientTickEvent` and `RenderTickEvent`. `TickDrawing` gives such an event a place: a
  framebuffer of the mod's own gets a render context at the first matrix call or when it is bound (client ticks, the start of the render tick), and the end of the render tick is
  posted from the HUD's or the screen's last event, or after the frame in the overlay's coordinates when neither was drawn. A whole world drawn from a tick
  (`EntityRenderer.renderWorld`) runs outside that context.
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
(fog: GL's linear range and density as the mod's version layer keeps them, `core/glsl/LegacyGlFog`, the frame's fog and density 1 where it set none; lights, material and light model from the emulated `glLight`/`glMaterial`/`glLightModel` state of `core/glsl/LegacyFixedState`, GL's initial values until legacy code sets them; light positions are kept in eye space, transformed by the modelview of the call; a 1.16 mod's program reads the game's two diffuse lights instead, as 1.16's `setupLevelDiffuseLighting` set them). A fragment input the vertex stage never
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
reference (`glAlphaFunc` `GL_GREATER`; `GL_GEQUAL` the same half an alpha step lower, so a reference of 0 passes everything; `GL_LESS`, `GL_LEQUAL`,
`GL_EQUAL` and `GL_NOTEQUAL` count as off there). `glGetInteger(GL_CURRENT_PROGRAM)` answers the bound legacy program.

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

**Buffer targets** (1.7.10/1.12.2 `GL15`, `ClientArrays`): buffer ids are kept in memory for the vertex and index arrays only. An id bound to any other
target (pixel unpack/pack buffers for texture uploads, ...) gets a real GL buffer on its first bind there, and binding 0 there unbinds, so data,
mapping and uploads through it reach the driver.

**Stencil bits** (1.7.10 `MinecraftForgeClient`): Forge 1.7.10 answered 8 stencil bits when it created the display with a stencil buffer; the
layer always answers 8, and the first bit a mod takes (`reserveStencilBit`) gives the main render target its stencil buffer (the 1.21 target has
none by default). OpenMods Lib takes Forge's bits then, so its own framebuffer stencil hooks (its fallback without Forge bits) have nothing to
do. Client scenario `openblocks1710-sky`.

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

## Shader packs: layer-built programs

Some core programs that 1.16.5-1.20.1 code draws with are gone from 1.21.1 (`block` and `new_entity` after 1.19.4, the rest in 1.20.5): `getBlockShader`, `getNewEntityShader`,
`getPositionColorTexShader`, `getPositionTexColorNormalShader` and `getPositionTexLightmapColorShader`. Their 1.20.1 call rows (stage D, which
every 1.16.5-1.19.2 jar passes last) answer programs the layer builds itself. While an Iris shader pack renders the level, Iris 1.8.14 skips
every draw whose program is not one of its own (`MixinShaderInstance.iris$shouldSkipThis`, unless its `allowUnknownShaders` option is on), and
answers its own programs for vanilla's `GameRenderer` getters. A layer-built program would therefore draw nothing under a pack. Iris has no way
to take an extra program (its `ShaderKey` is a fixed enum, and its API registers none), so the layer hands the draw to a vanilla getter instead:

- `v1_20_1/migrate/LayerPrograms1201.pick(own, vanilla)` answers the layer's program normally, and the vanilla getter of the same vertex format
  and element order when the program did not load or while `IrisState.overridingShaders()`: block → `rendertype_solid`, new entity →
  `rendertype_entity_translucent`, position_tex_color_normal → `rendertype_clouds`, position_color_tex → `rendertype_beacon_beam`.
  The element order matters, not only the elements: a draw feeds attribute *i* from the mesh's *i*-th element, and a program binds its
  attribute names in its own format's order.
- `position_tex_lightmap_color` has no vanilla program in its element order. Its 1.17-1.20.4 code is `position_tex_color`'s (texture times
  colour, below alpha 0.1 dropped, times `ColorModulator`; the lightmap coordinates are declared and never applied), so
  `v1_20_1/migrate/LightmapColorDraws1201` repacks such a mesh at upload without the lightmap element and draws it with `position_tex_color`
  (`CompatBufferBuilder.end`, the `BufferUploader.drawWithShader` row, `Render1182.upload`). It does this under a pack, and whenever the
  current program is a `POSITION_TEX_COLOR` one (the getter's fallback when the layer's program did not load). Meshes with a sorted index
  buffer are drawn unchanged.
- 1.16.5 Tesselator draws pick their program by format (`Render1165.shaderFor`); 1.16's `POSITION_COLOR_TEX` maps to the layer's 1.20.1
  format and its program (`PositionColorTexClient1201`).

Without a pack, every draw uses the layer's own program as before. The screen blit program (`BlitScreenClient1201`) is left as it is: screen blits
happen outside the pack's level render, where Iris skips nothing.

## Iris and Sodium

Checked against Iris 1.8.14 and Sodium 0.8.13 (NeoForge 1.21.1) by reading their bytecode. While a shader pack is in use every legacy draw of
the level goes through a render type whose shader is one of vanilla's `GameRenderer` getters, which Iris overrides with the gbuffers program
of the current phase (the emulation's own fixed-function programs, see "Fixed-function state" below, are not used then), and through the batched buffer sources (nothing is drawn immediately with `BufferUploader` during the
level render). The adaptations below apply only while a shader pack is in use and can be switched off with `render.irisCompat`
(see [Configuration](Configuration.md)); Iris is optional and only reached by reflection (`compat/IrisState`). Legacy exponential fog of the GL_EXP2 kind reaches a pack as OptiFine's `fogMode`/`fogDensity` (`IrisExpFogMixin`, a `@Pseudo` mixin that does nothing without Iris); GL_EXP has no Iris equation and stays the linear look-alike.

**Air blocks with a model.** A legacy block that copies air's properties (force fields, light panels) is air to the game and still has a block
model. The vanilla section renderer draws it; Sodium leaves every air state out, so for hosted mods' blocks the meshing task is told to keep it
(`SodiumMeshingDrawnAirMixin`, scenarios `fizzler1165-gaps` and `fizzler1165-sodium`).

**Embeddium in Sodium's place.** Embeddium 1.0 (NeoForge 1.21.1) keeps Sodium's older code under its own names, so the hooks above have thin
counterparts for it in a mixin set of their own (`legacyconnector.embeddium.mixins.json`, applied only when Embeddium is there); the rules sit in classes
both use (`compat/ChunkMeshRules`, `compat/SectionSearch`, `compat/DistanceSliders`). `EmbeddiumCounterpartTest` fails when a Sodium mixin has neither a counterpart nor
a written reason. 1.20.1 mods that use Sodium's old settings classes are led to Embeddium's (`EmbeddiumNames1201`). Embeddium's own look, not
changed by the layer: a block that gives light casts no soft shadow on its neighbours, and a bright seam one pixel wide can show across a wall. Iris does not
run beside Embeddium, so there are no shader packs with it.

**Alpha test and fog per draw (`compat/IrisFixedState`).** A legacy render state's own alpha test and fog (1.16.5 render types' alpha and fog
shards; the 1.7.10 path's `glAlphaFunc` and the fog legacy code set for its world geometry) reach the pack program that draws it through the
uniforms OptiFine packs read: after the program's `apply()` the layer reads back what the program uploaded, writes the legacy values over it and
writes the program's own values back right after the draw, so nothing reaches the frame's other draws with that program (Iris uploads `fogColor`
once per frame). Alpha goes to `alphaTestRef` (Iris also names it `iris_currentAlphaTest`), which a pack uses as "discard below": `GL_GEQUAL r`
is `r`, `GL_GREATER r` the next float above `r`, `GL_ALWAYS` 0, and `GL_NEVER` skips the draw, all exact for a pack that reads it; `GL_LESS`,
`GL_LEQUAL`, `GL_EQUAL` and `GL_NOTEQUAL` have no such form and keep the pack's test (partial, in the degraded report). Iris also adds a test
of its own to each program, `alpha > iris_currentAlphaTest`, and sets that uniform to its `ShaderKey`'s 1e-4 or 0.1: the legacy reference is
written over it too, so particles of 6% strength are drawn under a pack (scenario `particles-faint-pack`). Only a program without that uniform
keeps its own cut-off (reported). Fog goes to `fogMode` as GL's own value (`GL_LINEAR`, `GL_EXP`,
`GL_EXP2`; 0 for no fog, as Iris writes it), `fogStart`, `fogEnd`, `fogDensity` and `fogColor`, and to Iris's `iris_FogStart/End/Color`;
`iris_FogDensity` knows only linear and EXP2, so GL_EXP of density k goes there as EXP2 of k / sqrt(ln 2), equal where both are 1/2
(d = ln 2 / k) and different away from it (reported). A pack that declares none of these hardcodes its own discards and fog: Complementary
Reimagined r5.10.1 reads none of `alphaTestRef`, `fogMode`, `fogStart`, `fogEnd`, `fogDensity`, so there the legacy state reaches only the alpha test Iris adds (a
shader-pack limit, listed as "shader pack does not read the state", not as a loss). Seen in a client, scenario `fixed1165-pack`: exact (upper quad
of alpha 0.3 dropped by GL_GREATER 0.5, a wall fogged to the type's own colour, the next wall drawn by the same program unfogged) plain, with
Sodium and with Iris and the test pack `tools/dev/verify/shaderpacks/lc-fixed-state-probe` (reads the OptiFine uniforms); with Complementary no
crash and the next wall unchanged. The 1.7.10 path the same way, second part of scenario `lightsabers1710-blade` (walls drawn with the shim's
`GL11` and `Tessellator` in a 1.7.10 world render context, `glAlphaFunc(GL_GREATER, 0.5)` and linear `GL_FOG`): exact plain, with Sodium and with
Iris and the test pack; with Complementary no crash.

| Legacy path | Without a shader pack | With a shader pack (Iris program) |
| --- | --- | --- |
| ISBRH blocks (`IsbrhBlockModel`) | baked quads through `ModelData`, cutout and translucent passes | the same: Sodium calls `getModelData` with its `LevelSlice`, `getRenderTypes` and `getQuads` with the data and each type (`NeoForgeModelAccess`) → gbuffers_terrain / water |
| Tile entity and entity renderers, opaque | `entityCutoutNoCull` | gbuffers_entities, gbuffers_block during the block entity phase |
| ... alpha blended | `entityTranslucent` | the same programs, translucent; a model drawn with plain alpha blending at full colour alpha, depth writes on, whose texture has only opaque and clear texels (`TextureAlpha`, read once per texture) draws as `entityCutoutNoCull`, which looks the same: Iris's translucent batch did not stay behind the opaque models drawn with it (Fisk's Heroes' claw lamp layer showed its whole eye cube through the claw) |
| ... additive (glows, halos, beams: `GL_SRC_ALPHA, GL_ONE` or `GL_ONE, GL_ONE`) | `additiveAlpha` / `eyes` | as an item's light below (`packGlow`): the glowing eyes shader → gbuffers_spidereyes, drawn after the pack's deferred passes. `glow`, the beacon beam shader → gbuffers_beaconbeam, only for what a block entity draws into a picture of its own, which cannot wait (the eyes shader becomes the lit gbuffers_block while block entities draw) |
| ... a blended layer of a model that shines by itself (GL lighting off, the lightmap off or held at full block light: a suit's eyes), outside the block entity phase | `shining` | the glowing eyes shader → gbuffers_spidereyes, blended by its alpha, as the game's own see-through glowing layers |
| ... without a depth test (overlays through walls) | `cutoutNoDepth`, `translucentNoDepth`, `untexturedNoDepth`, `additiveAlpha` no-depth | same programs; Iris's batched rendering draws them last (the class of vanilla's no-depth types) |
| ... untextured | `debugQuads` / `lightning` | gbuffers_basic / gbuffers_lightning (falls back to gbuffers_entities) |
| Additive light, and untextured unlit parts, of an item in the world (held, dropped, framed) | as above | light: `itemGlow`, the glowing eyes shader → gbuffers_spidereyes, drawn after the pack's deferred passes, which would paint sky and clouds over it (`LateItemGlow`); unlit parts: plain colour → gbuffers_basic, model boxes too. The beacon beam program cuts faint light into dots and the hand program shades it as a surface |
| GL_LINES | `lines` | gbuffers_line, drawn with the other lines |
| Legacy particles (`AFTER_PARTICLES`) | entity types | `particle`: the particle shader → gbuffers_particles (falls back to gbuffers_textured_lit; gbuffers_weather in the rain phase); additive ones as other light |
| Legacy sky renderers (`LegacyDimensionEffects.renderSky`, custom sky phase) | entity types | `skyTextured` / `skyUntextured`: position_tex_color / position_color → gbuffers_skytextured / skybasic, no depth writes; additive ones (`skyTexturedAdditive`, `skyUntexturedAdditive`) stay additive (`packSky`) |
| Legacy cloud and weather renderers, `RenderWorldLastEvent` (`AFTER_LEVEL`), DragonAPI's entity loop events | entity types | entity programs (drawn into the gbuffers before Iris's composite passes) |
| Screens and HUD (`guiUnlit`, `guiAdditive`, Stated wrappers) | position_tex_color, depth/blend state carried by the type | unchanged: Iris overrides nothing outside the level render |

**Depth of 1.7.10 particles.** Layers 0 to 2 write no depth, as in `renderParticles`. The lit layer (3) wrote it in 1.7.10, so soft smoke cut
squares out of the smoke behind it. On purpose unlike the old game, a lit particle that is one see-through quad writes none either
(`RenderContext.seeThroughParticle`); solid ones and models still do.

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
- *Alpha test and fog* (`LegacyFixedFunction`, shader `legacy_ff.fsh` with generated vertex stages): a type keeps its own shader while the legacy state is one it draws the
  same (the usual `GL_GREATER, 0.1` test; in the world `GL_FOG` on with the frame's fog). Any other alpha function or reference, the alpha
  test off (no 0.1 cutoff: transparent texels drawn with blending off come out opaque, as in 1.7.10), `GL_FOG` off in the world, and fog
  parameters legacy code set itself with `glFog*` (linear, exp or exp2 by eye depth, its colour; kept until the outermost render context
  ends) wrap the type with the fixed-function program of its vertex format (`FixedFunctionPrograms`: one per format, the vertex stage generated
  from the format's attributes, shared with the 1.16.5 render types; the lightmap is sampled per pixel from the interpolated coordinate, as GL's
  lightmap texture unit did, where the core shaders read it per vertex). Untextured
  world geometry with `GL_FOG` on is fogged by the frame's fog. Textured sky geometry drawn with `GL_FOG` on and fog parameters the legacy
  code set itself is fogged with them as well (the Betweenlands' rift overlay); the sky's own fog is unchanged. Textured masks a
  screen draws into the depth buffer only and armour models take the mod's alpha test the same way, and so does Beta (`RendererContextB173.Style`; its
  HUD quads drop only alpha 0). Not used under an Iris shader
  pack (there the pack's program gets the test, also for sky, particles and additive light, whose fog stays the pack's; a faint part survives only
  where neither the pack nor Iris's compiled cut-off drops it first); the system property `-Dlegacyconnector.render.fixedFunction=false` turns the programs off.
- *Projective texture coordinates*: when `GL_TEXTURE_GEN_Q` is on or the texture matrix has a projective last row (a texture projected through
  a projection and model-view matrix, as the Betweenlands' rift projects the overworld sky onto a dome around the camera), the texgen planes
  and texture matrix go to the fixed-function program as two matrices and the coordinates are divided by q per fragment, as GL does. Dividing
  per vertex put corners behind the eye and the shared corners of large quads in the wrong place. Display-list capture and Iris packs keep
  the per-vertex path.
- *User clip planes*: `glClipPlane` and `GL_CLIP_PLANE0..5` (1.7.10 shim, inherited by 1.12.2 and the older versions). The plane is turned
  into eye space with the model-view at the call, as GL does, so a later `glRotatef` turns the geometry and not the plane; the enabled planes
  travel with the render type to the fixed-function programs, which discard what lies behind any of them. `glIsEnabled` reads them back,
  `glPushAttrib(GL_ENABLE_BIT | GL_TRANSFORM_BIT)` saves them. Fisk's Superheroes builds the suit in its fabricator and the glitching
  hologram this way; before, the whole model was drawn. 1.16.5 code that calls `glClipPlane` itself is clipped too: in the
  fixed-function programs, or on the CPU before the upload when a core shader or an Iris shader pack draws (`core/glsl/ClipMesh`, eye space,
  exact). The 1.7.10 path is not clipped under an Iris shader pack (no fixed-function programs there).
- *Points*: `GL_POINTS` (immediate mode, the Tessellator and display lists; 1.7.10 shim, inherited by 1.12.2 and the older versions) draw
  as squares `glPointSize` window pixels wide, facing the camera, as GL rasterised them; `glPointSize` is kept as emulated state (reset with
  the rest) instead of being sent to a core context, which ignores it for the modern shaders. In a screen the square follows the GUI scale
  (JER's ore distribution graphs plot their curves as `glPointSize(1.3)` points). Not covered: points through a mod's own GLSL program
  (user-attribute path), round (`GL_POINT_SMOOTH`) points, and 1.16.5+ code calling LWJGL 3 directly.
- *Lines*: a world line whose ends have different texture coordinates is drawn as a rectangle facing the camera, `glLineWidth` window pixels
  wide, with the bound texture (`LineStrip`; Advanced Lightsabers' Fortify shield); every other line goes through the line pipeline in its
  colour, blended additively when the mod's blend function is. Not covered: textured lines in screens and in captured blocks (colour only).
- *Dashed lines*: with `GL_LINE_STIPPLE` on, a line is cut into the dashes of `glLineStipple`'s factor and pattern before it is drawn
  (`LineStrip.stipple`: counted in window pixels along the line's longer axis, anew for each `GL_LINES` segment, once along a strip). A display
  list that switches it on is not baked. Lines drawn while no camera is known (captured blocks) stay whole.
- *Queries*: `glGet*` and `glIsEnabled` answer the state legacy code set: the alpha function and reference, fog, shade model, matrix mode, and inside a
  legacy frame blend and depth state, which the render types change in the real context. What a renderer reads and writes back is what was there.
- *Logic op*: `GL_COLOR_LOGIC_OP` with `glLogicOp` travels with the render type (the game's types switch it off when they are set up): text
  boxes of mods mark selected text by inverting it.
- *Texture units of client arrays*: `glClientActiveTexture` and `OpenGlHelper.setClientActiveTexture` choose what `glTexCoordPointer` and
  `GL_TEXTURE_COORD_ARRAY` mean: the texture's coordinates, or the lightmap's, which each vertex is then lit with. Arrays of other units are ignored.
- *Blending off*: no type blends while `GL_BLEND` is off, whatever the blend function or the alpha (solid untextured and screen types).
- *Culling*: `GL_CULL_FACE`, `glCullFace` and `glFrontFace` travel with the render type, for raw geometry and for model boxes
  (`ModelRenderer`); lines and points are never culled. A hosted screen starts with culling on, as 1.7.10's `renderWorld` left it; a world render
  context starts with it off, as the emulation always drew both sides, except `RenderWorldLastEvent` (1.7.10 and 1.12.2), which starts with it on
  as both games posted it; an item drawn by an `IItemRenderer` or a block handler
  starts with 1.7.10's state (on in slots, first person, dropped and framed; in third person and on the head only for blocks of render pass 1).
  In a tile entity's or entity's renderer that has not set the state, raw geometry is culled as in the old game, and so are blended model boxes and
  those without thickness: two faces that share one plane flickered through each other. Other model boxes are drawn from both sides there. An item or a mob drawn
  inside such a renderer leaves this as it was. `glIsEnabled(GL_CULL_FACE)` answers the old game's state, on, until legacy code sets it, whatever
  the emulation draws until then.
- *Lighting off*: with `GL_LIGHTING` off in the world, model boxes (`ModelRenderer`) take the same normal as raw geometry (straight up, or
  the slot's normal for an item), which the entity shader lights fully. With their face normals the shader darkened the faces turned away
  from its lights, though GL drew them unshaded (Advanced Lightsabers' white blade core had a grey side).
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
pack treats them as plain blocks (no waving leaves, no emissive ores, and no brighter portal: the packs raise the Nether portal by its id).

## OpenGL calls of old mods

Every call LWJGL 2 offered up to OpenGL 1.4 (with the ARB and EXT forms mods use) does what it did, although the game's core profile
lost most of them. `LegacyGlCallsTest` compares the list of LWJGL 2's methods (`lwjgl2-gl-calls.tsv`) with the shim and fails when a call is
missing or does nothing; the few that may do nothing stand with their reason in `gl-calls-without-effect.tsv`.

| Calls | How |
|---|---|
| `glTexCoord4*`, `glMultiTexCoord*`, `glTexGen*`, `glTexEnv*`, `glInterleavedArrays`, ARB/EXT names of the same | the emulated state and arrays; q is interpolated, not divided at the corners |
| `glSecondaryColor*` with `GL_COLOR_SUM`, `glPolygonStipple`, `glFogCoord*` | the fixed-function programs (`LegacyExtra`, `LegacyStipple0..3`, `LegacyFogDistance`) |
| `glRenderMode`, `glFeedbackBuffer`, `glSelectBuffer`, names | `core/glsl/RenderModes` takes each mesh before it is drawn, cuts it to the view and writes the corners or the hit |
| `glRasterPos*`, `glWindowPos*`, `glDrawPixels`, `glCopyPixels`, `glBitmap`, `glPixelZoom` | `PixelDraws`, a texture on a rectangle of the window |
| `glPixelTransfer*`, `glPixelMap*`, `GL_COLOR_INDEX` | `PixelTransfer`, on the processor, only while one of them is set |
| `glPixelStore*`, the unpack half | `PixelTransfer.Store`: what the mod set, not what the uploads of the game leave in the driver |
| `glMap*`, `glMapGrid*`, `glEval*` | `Evaluators`, into the immediate mode |
| `glEdgeFlag*`, `glPolygonMode` | `LegacyVertices` draws the edges or the corners, without the marked ones; a polygon is its outline |

Limits: the secondary colour and the fog coordinate are one value for a draw, not one per corner. Pixels at the raster position are drawn
without fog and texture. A read into a pixel buffer object, or as a signed or packed type, comes without `glPixelTransfer`,
and so does a copy into a texture that holds depth and stencil in one.
With different `glPolygonMode` for the two faces, all are drawn as the front ones, or as the back ones while the front is culled. Extensions of one maker (NV, ATI, APPLE) are reported as not there, as on a card
of another maker; a mod asks for them before it uses them.

## Textures the game fills or chooses later

Some textures an old mod takes from the game hold their picture later today, or are another one each time:

- **Light map (1.7.10, 1.12.2).** `EntityRenderer.lightmapTexture` has the OpenGL id, the colours and the name (`locationLightMap`) of the lightmap the
  game draws with (`LightmapTexture`, `LightmapColours`). `updateDynamicTexture` shows what a mod wrote until the game works out its next one.
- **Skins in 1.12.2.** `TextureManager.getTexture` of a skin still on its way gives a `ThreadDownloadImageData` without an image; the same
  object gets it when the download is there (`GameSkins1122`), instead of keeping the default skin.
- **Skull owners.** The old games looked the skin up when the owner was set and waited for it; here it is added when the answer comes
  (`FilledProfiles`), and the renderer asks once for an owner a client was told without a skin.
- **Compass and clock (1.7.10).** Each position of the needle and the dial is a picture of its own today; the icon a mod gets from the item is the one for
  where the player looks now (`VanillaModelIcons.turningName`).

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
written by `tools/gen_texture_fingerprints.py`. Ore textures on stone, netherrack or end stone belong to `oreBackgrounds.*`; ores on any other old
ground (sand, gravel) are matched here, and in 1.12.2 mods also ores on a rock in slightly other greys than the old stone, as long as it is light and
dark in the same places (a planet's own rock is not). `oreBackgrounds.enabled = false` keeps all of them. The log has a line per mod: `<mod>: modernized N textures (X exact copies, Y backgrounds)`.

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
A mod that brings blocks of later versions often keeps their art in `assets/minecraft/textures` (the doors of the other woods in a 1.7.10 mod). Its own
game had no such texture, today's has one for its own block, so the mod's file is not laid over it: only the mod's block shows it
(`resource/vanilla-textures-added.tsv` lists the names). A vanilla texture the mod's game did have is still replaced, as it was there.
Not covered: entity (mob) textures (their layouts changed), animated textures (water, lava, fire, portal keep their frames) and
sheets of 1.5.2/1.6.4 mods that have no vanilla counterpart. Offline report: `./gradlew checkLegacyMod -PlegacyJar=... -PkeepDir=<dir>`
keeps the translated jars, then `./gradlew textureReport -PlegacyJar=<dir>/a.translated.jar`. Pictures: `docs/screenshots/modernize/`.

## Entity shadows (1.7.10 to 1.4.7)

A legacy entity's shadow is the one its `Render.renderShadow` drew: the radius is the renderer's `shadowSize`, times a living entity's
`getRenderSizeModifier()` and halved for a child, the darkness its `shadowOpaque`, and the blocks it falls on and its fading are measured
from `posY + getShadowSize()` (Forge's default is half the entity's height, so a tall mob's shadow on the floor is fainter than a modern
one; mods return their own, 0 for projectiles). The shadow stays on the same blocks; only its source moves (`ShadowOffset1710`, through
the same `EntityRenderDispatcher` hook as Beta entities' `ShadowOffsetB173`).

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
layer cannot tell those positions from world ones, so it moves none (`RenderShift1122.shiftsWorldLast`), except a mod a compatibility
patch names: CustomOreGen (`compat/mods/customoregen/ConfiguredVeins`, #295), whose debug wireframes sat 64 blocks above their veins. Until 2026-12 every mod with a shifted
generator was moved, which hid the world-last effects of ore-adding mods 64 blocks under the ground (Embers' glow particles).

## 1.12.2 world events and the renderer as a listener

A 1.12.2 `World` plays its level events, global sounds and particles on the modern level itself, then tells the legacy
`IWorldEventListener`s it holds. 1.12.2's `RenderGlobal` was one of those listeners and played the events; the shim's `RenderGlobal`
is not in the list (the modern level renderer gets the events). Some mods take the renderer out of the list and put a wrapper in its
place that hands every event on to `RenderGlobal` (Dynamic Trees does, to draw the break progress of whole branches). So the shim's
`RenderGlobal` implements `IWorldEventListener` as 1.12.2's did, and its `playEvent`, `broadcastSound` and `spawnParticle` do nothing while
a world is telling its listeners (`World.mcc$dispatching()`): that event is already playing. Called directly by a mod, they play the event
on the client. `playRecord` always plays, because no world plays records itself. `playSoundToAllNearExcept`, `onEntityAdded` and
`onEntityRemoved` are empty, as they were in 1.12.2.

1.12.2's own screens that mods open (main menu buttons, Custom Main Menu actions) become the modern screens that do the same job, with the
open screen as their parent (`ClientGui1122`): options, language, sounds, video, controls, and since 2026-12-21 skin customization
(`GuiCustomizeSkin`), chat settings (`ScreenChatOptions`) and the snooper settings (`GuiSnooper`, shown as the modern telemetry screen, its
successor). Not tested in a game client.

## 1.8 to 1.12.2 item and block models (client)

- **Blended block items.** 1.12's item renderer blended every item; the game cuts out a block item unless its block is on the translucent layer.
  A block item drawn with the cutout sheet only, whose own textures have half-transparent texels (a stained pane), gets the translucent
  item sheet (`BlendedBlockItems1122`). 1.13.2 and 1.14.4 mods too: the game went over to the block's layer in 1.15.
- **Small and odd sprites.** The smallest sprite decides how many mip levels the whole block atlas gets, so one 1x1 or 18x18 sprite of an old mod made every distant
  block flicker. `client/EvenSprites` stitches such sprites larger, their pixels repeated: a coordinate within the sprite shows the same pixel as before.
- **Only the nearest see-through face (1.6.4 and older).** With fancy graphics those versions drew the see-through layer for the depth first and then in colour,
  so faces behind a see-through face were not seen; from 1.7 on all are. `FrontmostLayer` leaves out what a 1.6.4 or older (or Beta) mod draws between two equal full
  blocks: a wall of framed glass shows one frame, not one per block. A see-through wall behind another one is still seen through it.
- **Half see-through texels in the cut-out layer.** From 1.7 to 1.16 terrain was cut off at alpha 0.5; the modern `cutout` type cuts at 0.1, and with
  Sodium `cutout_mipped` does too. Faces of those versions' cut-out blocks whose texture has texels between the two (stained glass in an oven's door)
  are drawn with a copy of the sprite in which those texels are empty (`client/HoledSprites`, stitched into the block atlas as
  `legacyconnector:holed/...`), so they are holes in every layer and with every shader pack. `client/FaintCutout` picks the faces; those of a 1.7.10
  block renderer and of models a mod wrote in code (`Models1122.ModernView`, `Render1182.getQuads`) are looked at as they are drawn.
  A face without a copy (a sprite made in code, a face across several sprites) gets a vertex alpha of 0.2 instead, never both; shader packs may ignore
  it. Such a face must never be drawn in the mipped layer: its limit of 0.5 drops every texel, and falling and pushed blocks use the game's own shader
  also with Sodium. So with Sodium it moves from there to the plain layer (without mipmaps). For models of 1.8 to 1.12.2 written in code the move
  begins with the first such face one shows, and the chunks are meshed once more; those of 1.13.2 to 1.16.5 do not move. Up to 1.6.4 the limit was
  0.1, as it is now.
- **Metadata an item never lists.** A model registered for a damage value outside the item's `getSubItems` (the paint on a brush) has no
  modern item of its own; the listed item carries all of them and picks one by the stack's metadata (`ModelLoader.mcc$unlistedModels`).
- **UVs past the texture.** `ModelUv1122` ends a face's uv at the edge of its texture. Past it lies whatever the atlas put there.
- **Paintings.** `RenderPainting` draws an `EntityPainting` a mod made only to draw it (no modern entity behind it) with the art set on it.

## Selection boxes larger than their block (1.7.10)

A block with its own `collisionRayTrace` and a `getSelectedBoundingBoxFromPool` that leaves its cell (a hatch of 2x3x2 cells answers one 2x2
lid from each) is hit and outlined by that whole box where the look meets it, as in 1.7.10 (`LegacyBlockCore.wholeSelection`).
Without a trace of its own a block is clicked and shot by its bounds (`Block.collisionRayTrace`), and `getSelectedBoundingBoxFromPool` is only drawn: larger,
smaller or beside the cell, or nothing for an empty box (`LegacyBlockCore.tracedBounds`, `core/DrawnWhole`).

## 1.12.2 chat screens, toast stacks and the server ping (client)

- **Chat screens.** A 1.12.2 `GuiChat` opened as itself is the modern chat screen. A mod's subclass (JourneyMap's chat over its full
  map) is shown as the legacy screen it is, so `GuiChat` carries 1.12.2's own chat: the input line, up and down through the sent
  messages, Tab completion (`setCompletions`), page up and down and the wheel scrolling the chat, clicks and hovers on chat components
  (`GuiNewChat.getChatComponent`, `GuiScreen.handleComponentHover`), and Enter sending the message. While such a screen is open the modern
  chat counts as open (`ChatComponentLegacyChatMixin`), so it shows its whole history as it did in 1.12.2.
- **Toast stacks.** The game's own toast stack is the modern one. A mod that puts its own stack in place
  (`mc.toastGui = new MyGuiToast()`, Toast Control) gets 1.12.2's stack: the `visible` slots, the `toastsQueue` (a mod's queue decides
  which toasts get in) and `GuiToast.ToastInstance`'s slide in and out. That stack replaces the modern one (`ToastComponentLegacyStackMixin`):
  toasts the game adds enter it as their 1.12.2 class (`AdvancementToast`, `RecipeToast`, `SystemToast`, `TutorialToast`; a native mod's
  toast is a modded one), the game's lookups (a system toast updating itself) search it, and the game draws it in place of the modern stack.
  A modern toast wider or taller than 1.12.2's 160 by 32 slot (a long or multi-line system toast) is scaled down to fit the slot, against
  its right edge (`LegacyToasts1122.fitInSlot`), so it covers neither the next slot nor the screen edge.
- **Tutorial toasts.** A mod builds 1.12.2's `TutorialToast(Icons, title, subtitle, progressBar)` (VoxelMap): it is the modern tutorial toast
  with the icon of the same name, `hide()` and `setProgress()` drive it.
- **Tutorial.** `Minecraft.getTutorial()` is 1.12.2's tutorial over the modern one: `TutorialSteps` and `gameSettings.tutorialStep` are the
  modern steps and option by name, and `setStep` sets both. A mod's own `ITutorialStep` in the tutorial's private `tutorialStep` field
  (VoxelMap puts its welcome step there by reflection) is the tutorial's step, as in 1.12.2: while it is there the modern tutorial ticks it
  and hands it the movement, mouse, look, block-hit, inventory and pickup input (`TutorialLegacyStep1122Mixin`) in place of its own step;
  when the mod's step sets the next step, the modern tutorial takes over again.
- **Player list.** `GuiPlayerTabOverlay` is the modern tab list: `header`/`footer` are the server's, `getPlayerName` follows 1.12.2's rule
  (display name, else the name with the team's prefix and suffix), `drawPing` and the hearts of `drawScoreboardValues` are the modern list's
  own (a number objective is drawn in yellow at the right end, as 1.12.2 did), and `NetworkPlayerInfo.getPlayerTeam()` is the player's team.
- **Server ping.** `NetworkManager.createNetworkManagerAndConnect` opens a modern client connection; the mod's status handshake
  (`C00Handshake` into `STATUS`) starts the modern status handshake, `CPacketServerQuery` and `CPacketPing` are the modern status and ping
  requests, and the server's status and pong reach the mod's `INetHandlerStatusClient` on the network thread, as in 1.12.2 (FTB Utilities'
  `/ping`). Mods may open status connections only: a login handshake is refused with a warning.
- **Level views inside the frame.** A 1.15.2 to 1.20.1 mod may call `LevelRenderer.renderLevel` with a camera of its own while the frame is being drawn
  (the far side of a portal, limited by the stencil; a mirror into the mod's target). `client/NestedLevelRender` makes that call between saving and
  restoring what 1.21.1 keeps of the frame: cull frustum, visible sections, translucent sort position, dispatcher cameras, model-view, projection, fog,
  lights, the stencil and the other GL state, targets and viewport. The mod's target, stencil and main camera stay in force. A GL clip plane that is on
  becomes the near plane of the projection, since no 1.21.1 terrain shader knows clip planes; that spreads the depth anew, so the view's depth is
  emptied afterwards and what the mod draws on the opening (a rim) passes its depth test. Sections come from the view's frustum without an occlusion
  search (a portal's camera often stands inside rock); Sodium searches for the view and again for the rest of the frame, and Iris's fields of the running
  level render are kept. A translucent terrain layer
  of the mod's own is drawn as the game's (`LevelRendererNestedLayerMixin`). With a shader pack on nothing is drawn. `NestedLevelRender.probe()` and
  `stage()` tell a scenario where a view is lost. A failure is logged once and switches such views off;
  `-Dlegacyconnector.nestedLevel=false` does too. Mods that draw a whole frame after the game's (`GameRenderer.renderLevel`: SecurityCraft's feeds,
  a photo) go through `NestedLevelRender.wholeFrame`, which has Sodium search for that camera. Scenarios `portalmod1165-view` and
  `portalmod1165-view-sodium`; not seen in a client yet.
- **Second world views.** `EntityRenderer.renderWorld` called by a mod (camera monitors, SecurityCraft's frame feed) draws a whole frame from
  the render view entity into the framebuffer bound last (`client/SecondWorldView.renderWorld`, version-neutral). It uses the game's field
  of view and render distance and the compiled sections in that view's frustum, nearest first. Sections in the view that changed since they
  were compiled are rebuilt, as 1.12.2 updated the chunks of the view it drew (a chest placed where only the camera looks shows up after
  the rebuild). The main view keeps its state: its target, cull frustum, visible sections, view area, translucency sort position,
  projection, fog and the block entity and entity dispatchers' cameras are restored, and its own visibility and compile passes are skipped
  for the frame (`LevelRendererSecondViewMixin`). A second view inside a second view draws nothing. Under Sodium, Sodium's own render lists
  are built for the second camera, and the next main frame has Sodium search again from the main camera (`compat/SodiumSecondView`,
  reached reflectively; it does nothing without Sodium). Under a shader pack the view has its own frame in Iris: its own shadow map pass and
  its own previous camera, and the ground Sodium holds is drawn by Sodium only. A place outside the player's view distance: 1.12.2 mods add
  the player to its chunks (`PlayerChunkMap.getOrCreateEntry(x, z).addPlayer`), and 1.12's client kept every chunk it was sent. The server
  tracks those chunks (`core/ExtraChunkTracking.watch`) and names them to the client, whose chunk cache keeps them beside its own square
  (`core/FarChunks`, `ClientChunkCacheFarChunksMixin`) until the mod removes the player or the player has been there and leaves. As in
  1.12.2 a watched chunk is loaded for the watch and stays loaded until its last watcher is gone (the save passed over the chunks of the
  player map); a ticket does that here. Scenarios `securitycraft1122-feed-far` (a camera 400 blocks away), `securitycraft1122-feed-server`
  (the same on a dedicated server) and `securitycraft1122-watched-chunks` (nothing else holds the chunks; two players). On 1.7.10 (and 1.6.4) a mod's `renderWorld` draws into the framebuffer object it
  bound itself, often a raw one made with GL calls, at the viewport it set (`client/BoundGlTarget`, `v1_7_10/client/SecondView1710`);
  with the main target bound, or from a coremod hook of the main frame's world draw, the call does nothing, since the game draws its own
  view. 1.7.10's chunk lists (`RenderGlobal.sortedWorldRenderers`) are not read there: the view picks the game's sections in its
  frustum. Scenario `secondview1710-frame`. **Open gap (LookingGlass 1.7.10):** LookingGlass draws its windows
  with `renderWorldToTexture`, which binds its own framebuffer and calls `renderWorld` on a camera in a separate client-side copy of
  the viewed dimension (its `ProxyWorld`, filled from its own chunk packets). The layer draws the level the player is in from that camera,
  so a window onto another dimension shows the wrong world. The jar links, but six members it uses for that copy are stubs:
  `WorldClient.doPreChunk`, `invalidateBlockReceiveRegion` and `removeAllEntities`, `RenderManager.set(World)`, `Chunk.fillChunk` and a
  firework particle constructor. A faithful view needs the second view to draw a level other than the player's. Not started.
  The chunk-search members such mods use are 1.12.2's: `RenderGlobal.ContainerLocalRenderInformation`,
  `renderContainer` (a `VboRenderList` that collects and empties per layer; the game draws the terrain), `ListedRenderChunk`, and
  `RenderChunk.boundingBox`/`deleteGlResources`. `RenderChunk.compileTask` is null: the game's section compiles are no 1.12.2 task.
  On 1.12.2 the frame first runs the game's `RenderGlobal.setupTerrain` (a no-op the mod may hook, as SecurityCraft does for its feed). When
  the mod has then filled `renderInfos` with the chunks it chose, the view draws those instead of picking its own: a chunk of the game's
  grid, or a mod-made chunk at a place inside the grid, draws the game's section there; a mod-made chunk outside the grid is compiled for
  the view with the game's section compiler and drawn after the level with its block entities (`client/DetachedSection`; compiles within a
  2 ms budget per frame, nearest first, freed when the mod frees the chunk or drops it). Under Sodium the game's sections come from
  Sodium's own search over the view's frustum, so a frame of mod-chosen chunks draws every game section in view, not only the chosen ones
  (the out-of-grid chunks are still the mod's alone). Chunks the mod queued in `chunksToUpdate` are
  taken for the frame. A mod-made chunk keeps 1.12.2's update flags (`setNeedsUpdate`/`needsUpdate`), and the game's `RenderGlobal.viewFrustum`
  is a 1.12.2 `ViewFrustum` that passes every section the game marks dirty through `markBlocksForUpdate` with the section's block range, so a
  mod that hooks it marks its own chunks (SecurityCraft's `ViewFrustumMixin`); `updateChunkPositions` does nothing, since the game moves its
  sections itself. Sodium replaces the level renderer's dirty-marking methods, so under Sodium the sections come from its
  `SodiumWorldRenderer.scheduleRebuildForChunk` (`compat/SodiumSectionDirtyMixin`). The view stands at the entity's eyes (a new 1.21.1
  `Camera` starts at eye height 0 until it ticks), and while it draws, the level renderer's rebinds of the main target also set the
  viewport: `renderLevel` otherwise keeps the window-sized entity outline target's viewport, and entities and block entities land at window
  scale in a smaller target. `SecondWorldView.lastFrameReport()` (with `-Dlegacyconnector.secondViewProbe=true` or `setProbing(true)`; off by
  default, since it reads the depth buffer back) says what the last frame drew and where its first block entity landed. A hidden client ran the generic path, with and without the performance mods, before the section rebuild, the Sodium
  lists and the mod-chosen chunks were added. The client scenario `securitycraft1122-frame` (a stand's view of a chest, then a frame of
  one mod-chosen chunk) passes with and without the performance mods; the out-of-grid compile and SecurityCraft's own frame block are
  not tested in a client yet. A second view begins with 1.12.2's `updateFogColor`, for the hooks mods have there (the background of a camera's
  picture); while the game looks through a 1.12.2 mod's entity, the zoom comes from 1.12.2's `updateFovModifierHand`
  (`GameRendererLegacyFov1122Mixin`). Hooks in `renderWorldPass` and on `hideGUI` in `updateCameraAndRender` have no place yet. Scenarios
  `securitycraft1122-feed`, `securitycraft1122-zoom`.

Not tested in a game client.

## Vanilla GUI pictures 1.20.2 removed

1.20.2 split the GUI sheets into sprites, and other vanilla textures moved or went. Mods of older versions still name the old files. The generated
pack puts them back from the pictures of the running game, so a resource pack's sprites show in them too; a file a mod ships itself is kept.

- `core/client/ForgeOwnTextures`: Forge's own pictures and shader of 1.14.4 to 1.20.1 (`forge:textures/gui/icons.png`) answer with NeoForge's file of the same path; only files
  that are the same in both are listed, and a `forge:` file of a mod or resource pack wins.
- `core/client/LegacyGuiIcons`: `textures/gui/icons.png`. `v1_7_10/client/LegacyWidgets`, `LegacyToastSheet` and the creative tab sheets are composed
  the first time they are bound.
- `core/client/LegacySplitSheets`: the other removed sheets (recipe button, checkbox, boss bars, server, world and resource pack lists, slider,
  accessibility, villager trades, advancements, statistics, spectator, social interactions, chat tags, ...), each as a list of parts (texture, area, place), and
  the files that only moved (`options_background`, `entity/steve`, `entity/alex`, `enchanted_item_glint`).
- `core/client/LegacyWindowSheets`: what 1.20.2 cut out of the window sheets that still exist (`textures/gui/container/furnace.png`: the flame and the arrow,
  the anvil's name field, the beacon's buttons, the enchanting rows, ...). A 1.13.2 to 1.20.1 mod's window blits it from the game's own file, so the parts are put
  back when the file is loaded, only while such a mod is there and only where the sheet is empty: the game's windows look as before, a pack that still
  has a part keeps it, and a finer pack keeps its resolution. Mods of 1.12.2 and older draw from sheets under names of their own (`LegacyGuiTextures`).
  Not covered: the two slots of the smithing table up to 1.19.2, whose window itself changed.
- Not served: `stream_indicator.png` (no successor).

**The sheet bound at HUD events.** Up to 1.19.2 `icons.png` was bound when Forge posted the events of the hearts, armour, food, bubbles and bars, and
mods that draw their own hearts blit from it without binding it. `core/client/LegacyHudIcons` binds it before these events (1.12.2, 1.16.5 to
1.20.1; `HudEvents1710` does the same for 1.7.10). `GuiEvents1182.drawn` posts Forge 36's element events only where Forge drew the element: no hearts
event in creative, the mount's hearts instead of the food, the jump bar instead of the experience bar.

### Backgrounds of old screens and lists (1.14.4 to 1.20.1)

`Screen.renderBackground` drew the same in 1.14.4 to 1.20.1 (read in each version's bytecode): with a world loaded a gradient from `0xC0101010` to
`0xD0101010` over it, without one the dirt tile at a quarter of its brightness. 1.21.1 draws a blur and a see-through texture, and its panorama without a
world. A screen whose mod class right below the game's comes from an old jar gets the old background (`ScreenMenuBackground1201Mixin`,
`LegacyScreenBackground1201`); the game's screens, native mods' screens and screens that draw their own background or none are not changed. The background
event and hooks on `renderMenuBackground` still run. Lists have their dirt behind, above and below the rows (`LegacyListDirt1201`), the scroll bar where
it was, and rows take the mouse only left of it. A mod's list on the game's key list has 252 wide rows again (340 today), one on the options list 400
(310 today). 1.21.1's
`block/dirt` stands for the old `options_background.png`: ten of its 256 pixels are another brown than up to 1.19.2.
A mod of 1.16.5 to 1.19.2 that changes the dirt's brightness or tile size as constants of the old methods (KubeJS's menu background settings) changes it here
too (`MenuDirt1192`, not seen in a client yet); the game's own menus have 1.21.1's background and no such numbers.
1.13.2 screens and lists keep 1.21.1's look: they were not compared with the original.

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

### The game's font renderer and its width tables

`mc.fontRenderer` (the shim's `FontRenderer.INSTANCE`) draws with the modern font, but its `charWidth` and `glyphWidth` arrays hold 1.7.10's
widths (the `ascii.png` column scan and `glyph_sizes.bin`), read whenever resources reload: like 1.7.10's `startGame`, the layer registers it with
the mods' resource manager after preInit. Mods read these arrays by reflection to lay out text with their own renderers; MalisisCore's
`MinecraftFont` keeps references to them, and while they were empty it drew every glyph 0 wide, so its screens showed no text (#667, scenario
`malisis1710`, part 2).

