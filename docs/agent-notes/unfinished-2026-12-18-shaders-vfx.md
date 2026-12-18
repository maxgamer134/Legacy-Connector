# Shaders and visual effects across all legacy versions (2026-12-18)

Lane: rendering effects for every hosted version (1.7.10, 1.7.2, 1.12.2, 1.11.2, 1.6.4/1.5.2/1.4.7/1.2.5, Beta, 1.16.5-1.20.1 in place).
1.16.5 shaders, fog and alpha belong to the 1.16.5 rendering lane; 1.19.2 render fixes to the ATM8 lane. Earlier shader work:
`worker-shaders-2026-12-12.md`, design in `docs/wiki/Rendering.md`.

## Method

Read-only audit of the jars' class files and resources (no game): constant-pool references to LWJGL/GL, `OpenGlHelper`,
`ShaderGroup`/`PostChain`, `ShaderInstance`, `RenderType`, superclasses (particles, TESR/BER, sky renderers), shader files, and string
constants naming `shaders/post/*.json`. Corpora: `test-mods-1710-probe` + issue jars (57), `lc-test-pack` (59, mixed), `test-mods-1122-corpus`
(189), `older/*` (1.11.2 63, 1.7.2 67, 1.6.4 25, 1.5.2 13, 1.4.7 13, 1.2.5 7, b1.7.3 1), 1.16.5 (770), ATM7 1.18.2 (338), ATM8 1.19.2 (384),
1.20.1 corpus + ATM9 (1192). The vanilla shader resources of 1.7.10, 1.12.2, 1.16.5, 1.18.2, 1.19.2 and 1.20.1 were compared with 1.21.1's.

Jars per category (a jar counts once per category):

| Category | 1.7.10 | 1.12.2 | 1.11.2 | 1.7.2 | 1.6.4-1.2.5 | 1.16.5 | 1.18.2 | 1.19.2 | 1.20.1 |
|---|---|---|---|---|---|---|---|---|---|
| TESR / BER classes | 23 | 53 | 16 | 10 | 20 | 186 | 87 | 96 | 315 |
| particle classes | 21 | 27 | 9 | 3 | 11 | 92 | 38 | 42 | 204 |
| GLSL files in the jar | 7 | 13 | 5 | 1 | 0 | 29 | 20 | 27 | 84 |
| raw GLSL programs (GL20/ARB/OpenGlHelper) | 7 | 11 | 5 | 1 | 1 | 19 | 4 | 1 | 12 |
| core shaders (`ShaderInstance`, `RegisterShadersEvent`) | - | - | - | - | - | 5 | 20 | 25 | 102 |
| post chains (`ShaderGroup`/`PostChain`/`loadShader`) | 2 | 6 | 0 | 0 | 0 | 12 | 2 | 5 | 27 |
| framebuffers | 8 | 5 | 1 | 1 | 0 | 17 | 2 | 4 | 32 |
| display lists | 7 | 4 | 2 | 5 | 11 | 3 | - | - | - |
| VBOs | 7 | 7 | 2 | 0 | 0 | 19 | 11 | 15 | 55 |
| stencil | 6 | 10 | 2 | 2 | 0 | 9 | 3 | 2 | 14 |
| sky/cloud/weather renderers | 4 | 10 | 1 | 1 | 2 | 4 | 2 | - | - |
| `glPushAttrib` | 15 | 15 | 5 | 3 | 12 | 7 | 1 | - | - |

Most of these paths are already emulated (see Rendering.md: render types per legacy state, fixed-function programs for alpha/fog/texgen,
virtual GLSL programs, display lists, stencil through the main target, sky phases, Iris mapping). The gaps found below are the ones the
bytecode or resources show to be unhandled; each is ranked by jar count and how visible it is.

## Ranked gaps

