# Worker shaders 2026-12-12: legacy mod shader programs

Task (owner, "start on it"): make the GLSL programs of 1.7.10 / 1.12.2 mods work. Design is in `docs/wiki/Rendering.md`, section "Legacy shader
programs"; config `render.legacyShaders` (default on).

## Design as built

| Piece | Where |
|---|---|
| GLSL 1.10/1.20/1.30 compatibility -> 1.50 core translator (pure Java, link-time for a vertex+fragment pair, `stage()` for one stage) | `src/main/java/.../core/glsl/GlslTranslator.java`, test `GlslTranslatorTest` (also translates every shader stage of the local mod jars when present) |
| Virtual shader/program objects, translation at `glLinkProgram`, virtual uniform locations and values, texture-unit bookkeeping | `core/glsl/LegacyPrograms.java` |
| Entry points (LWJGL 2 GL20 / ARBShaderObjects / ARBVertexShader redirects) | `compat/jdk/GlCompat.java`, `loader/.../JavaCompatRedirects.java`, `OpenGlHelper` of 1.7.10 and 1.12.2 |
| Real program per vertex format (a `ShaderInstance` subclass over in-memory sources): uniforms, samplers, fog/light structs, default vertex colour | `core/glsl/LegacyProgramShader.java` |
| Draw hook: while a mod program is bound `RenderContext.stated` wraps the chosen `RenderType` | `core/glsl/LegacyProgramTypes.java`, one line in `RenderContext.stated`; unit>0 texture binds in `RenderContext.bindTexture` and the 1.7.10 `GL11.glBindTexture` shim |
| Post chains / core shader sources in old GLSL | `mixin/ProgramLegacyGlslMixin` (`Program.compileShaderInternal`), `core/glsl/LegacyShaderSources`, `PostShaders1122` stops refusing old-GLSL chains |
| Capabilities (`OpenGL20`, `GL_ARB_shader_objects`..., `OpenGlHelper.shadersSupported/arbShaders/shadersAvailable` of 1.12.2) | follow `render.legacyShaders` |