1. **Vanilla post-processing chains and programs that 1.21.1 no longer ships** (all versions 1.7.10-1.20.1). 1.21.1 keeps only the post
   chains `invert`, `blur`, `entity_outline`, `spider`, `creeper`, `transparency` and the programs `blit`, `bits`, `box_blur`, `color_convolve`,
   `entity_outline`, `invert`, `spider`, `transparency` (+ vertex shaders `blit`, `blur`, `sobel`, `invert`, `rotscale`, `screenquad`).
   Every legacy version shipped 22 chains and ~27 programs (`desaturate`, `deconverge`, `phosphor`, `wobble`, `scan_pincushion`, `flip`, `notch`
   + `textures/effect/dither.png`, `ntsc`, `bumpy`, `blobs`, `blobs2`, `sobel`, `outline*`, `pencil`, `art`, `green`, `fxaa`, `antialias`, ...).
   A mod chain that names one of those programs, or a mod that loads a vanilla chain, fails to load (an exception with stack trace, no effect).
   Found in: Occultism 1.18.2/1.19.2 (third eye: `deconverge` + `phosphor`), Electroblob's Wizardry 1.12.2 (possession, sixth sense, slow time,
   transience: `deconverge`, `phosphor`), Thaumcraft 6 (`blurtc`: `blur`), Alex's Caves + Citadel 1.20.1 (`blur`, `bumpy`), The Man From The
   Fog 1.20.1 (`blur`, `deconverge`, `phosphor`, `ntsc_*`, `scan_pincushion`), Quark 1.16.5/1.19.2 (its 20 "retro" chains: vanilla `blobs`,
   `bumpy`, `notch`, `pencil`, `sobel`, and `outline_watercolor`), Supplementaries 1.19.2 / MCA 1.16.5 / Natural Pledge 1.12.2 / xiaoxiang
   1.20.1 (vanilla `desaturate`), Alex's Mobs 1.16.5/1.20.1 + terramity (vanilla `flip`), Steam Rails 1.19.2/1.20.1 + terramity (vanilla
   `scan_pincushion`), anomaly_rephased + letsdo-brewery 1.20.1 (vanilla `phosphor`), terramity (`wobble`), TFC 1.7.10 (`blurPhosphor`
   chain over vanilla `blur`), VoxelMap 1.7.10/1.16.5 (`menu_blur` over `blur`). About 25 jars, popular mods. Branch
   `claude/fix-553-lucraft-render-b15168` (5c2037c41, not merged yet) adds `blur` and `sobel`; the rest is batch 1 of this lane.
2. **`glClipPlane` not emulated** (`GlNotes.unemulated`): Fisk's Superheroes 1.7.10 (suit fabricator builds the suit up behind a clip plane,
   display hologram), Immersive Intelligence 1.12.2, Mahou Tsukai 1.16.5 (real GL11 call in a core context: GL error, no clip). 3-4 jars,
   visible (whole model drawn instead of the growing part).
3. **`GL_POINTS` / `glPointSize`**: points are not carried by the user-attribute path and point size is ignored in the immediate-mode path;
   JER 1.12.2/1.16.5, Immersive Engineering 1.12.2/1.16.5, Blood Magic 1.16.5, Flux Networks, PneumaticCraft, VMod 1.20.1, ears. Needs a
   client check of what each draws (often debug/wire markers).
4. **`glLineStipple`** (dashed lines): LibrarianLib 1.12.2, PneumaticCraft 1.16.5. Low visibility.
5. **`glTexEnv`**: mcjtylib (all versions, `GL_TEXTURE_ENV_MODE`=`GL_MODULATE`, the default: no visible change), Xaero's World Map
   1.7.10/1.16.5, Commons0815, Observable, pylon. Only non-default modes matter; none confirmed yet.
6. **Iris shader packs + legacy GLSL programs**: a legacy program never draws into Iris's shadow pass and its gbuffer output bypasses the pack
   (by design, Rendering.md); not client-checked with the current perf set (Iris 1.8.14, Sodium 0.8.13).
7. **In-place core shaders (1.18.2-1.20.1)**: removed vanilla core shaders (`position_color_tex`, `position_tex_lightmap_color`,
   `position_color_normal`, `position_tex_color_normal`, `rendertype_armor_glint`, `rendertype_glint_direct`,
   `rendertype_translucent_no_crumbling`; 1.18.2/1.19.2 also `block`, `new_entity`) are already restored by `LegacyShaderConverter`; the
   `fog_distance` overload and the `blend` entry by `Shaders1201`. No new gap found at the resource level.

Not verified in a client yet: every row. Rows 1-2 are confirmed from resources/bytecode only.

## Done in this lane

- **Batch 1, row 1: the dropped vanilla post chains and programs** (resources only: `assets/minecraft/shaders/post|program`,
  `assets/legacyconnector/shaders/program/legacy_*`, `textures/effect/dither.png`). Written for the layer, GLSL 150. Checked:
  `GlslDriverTest` compiles and links all 19 programs on the real driver; in a hidden, muted client every one of the 20 chains loads, and
  each screenshot was compared with the same view drawn by the 1.20.1 programs (put in a local resource pack for the test only): mean
  difference 0.00-0.24 of 255 for every chain (`wobble` animates with `Time`; its maths was compared numerically instead, max 3e-15).
  Same pictures with the perf mods (Sodium, Iris without a pack, ...): mean difference at most 0.08. Fixed on the way: the `sobel` program
  of #553 was a 3x3 Sobel, the vanilla one is a clamped four-neighbour difference (rewritten, now matches); `ntsc_decode` turned the screen
  black (NaN from sin(0)/0 through `mix`). The #553 `blur` program matches vanilla `blur` (test chain, mean difference 0.24).
  Not checked with a real mod in a client (Occultism, Electroblob's, Quark retro filters).
- **Batch 2, row 2: `glClipPlane`** (1.7.10 shim, inherited by 1.12.2/1.6.4 and older): planes in eye space, `GL_CLIP_PLANE0..5`
  enable/`glIsEnabled`/push-pop attrib, carried by the render type to the `legacy_ff*` programs (`LegacyFixedFunction.Clip`). Checked in a
  hidden client with a scripted legacy draw (Tessellator quad, plane set before a 45 degree `glRotatef`): clipped at the plane, plane not
  turned with the geometry, `glDisable` restores the full quad; same with the perf mods. Not checked with Fisk's Superheroes itself (needs a
  suit mid-fabrication or hologram interference). Not done: under an Iris pack; 1.16.5+ code calling LWJGL 3's `glClipPlane` (Mahou Tsukai).
- **1.12.2: capitals in shader JSON** (loader, `LegacyShaderConverter.lowercaseShaderRefs`): Thaumcraft's `sunscorned` chain failed
  (`"vertex": "bloomVertexBase"`, `rl` null); now loads and draws (client, Thaumcraft 6.1.BETA26). Loader test covers programs, post
  passes and texture targets.
- **Batch 3, row 3: `GL_POINTS` / `glPointSize`** (1.7.10 shim, inherited by 1.12.2/1.6.4 and older): screen-facing squares of the point
  size in window pixels (`LegacyVertices.Points`). Checked in hidden clients with scripted draws, world (4 px and 16 px measured exactly)
  and GUI at scale 2 (6 px, and 1.3 px drawn 1 px wide as GL rounds it); same with the perf mods. Not checked with JER's graph itself.
  (Probe scripts: GL11 constants do not resolve through the shim class in the script engine (`GL11.GL_QUADS` is undefined, so 0 =
  points); write the numbers.)
- **1.12.2 GLSL mods checked in a client** (hidden, no perf mods): The Betweenlands 3.9.6, all 12 post-processing programs link and run,
  the night sky shows its shader starfield (gone with `useShader` off); the "uniform does not exist" degraded lines for `s_diffuse`,
  `u_oneTexel`, `u_msTime` are its base class asking every program for them (not declared there, -1 on real GL too). Thaumic
  Augmentation 2.0.8: emptiness sky program draws (its background colour and star layers); ender/fracture/mirror programs link, not seen
  in use. Not checked: Blood Magic beam (needs a ritual), Embers, PortalGun, MistyWorld fog.
- **1.12.2 GLSL census**: all 58 shader pairs shipped in the 1.12.2 corpus jars, compiled and linked through `LegacyPrograms` in a
  running client (`LegacyPrograms.census`): 55 ok. The 3 failures are broken in the mods' own sources and fail on real GL too:
  Twilight Forest `projection.frag` (unfinished Shadertoy port, `iTime`/`iChannel0`), Wizardry `rawColor`/`sparkle` (`gl_Tex[0]`).
  Audit rows closed on inspection: `glFogf`/`glFogi` start/end/density/mode are emulated (only `glFog(pname, FloatBuffer)` for
  non-colour values is not, unused by the scanned mods); stencil passes through. `glLineStipple`: LibrarianLib uses it only for its
  debug bounding boxes, left as is.