Decisions: virtual ids so programs can be made on any thread; the real GL program is made lazily on the render thread per vertex format (attribute
locations are the element index of the format, as `ShaderInstance` binds them); compile status the mod reads is the translation's plus a trial driver compile
at link when on the render thread (so a mod's own link check is truthful); failure -> unshaded, logged once (first 40). Uniform change while geometry of
the program is batched flushes the batch first (`RenderContext.flushPending`).

## Audit (entry points read with javap; shaders extracted from the jars)

| Mod | Programs | How used | Entry points | Translated (offline, all stages) |
|---|---|---|---|---|
| Botania 1.12.2 (#470) | 13 stages (alpha, doppleganger, gold, mana_pool, halo, pylon_glow, runes, film_grain, ...), `#version 120`, `ARBShaderObjects` | `ShaderHelper.useShader(prog, callback)` around model/tessellator draws; fragment-only programs get a generated vertex stage; `time`, `alpha`, `disfiguration`, `grainIntensity` uniforms; samples unit 0 as `bgl_RenderedTexture` | glCreateShaderObjectARB .. glUseProgramObjectARB, glUniform1i/1fARB | yes |
| The Betweenlands 3.9.6 (#316, #252) | 22 stages under `shaders/postprocessing/*` (world, gauss, godray, ground fog, starfield, swirl, tonemapper, warp, ...) | own framebuffers (`GeometryBuffer`, `FloatFramebuffer`), fullscreen quads and world geometry; gated on `ContextCapabilities`/`OpenGlHelper` | OpenGlHelper program + FBO functions, GL20.glVertexAttribPointer (VertexBatchRenderer, not supported) | yes |
| NTM CE 2.6.1.0 (#114) | 77+ stages (`#version 120/130/150`), deferred lighting, GPU particles, blood, flashlight | `HbmShaderManager`, `GLCompat` | GL20 + ARBShaderObjects + ARBVertexShader.glBindAttribLocationARB (redirect added), glUniformMatrix3/4 | yes |
| Fisk's Superheroes 2.4.0 (#151) | 4 + 4 stages | `ShaderProgram` helper, OpenGlHelper + GL20 | GL20.glUniform*, glBindAttribLocation, glDetachShader | yes |
| Mystcraft 0.12.3.04 | linkeffect, linkingpanel | `ShaderUtils` | ARBShaderObjects | yes |
| Avaritia 1.13 | cosmic.vert/frag (lights, `gl_LightSource`) | `ShaderHelper` / cosmic armour and Infinity items | ARBShaderObjects, glUniformMatrix2ARB | yes |
| Thaumcraft 4.2.3.5 | post chains in `assets/minecraft/shaders` (bloom, desaturate, blur, hunger) | `EntityRenderer.func_147705_c` (loadShader) -> post chain | no raw GL | stage translation by mixin |
| OpenBlocks 1.6 | 4 shader files | no GL20/ARB call found in the class files | none | files translate |
| Advanced Lightsabers (#403), Legends (#103), a mob mod (#158) | post chains only (28/34/4 post JSON, 58+10/63/9 programs) | `loadShader` | no raw GL | stage translation by mixin |

Offline result: every stage of all of the above translates (`GlslTranslatorTest.translatesTheShadersOfLocalModJars`: 524 stages of 453 local jars,
no legacy built-in left in the output). That is a textual check; no GL driver was available offline (glslang could not be installed here), so
"compiles" is only known from the client session below.

## Client session

(see the end of this file)

## Not done / left

- Legacy `glLight`/`glMaterial` state is not emulated, so `gl_LightSource`/`gl_FrontMaterial` carry GL's initial values (Avaritia's cosmic shader lights).
- User vertex attributes fed by `glVertexAttribPointer` (Betweenlands `VertexBatchRenderer`, NTM GPU particles) reach no program; geometry shaders, `#include`, uniform blocks.
- Draws that skip `RenderContext.stated` (model buffer, lines) stay unshaded.
- Not verified with Sodium + Iris in the loop (the docker session has neither).

## Code gaps worker (2026-12-12 evening)

Code only, no client, no server run. Commits (one per gap):

1. `glLight`/`glMaterial`/`glLightModel` state: `core/glsl/LegacyFixedState` (GL initial values, eye-space positions via `RenderContext.readModelView`,
   halfVector, spot cos, light products, scene colour), set by the `GL11` shim (all LWJGL 2 overloads: `glLight(FloatBuffer|IntBuffer)`, `glLightf/i`,
   `glMaterial*`, `glLightModel*`), uploaded by `LegacyProgramShader.uploadLights`. A change while geometry of a bound program is batched flushes it first.
   Test `LegacyFixedStateTest`. Not tracked: `glColorMaterial`, `glFog*` (fog still comes from the game's fog), back-face material.
2. Lines (`RenderContext` GL lines) and `modelBuffer()` draws go through `LegacyProgramTypes.wrap` too (the line buffer cache is keyed by program).
3. User vertex attributes: `core/glsl/UserAttributes` (state, VAO emulation, draw into a mesh of its own format), hooks in `ClientArrays` draws,
   `GlCompat` (enable/disable/pointer/divisor/`glVertexAttrib*f`/instanced draws/VAO ARB), the `GL30` VAO methods, redirects for `glDrawElementsInstanced`
   and `glVertexAttrib1f..4f`; `LegacyProgramTypes.wrapWithFormat`, `RenderContext.userAttributeType`. Test `UserAttributesTest` (primitive expansion,
   fetch of types/strides/normalisation, VAO bookkeeping). Design in `docs/wiki/Rendering.md`, "User vertex attributes".
4. Translator gaps, audit of the local library (812 jars): `#version`-less (38 stages), `#extension` (30), `layout(location)` (comments only in 1.7/1.12 mods),
   `#include` (only shader-pack jars) all translate already. Geometry shaders appear in NTM (`flashlight.geo`, but NTM has a `flashlight_nogeo` fallback and no
   `GL_GEOMETRY_SHADER` call in its classes) and HydroEnergy 1.4.10 (GL 3.3 core, `layout(points)` geometry shader, interface blocks, user attributes with
   `layout(location)`). Not implemented: a geometry stage cannot be attached to a `ShaderInstance` without a relink that invalidates its uniform locations, and
   only HydroEnergy needs it; such a program fails at link with "shader type ... is not supported" (logged once, unshaded).
5. Sodium/Iris, code reading only: a program never draws into Iris's shadow pass (`wrap` returns the base type, `UserAttributes.draw` skips); shader setup
   failures inside the wrapper keep the wrapped type's own shader (`applyShader`, program marked failed, logged once); `LegacyProgramShader.clear` unbinds the
   units it bound. Sodium's chunk draws never use `RenderType` shaders, so nothing else interacts. The perf-mod jars were not at the stated path
   (`run-perfmods` is missing in the main checkout), so Iris's own shader substitution (`ExtendedShader`) was not read.

Untested in a GL context (needs the client worker or a reporter): everything above. Specific risks: the custom `VertexFormatElement` registration for generic attributes
(ids from 6 up; fails cleanly after 26 attributes), `ModelViewMat` = view x legacy pose for attribute draws (wrong under a legacy projection, where the pose already
holds the camera), the render state of attribute draws (chosen like textured entity geometry), emulated VAOs replacing real ones for `GL30.glGenVertexArrays`.

## Client check A, 2026-12-12 night (headless client A, Mesa llvmpipe, Botania + Baubles + Betweenlands + NTM, before the code worker's commits)

- Botania 1.12.2: all 11 programs (`ShaderHelper` pylonGlow, enchanterRune, manaPool, doppleganger, halo, dopplegangerBar, terraPlateRune, filmGrain, gold,
  categoryButton, alpha) linked on the real driver (`LegacyPrograms.PROGRAMS`: linked, usable, no failure, one real `ShaderInstance` each, read through
  reflection with `js.sh`); no `LegacyConnector/Shaders` warning. Placed mana/natura/gaia pylons draw with their translucent glow, and the pylon item draws in
  hand and hotbar (screens in the run notes). The Gaia Guardian cannot be exercised by `/summon` (it removes itself without an arena), so its
  `doppleganger` program is only known to link.
- Betweenlands 3.9.6: in dimension 20 (`/execute in legacyconnector:dim_20 run tp ...`) `ShaderHelper` reports supported/can use, `WorldShader` is created with no
  `shaderError`, and 7 more programs (post-processing stages) linked with no warning. The dimension renders dark green as expected; whether the post
  effects look right was not judged against a reference.
- NTM: its own config disables its shader effects ("Shader effects manually disabled"), so no NTM program was created.
- `GL_INVALID_OPERATION in glBindVertexArray(non-gen name)` (GlDebug) repeats about once a second from the first frame after the world was entered; seen before
  the code worker's VAO emulation, so it is vanilla/Mesa or older; check again with the new build.

## Resume here (2026-12-13), client A worker

Verified in the headless client (Mesa llvmpipe, before and after the code worker's commits): Botania 1.12.2 programs link and pylons draw with glow (item in hand too); Betweenlands
post-processing programs link, dimension 20 renders, no GL errors after the VAO emulation (`glBindVertexArray(non-gen name)` ran about once a second before it).
Gaia Guardian, NTM shaders (disabled by the mod), user-attribute draws (VertexBatchRenderer, NTM particles) were NOT seen working: no client check.
Merged in this branch: master (fork PR #522), the code worker's branch `worktree-agent-a055dd2dd3f04f791`; gate passed on that tree.
Next: `tools/dev/session.sh` with `LC_SESSION=a GRADLE_ARGS=-PshotHeap=3G`; jars in `run/mods/1.12.2/` (copy from `test-mods-issues/<n>`), plus `Jade`, `curios`, `jei` in `run/mods/`.
Sets: Chisel+CTM+PortalGun+iChunUtil+CD4017BE_lib+RedstoneControl (#89 #397 #138), NTM+CTM alone (#114: the 3-mod run hung in the world-creation resource reload, see worker-l2 notes),
Thaumcraft 6 / Lepidodendron (#125 #158 #247). Inspect programs with `CONTROL=<work-a control dir> bash tools/dev/js.sh -f p4.js` (reflection over `LegacyPrograms.PROGRAMS`).