- **1.7.10 / 1.7.2 / 1.11.2 GLSL census** (local corpus, 82 pairs from 13 jars, driver compile in a client): every mod program links
  (Blood Magic beam, Botania, Fisk's Superheroes force field/vibration/FiskTag, JourneyMap, PureScale, Draconic Evolution reactor and
  explosion, TerraFirmaCraft blurPhosphor, More Avaritia cosmic). The 12 failures are OptiFine shaderpack files bundled in jars
  (EuphoriaPatches error-shader gbuffers, `#version 130` with `uniform sampler2D texture`, which the translator's `texture2D` ->
  `texture` rewrite collides with; no mod program found doing that, GlslTranslator is the 1.16.5 render lane's file now). In a 1.7.10
  client Fisk's two startup programs link; the rest are made in play (suits, rituals) and were not triggered.
- **Iris** (perf mods, shaderpack: the EuphoriaPatches error-shader fallback, the only one on hand): legacy immediate-mode quads, world
  points (4/16 px) and GUI points draw; legacy post chains (`sunscorned`, `desaturate`) apply over the pack. The Betweenlands starfield
  does not show under the pack (its world shader reports active); inconclusive with a pack that replaces the sky; needs a real pack
  (Complementary/BSL: download needs the user's OK). Tooling: `perfmods_filter.py` now drops Colorwheel without Flywheel (its hooks
  broke every shaderpack load). Seen, not this lane: with the perf mods a cross-dimension `/tp` threw
  `ConcurrentModificationException: Async entity unload` (C2ME threading fix in `ChunkMap.removeEntity`).
- **Iris with real packs** (Complementary Reimagined r5.10.1, BSL v10.1.9, downloaded for tests only, kept outside the repo): Iris
  skipped every shader it did not make while a pack was on, so `LegacyProgramShader` draws (Botania pylon glow, pool mana) vanished;
  `LegacyProgramShader.iris$shouldSkipThis` now answers "skip" only in the shadow pass (77eef6821). Botania glow/mana, GL_POINTS and
  the `sunscorned` chain draw under both packs. The Betweenlands starfield stays dark under packs that draw their own sky (limit, in
  the wiki). The C2ME "Async entity unload" CME was a test-script artefact (a render-thread `performPrefixedCommand` across
  dimensions); player commands and `server.execute` never hit it (wiki Development).
- **1.16.5 raw GL20/ARB programs** (dc1aeda4d): `RawPrograms1165` gives each real program a virtual twin (sources translated,
  uniforms mirrored through per-program handles), so buffer-path draws use the mod's program; raw `glDrawArrays/Elements` keep the
  real program. Checked with a scripted GLSL 120 program (twin drew, uniform applied) and Botania 1.16.5's 10 programs; no other
  1.16.5 test mod creates raw programs at startup.
- **1.12.2 VFX mods** (hidden clients, with/without perf mods): Embers Rekindled's glow particles were drawn 64 blocks under the
  ground: the #295 shift of `RenderWorldLastEvent` applied to every mod with a shifted deep-layer generator; now only CustomOreGen
  (`compat/mods/customoregen`, be30672e1); checked with perf mods, under BSL and without perf mods. MistyWorld: the dimension's fog
  draws. PortalGun 7.1: portals place and draw their frame, the inside shows a flat texture instead of the view through the pair
  (the mod renders the world again from the other portal through iChunUtil's world-portal renderer: a recursive world render, not
  done). Blood Magic 1.12.2 ships `beam.frag` but no class calls its `ShaderHelper`: nothing to check. JER: its JEI plugin fails
  (`GameData.getWrapper` not implemented, `VillagersHelper.initRegistry` NPE; reported to the coordinator as a non-shader gap), so
  its world-gen graph (GL_POINTS) is still unchecked.
