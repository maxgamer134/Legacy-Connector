# Coremods

Legacy coremods come in two kinds. Coremods that patch *other mods* run as they did (their transformers see the legacy mod classes before translation; see
[Architecture](Architecture.md)). This page is about the second kind, coremods that patch *Minecraft's own classes* (Fisk's Superheroes, Legends,
AppleCore, Quark, RandomThings, Betweenlands, ...). Those classes do not exist at run time (the shim replaces them), so the patch itself cannot run. The layer
replays what the patch did instead. State: experimental; it is keyed by Minecraft method, never by mod.

## How it works

1. **Record (loader, on a cache-miss translation).** Each coremod's ASM transformer is run against its own Minecraft's original classes (the official client
   jar, see `coremods.vanillaJar` and `coremods.downloadVanilla` in [Configuration](Configuration.md); without that jar nothing is recorded), **as Forge
   patched them**: coremods were written against Forge's classes, and a patch whose target is Forge-added code (a Forge method, a call Forge inserted)
   throws on a plain vanilla class. DragonAPI and ChromatiCraft then drop every patch of that class (on 1.7.10's `EntityRenderer` that lost the world
   draw, night vision and far clip hooks). `ForgeJar` takes the Forge universal jar of the legacy version (1.7.10: 10.13.4.1614, 1.12.2: 14.23.5.2860)
   from a launcher's libraries or downloads it once from Forge's Maven (same `coremods.downloadVanilla` switch, only the exact file by SHA-1), and
   `ForgeBinPatches` applies its `binpatches.pack.lzma` (LZMA, Pack200 through the game's Commons Compress, GDiff per class) to the client classes
   before the scan; the result is cached in `.legacyconnector/vanilla/forge-<version>-binpatches.jar`. Without that jar the classes are scanned
   unpatched. A scan that lacked one of the two jars (no internet at the first start) is noted in the cache (`coremod-scan-missed.txt`,
   `CoremodScanNotes`): the game shows a loading warning (only a log line when `coremods.downloadVanilla` is off), the translations are not published to a shared cache, and the first start that finds or
   downloads the jar translates the mods of that Minecraft version again, because what the scan finds is part of each of them. A start waits at most 2 seconds to learn that the download host does not answer. The loader diffs
   every method before and after and records each static hook call the transformer inserted, with a **site key**
   (`<class>.<method><desc>#head-cancel | tail | const:<v> | replace:<call> | after:<insn> | cancel-after:<insn>`), in
   `.legacyconnector/cache/coremod-hooks-<mc>.txt`. Classes, fields and methods a transformer *adds* are recorded in `coremod-structure-<mc>.txt`.
   A constant the transformer passes to its own hook (an id that tells one method which place called it) names no place: the hook is keyed by where it sits and
   the constant is listed with it (ninth column) and passed again; `const:` is a number of the game's method that the hook receives or replaces.
2. **Replay (runtime).** A **place** is a generic mixin or event at the equivalent spot of 1.21.1 that is a no-op unless a hook is listed for its site key.
   When one is, the hook method of the translated mod is bound (parameters by type, to the values the place offers) and applied as cancel, notify, modify or
   replace. A helper of the mod's own at the site (`(ZZ)Z`, `(FF)F`...) combines the hook's answer with the vanilla value.
   - 1.7.10 places: `CoremodSites` (with `CoremodHooks` for the DragonAPI crafting and smelting hooks, which live under `compat/`); `CoremodSitesWorld`, `CoremodSitesMobs` (mob attributes and spawn setup, villager and item sounds, legacy path requests, pane connections), `CoremodSitesClient` (sounds, music, chat, options, slot drawing of hosted legacy GUIs) and `CoremodSitesGen` (the shim's biome layers and generators, sky and precipitation checks, grass spread). Over the local 1.7.10 sets every hook is now replayed, native, or documented with its reason (`tools/dev/agent-tasks/coremod-sites-1710.md`, round 8: 154 of 245 hook methods replayed, 7 places documented; round 8 added `CoremodSitesServer`, `CoremodSitesClientGui`, `CoremodSitesRender` and `CoremodSitesBlockRender`). A key for one occurrence of a repeated place is written `=key@n`; a bare `key@n` never matches.
   - 1.7.10 camera places (`CoremodClientSites`, `ViewportEvent.ComputeCameraAngles`): a hook at the end of `EntityRenderer.orientCamera` turns the view in world
     space (its GL rotation is added to roll, yaw and pitch); a hook right before `orientCamera` (in `setupCameraTransform`) turns it in view space, before
     the camera's own pitch and yaw, so the rotation is composed with the camera's angles exactly and split back into roll, pitch and yaw (Fisk's Superheroes'
     flight bank and camera shake; client scenario `fisk1710-heropack`).
   - 1.7.10 plant growth places (`CoremodSitesPlants`): the random tick of crops, stems, cocoa, nether wart, sugar cane, cactus, saplings and mushrooms asks
     a hook whether the plant may grow and tells it when it grew (AppleCore, answered by mods such as Hunger Overhaul). Which vanilla conditions ALLOW passes
     is the patched 1.7.10 tick's, per plant (light and chance of crops, stems and saplings; the chance of cocoa, nether wart and mushrooms; none for sugar
     cane and cactus); vanilla plants go through `PlantGrowthHookMixin` (NeoForge's `canCropGrow`), `PlantLightHookMixin` (the light read of crops and stems), `SaplingGrowthHookMixin` and
     `MushroomGrowthHookMixin`, a legacy mod's own plant through the shim's `updateTick` (client scenario `applecore1710-growth`).
   - Heads of short methods (`CoremodSitesHeads`, for 1.7.10 and 1.12.2): `World.setBlock` (1.7.10),
     `FoodStats.addStats(food, modifier)` (its end too), `EntityLivingBase.heal` with the amount, `BlockCactus.canBlockStay`, `TileEntityFurnace.isItemFuel` and
     `addEffect` of the particle engine (particles of the mods only: the game's own have no legacy view). In a method that answers true or false the hook list
     says what the transformer returned on the hook's answer (`answers:itself`, `answers:true:0`...), and the place answers that. `World.setBlock` is asked for
     changes in a level, not for what generators write into chunks that are being made.
     There is no place at the head of `World.computeLightValue`: 1.7.10 asked it for every position the light spread to, one block at a time, while 1.21.1's
     engine (and those of performance mods) spreads light in queues without asking a block again; a hook there would have to be asked for every step of all lighting.
   - 1.7.10 hunger places (`CoremodSitesFood`): a coremod that reworks hunger (AppleCore) rewrites `FoodStats.onUpdate` around its hooks: ALLOW/DEFAULT/DENY
     in front of the exhaustion, heal and starvation conditions, the deltas read off the objects its hooks answer with, an exhaustion limit from a hook
     (compared with "at least"), and a starvation timer of its own (the field it added, which its API reaches by reflection: `CoremodState`). While such
     a hook is listed `FoodDataTickHook1710Mixin` runs that patched tick over 1.21.1's food data (`CoremodSitesFood.run`); 1.21.1's saturated heal, which
     1.7.10 did not have, stays the game's. A hook object the patched code built from the game's numbers (`new FoodValues(food, modifier)`) is made
     with the hook's own parameter type (`Site.typeOf`). Eating: `FoodData.eat` (both forms) asks the food-added hook, `Player.eat` takes the
     patched `addStats(food item, stack)` way (a vanilla food's legacy view is an `ItemFood`), the cake, the peaceful heal and the item use length have
     places of their own (`FoodDataEatHook1710Mixin`, `PlayerFoodHook1710Mixin`, `CakeEatHookMixin`, `LivingUseLengthHookMixin`). The two 80s of
     `onUpdate` are two places (`HEAL_RATE`, `STARVATION_RATE`, keys with `=`): a coremod that patches both gets each hook once (the heal rate place
     used to take both and chain them). Client scenario `applecore1710-hunger`.
   - Instance hooks: a coremod that called a method on its own handler object (`Handler.get().method(...)`) has that method as its hook; the hook
     list's op column names the getter (`instance:<owner>.<name><desc>`, loader `CoremodHookDiscovery.INSTANCE`), and the place calls the getter for
     the receiver at every call (a handler made late is found). The diff can split such an edit where it kept an instruction of the method between
     the getter and the call; the search goes on into the method's next edits. A static field that holds the handler counts as a getter
     (`instance:<owner>.<name>:<desc>`). What the method did on the hook's answer follows after a space, as for a static hook.
   - The fuel hook (`TileEntityFurnace.isItemFuel`) is asked by the shims' furnace and fuel slot and by the modern furnace's `canPlaceItem` / `isFuel` and
     its window. As in the old games the burn time is not part of it: an item only the hook calls fuel goes into the slot and does not burn. Unit tests only.
   - 1.7.10 collision places (`CoremodSitesCollision`), for coremods that let a block's box reach into other blocks' space (MalisisCore's chunk
     collision): `World.rayTraceBlocks` (start and returns) -> the end of `BlockGetter.clip` on a level, asked once for the game's hit (a miss
     offered as none); the boxes added after the blocks' own in `getCollidingBoundingBoxes` -> appended to `getBlockCollisions` during an
     entity's movement; `ItemBlock.onItemUse`'s may-place -> the legacy item block and `BlockItem.place` before `placeBlock`;
     `Chunk.setBlock`'s may-change -> `LevelChunk.setBlockState` first thing. Not placed: the same coremod's change to
     `NetHandlerPlayServer.processPlayerDigging` (no hook call: it skips the reach check for its blocks, an `instanceof` of its own interface).
     Client scenario `malisis1710` (part 1). A vanilla block asked for its box at a cell that holds another block (a may-place check asks stone's
     box at the air it is about to fill) answers with its own default shape, as 1.7.10's classes did, not with the cell's block.
   - 1.7.10 lightmap places, shared with 1.12.2's (`CoremodLightmap1122`, the `_1710` sites): the sun brightness call of `updateLightmap` (same
     key, hooks that take 1.7.10's world) and the factors on the finished red, green and blue (keyed by the `fconst_0` before each), both in
     `LightTexture.updateLightTexture`. Galacticraft's space light; client scenario `gc1710-lightmap`.
   - Forge's `BlockPane.canPaneConnectTo` replaced whole (CoFH Core) -> `CoremodSitesMobs.PANE_CONNECTS_AT`, at every `attachsTo` call of
     `IronBarsBlock` (placement, by side; neighbour updates), adding connections only. Client scenario `cofh1710-pane`.
   - `ChunkProviderServer.populate`'s check before the mods' world generators (Galacticraft keeps other mods' ores out of its worlds) ->
     `CoremodSitesGen.SKIP_GENERATORS`, asked where the layer runs that pass, in the chunks of mod dimensions.
   - GL calls drawn into `EntityRenderer.setupCameraTransform` (Ars Magica 2 turns the view over while gravity is flipped) ->
     `CoremodSites.Client.PROJECTION_TURN` (right after `gluPerspective`) and `VIEW_SHIFT` (right after the view bob): the hooks draw into a scratch
     pose in the model view mode, and the result is multiplied into `GameRenderer.renderLevel`'s projection matrix and the bobbing pose
     (`GameRendererViewHookMixin`). The culling frustum follows. Client scenario `am2-1710-view`.
   - `EntityRenderer.setupViewBobbing`'s walked distance, sway factor and bob height passed through hooks (Fisk's Superheroes scales the bob by the
     hero's size) -> `CoremodSites.Client.VIEW_BOB_DISTANCE` / `VIEW_BOB_AMOUNT`, on the same reads of 1.21's `bobView`. `getNightVisionBrightness`
     asking a hook whether the effect counts -> `NIGHT_VISION_GATE`; a hook right after `orientCamera` -> `CAMERA_END` (which now also offers the
     renderer). Client scenario `fisk1710-viewbob`.
   - `RenderPlayer.renderFirstPersonArm` hooked the other way round (a head hook answering false leaves the game's arm out, an end hook after it) ->
     `FIRST_PERSON_ARM_DRAWS` / `FIRST_PERSON_ARM_END`, at the first person arm event (with an end hook the layer draws the game's arm there itself,
     so the hook comes after it). `RenderPlayer.doRender`'s sneak offset 0.125 -> `SNEAK_RENDER_OFFSET`, scaling the player renderer's crouch offset.
     `GuiInventory.drawEntityOnScreen`'s scale and x -> `INVENTORY_ENTITY_SCALE` / `INVENTORY_ENTITY_X` (`InventoryScreenEntityHookMixin`); its
     hook right after the scale has no place yet (it reads the player's `yOffset`, which the legacy player view keeps at 0). Client scenario `fisk1710-arm`.
   - `Minecraft.runTick`'s reads of the attack and use keys answered by hooks (Fisk's Superheroes swaps the mouse buttons for some heroes) ->
     `ATTACK_KEY` / `USE_KEY`, on the `keyAttack` / `keyUse` reads of 1.21's `handleKeybinds` (`ClientClickKeysHookMixin`). The creative
     inventory's mouse wheel turn -> `CoremodSitesClientGui.CREATIVE_SCROLL`, on `mouseScrolled` (offering the screen's legacy view, which holds the
     buttons mods added). Client scenario `fisk1710-input`.
   - Hooks first in `NetHandlerPlayClient.handleCustomPayload` / `NetHandlerPlayServer.processVanilla250Packet` (Customizable Player Models runs its
     network there) -> `CoremodSites.Client.CUSTOM_PAYLOAD` / `CoremodSites.SERVER_PAYLOAD`, in `FmlChannelBridge.deliver` for the channels no mod
     registered with FML (the only payloads those methods saw in 1.7.10), before the game's `MC|` channels; a hook's true takes the packet. A
     server-side packet comes with the player's one `NetHandlerPlayServer`, as in 1.7.10 (what a mod or coremod keeps on it, added fields included,
     is there for the next packet; a respawned player takes it over). `Minecraft.loadWorld` -> `WORLD_CHANGE` (`updateLevelInEngines`: joining,
     dimension changes, leaving); `SkinManager.loadSkin(texture, type, callback)`'s head -> `SKIN_LOAD`, in the shim's method. Client scenario
     `cpm1710-load`.
   - Player render hooks on 1.7.10's `RenderPlayer` path (the same mod binds a player's custom model by swapping the legacy biped's parts for its
     own `ModelRenderer` subclasses in `RenderPlayerEvent.Pre`, and tracks the GL colour). A player whose legacy model parts a `Pre` handler replaced
     (`RenderPlayer.mcc$partsReplaced`) is drawn through the legacy `RenderPlayer`, as 1.7.10 drew every player (`LegacyPlayerRendererOverride.drawBound`;
     the modern draw is canceled and the legacy post event posted after it); players nobody bound stay with the modern renderer. On that path:
     `RendererLivingEntity.doRender`'s head -> `LIVING_RENDER_START`; its render pass model draws (the pass, the dyed armour overlay, the glint) ->
     `PASS_MODEL_RENDER[0..2]` and the glint's colours -> `LIVING_COLOR[0..2]` (the glint layer is tinted as in 1.7.10); `RenderPlayer`'s colour
     resets -> `PLAYER_COLOR`, `ARMOR_COLOR` (dyed leather armour is tinted, its overlay drawn), `ARMOR_OVERLAY_COLOR`, `SPECIALS_COLOR`,
     `ARM_COLOR`; `renderEquippedItems` posts `RenderPlayerEvent.Specials.Pre`/`Post` and honours its flags, and the read of `renderCape` ->
     `CAPE_FLAG`; `renderFirstPersonArm`'s head for hooks that answer nothing -> `FIRST_PERSON_ARM_START` (when the arm's part was replaced, the
     arm is drawn through it, 1.7.10's arm); `TileEntitySkullRenderer.func_152674_a` before the head model is drawn and at its end -> `SKULL_MODEL` /
     `SKULL_END`; a player head the modern skull renderer draws asks the same place first (`SkullRenderCoremodHookMixin`), and when a hook replaced
     the head part the head is drawn through the legacy skull renderer (the owner's skin, Steve while there is none, as 1.7.10 drew it); the
     `renderModel` override a transformer adds to `RenderPlayer` (1.7.10's class inherited it; the loader lists such an added `func_` override's hook
     at its head, `CoremodHookDiscovery.inherited`) -> `PLAYER_MODEL_RENDER`, first thing in the shim's `renderModel` (a hook answering true drew
     the model itself: invisible players). The generated additions mixin never copies a method the shim class declares itself, also beside an added
     interface (`CoremodAdditionMixins`): Mixin would take such an override as an implicit overwrite of the shim's method. Partial: the model drawn again with the hurt or the colour multiplier tint (render calls and colours 4 to 7
     of `doRender`) and the held item's colours have no place; the modern renderer does the same effect in one pass (the overlay texture tints the
     one draw, the item renderer tints each layer). Client scenario `cpm1710-model-parts` (the mod's own default model, exported by its editor, with a part and a walking animation of its own, armour, a cape, the player invisible alone and on a team that sees friendly invisibles, and the
     player's head on a block). The shim's `RendererLivingEntity.renderModel` draws an invisible entity the viewer may still see see-through, as 1.7.10 did.
   - The same in 1.12.2 (`CoremodSitesPlayer1122`): a player whose model parts a `Pre` handler replaced is drawn by the legacy `RenderPlayer` with its
     layers. The `renderModel` override a transformer adds -> `MODEL_RENDER`; `renderRightArm` / `renderLeftArm`, first thing -> `RIGHT_ARM_START` /
     `LEFT_ARM_START` (`PlayerRendererRender1122Mixin`: when a part was replaced, the arm is drawn through it); the armour layer's start, end, two model
     draws and glint -> `ARMOR_START`, `ARMOR_END`, `ARMOR_DYED`, `ARMOR_DRAW`, `GLINT_DRAW`; `LayerCape`'s start, where true has drawn the cape ->
     `CAPE_TAKEN` (also for players the game draws, `CapeLayerHookRender1122bMixin`); the wings -> `ELYTRA_START` / `ELYTRA_END`; the move to the head for
     an item worn there -> `HEAD_TURNED`; a shoulder parrot -> `PARROT` (the legacy layer draws the modern parrot for such a player, which it left out
     before); player heads -> `SKULL_START` / `SKULL_END`. A method that a transformer makes return while a field it added is set
     (`ModelBiped.setRotationAngles`) is listed with that field as the answer (`CoremodHookDiscovery.ADDED_FIELD`) -> `ANGLES_KEPT`. Not seen in a game yet.
   - A player who joins (`initializeConnectionToPlayer`, both versions) -> `CoremodSitesJoin` (`PlayerJoinHookMixin` on `placeNewPlayer`): first thing, last
     thing, and for 1.12.2 right before the held slot is sent. The attack key right before a block is hit, 1.12.2 -> `CoremodClientTicks1122.BLOCK_HIT`.
     Mixin handlers right before a call are taken only at the calls the run time has a place for (`VanillaMixinHooks.BEFORE_CALLS`). Not seen in a game yet.
   - A click in a container window, 1.7.10 -> `CoremodSitesClient.WINDOW_CLICK`: every window, the game's own through its legacy stand-in. Not seen in a game yet.
   - The light map, 1.7.10 (mixins) -> `CoremodLightmap1122`: gamma, the three finished colours and their bytes, the dimension it asks for, the share of white in
     the sky's light, the finished picture. Not seen in a game yet.
   - The view, 1.12.2 -> `CoremodSitesView1122`: the keys read, the last perspective, the field of view, the mouse turning the player, hurt tilt, view bobbing,
     nausea, the frame before the HUD. A player who looks through another entity (a security camera), server side -> `CoremodSitesViewer1122`: whether the player
     follows it, who is shown to whom. Not opened: a camera drawn into a picture of its own, sounds sent near the camera. Not seen in a game yet.
   - Custom payloads no mod registered, 1.12.2 -> `CoremodPackets1122`; `Minecraft.loadWorld` when the player leaves, before and after the integrated
     server is let go -> `CoremodClientTicks1122.LEAVES_SERVER` / `LEFT`. Not seen in a game yet.
   - `BlockButton`'s arrow check (the class searched, then "pressed all the same" when nothing was found) -> `CoremodSitesGen.BUTTON_PRESS_CLASS` /
     `BUTTON_PRESSED`, deciding 1.21's `ButtonBlock.checkPressed` (`ButtonPressHookMixin`). Client scenario `fisk1710-button`.
   - `ItemRenderer.renderItemInFirstPerson`'s held stack and swing progress reads answered by hooks (Fisk's Superheroes adds its own punch swing) ->
     `HAND_ITEM` / `HAND_SWING`, on the main hand stack and the attack animation of 1.21's `renderHandsWithItems` (`ClientHandCoremodHookMixin`).
     Client scenario `fisk1710-hand`.
   - `EntityPlayer.getItemIcon`'s bow draw times (18 and 13 ticks) answered by hooks (Fisk's Superheroes scales them by a hero's draw speed) ->
     `BOW_FULL_DRAW` / `BOW_HALF_DRAW`, on the bow's `pull` item property, wrapped through `ItemProperties.register` (`CoremodClientSites`): the pull
     is moved into the model bracket 1.7.10 showed for that use time. Client scenario `fisk1710-bow`.
   - `EffectRenderer.renderParticles`' layer step, the texture bound when a layer's batch starts and `getStatistics`' count, answered by hooks (Fisk's
     Superheroes adds a fifth particle layer with its own sheet) -> `PARTICLE_NEXT_LAYER` / `PARTICLE_LAYER_TEXTURE` / `PARTICLE_COUNT`, in the shim's
     `EffectRenderer`: with a step hook, particles of layers past 3 keep their own list, and the unlit pass walks the lists the hooks step to (the
     lit layer 3 keeps its own pass). Client scenario `fisk1710-particles`.
   - `RenderGlobal.doSpawnParticle`'s spell particle size (from the particle's name) and the block of a `blockcrack_` / `blockdust_` particle, answered
     by hooks (Fisk's Superheroes sizes potion swirls by a hero's size and hides its barrier's step particles) -> `POTION_PARTICLE_SCALE` /
     `BLOCK_PARTICLE`, in `LevelRenderer.addParticleInternal` (`ClientParticleCoremodHookMixin`): the potion particle `POTION_PARTICLE_NAME` chose
     on the client is scaled by the factor of its name, and a hook's false drops a block or dust pillar particle. Client scenario
     `fisk1710-spawn-particles`.
   - `Entity.getShadowSize` (tail) and the sneaking eye drop of `EntityPlayerSP` (`ySize` 0.2), answered by hooks (Fisk's Superheroes scales them
     by a hero's size) -> `SHADOW_SIZE` (the shim's `Entity.getShadowSize`; for other entities the shadow source moves by the hooks' change,
     `shadowShift`) and `SNEAK_EYE_DROP` (the crouching eye height `Camera.tick` moves to, its drop scaled by the answer over 0.2). `RenderBiped`'s
     sneaking drop (0.125) -> `BIPED_SNEAK_OFFSET`, in the shim's `RenderBiped.doRender`, which draws sneaking legacy biped mobs that much lower
     as 1.7.10 did (the player's is `SNEAK_RENDER_OFFSET`). Client scenarios `fisk1710-size`, `fisk1710-biped-sneak`.
   - `World.getSkyBlockTypeBrightness` (tail), answered by hooks (Fisk's Superheroes darkens the sky light inside its shadow domes) -> `SKY_LIGHT`,
     on `BlockAndTintGetter.getBrightness` for the client level and the chunk meshing region, and on Sodium's `LevelSlice.getBrightness` (compat
     `SodiumSliceSkyLightMixin`). `ChunkCache`'s hooks of the same method name an interface the coremod adds to `ChunkCache` and end in the
     `World` one. Client scenario `fisk1710-shadow-dome` (with and without Sodium).
   - The base `Block.shouldSideBeRendered` (tail), answered by hooks (Fisk's Superheroes shows the faces a phasing player looks through) ->
     `SIDE_RENDERED`, in the shim's `Block.shouldSideBeRendered` and in 1.21's face culling (`Block.shouldRenderFace`, `BlockFaceCoremodHookMixin`;
     Sodium's `BlockOcclusionCache.shouldDrawSide`, compat `SodiumOcclusionSideMixin`; both applied only when a coremod hooks the site, `LegacyMixinPlugin.ONLY_WITH_HOOK`) for blocks whose legacy class keeps the base method. Client
     scenario `fisk1710-side-rendered`.
   - `GuiInventory.drawEntityOnScreen`, right after the scale: a hook's model lift (Fisk's Superheroes answers `yOffset - 1.62`; only the local client
     player had yOffset 1.62 in 1.7.10, and its legacy view keeps it) -> `INVENTORY_ENTITY_LIFT`, added to the post-scale model translation of
     `renderEntityInInventoryFollowsAngle` (`InventoryScreenEntityHookMixin`). Client scenario `fisk1710-inventory-lift`.
   - `EntityRenderer.renderWorldPass` after a switch of the profiler section (1.12.2) -> `SKY_DRAWN`, told once a frame when the sky is drawn and the terrain is
     not (OpenMods Lib's hook for OpenBlocks' sky block stands at "prepareterrain"; the place name does not hold the section's name).
   - Code a coremod put at the start of a method or before its returns, in a method only legacy mods call (`NBTTagCompound.hasNoTags`,
     `TileEntityBanner.getPatterns`): no place is written for it. The loader copies it into the shim's method (`CoremodMethodEnds`, a generated mixin
     `<Class>Ends` in the coremod's jar, for 1.7.10 and 1.12.2). It asks `CoremodShimPlaces` first and does nothing when a place of the modern game, or the modern
     game itself, has the hook. A method no coremod changes has no extra code. Left to the places: changes inside a method, code that writes a parameter,
     has a switch or a lambda, throws, or reads the method's own variables; the loader's debug log names them. Where the modern game does the work of such a
     method there are places too (`CoremodEnds1122`: `FunctionManager.update`, `KeyBinding.isKeyDown`, `Biome.canRain`; the ends of the profiler's section
     switch and the start of `EnchantmentHelper.getEnchantmentLevel`), with mixins applied only for such a hook. Of Forge's own classes only the ones
     in `CoremodHookScan.FORGE_CLASSES` are shown to the coremods, under the names their jar has for Minecraft's, as Minecraft's own are: `ModelLoader` (the baked models,
     `ForgePlacesTest` keeps the list complete), `TerrainGen` (code
     at the start and the returns runs in the shim's method, and a sapling of the game asks `saplingGrowTree` when a coremod hooks it or a mod listens to its event)
     and the loading screen's colours.
   - What a transformer noted in static fields while it patched Minecraft (`coremod-state-<mc>.txt`, `CoremodStatics`): the original had one copy of a
     coremod's classes, here the game loads a second one, which gets the changed fields once the coremod plugins are set up (`CoremodStaticState`). Values:
     primitives, strings, enum constants, arrays, atomics and the JDK's collections of these; a class that changed a field of another kind keeps its own. What it
     notes about other mods' classes is not carried.
   - Places that 1.21's chunk meshing threads reach (`SKY_LIGHT`, `SIDE_RENDERED`; 1.7.10 meshed on the client thread) run their hooks one call at
     a time, and a hook that fails off the client thread makes the place answer its own value there for 10 s (`CoremodSites.Client.meshing`; logged
     at most once a minute). Client scenario `fisk1710-meshing-guard`.
   - The play connection (`CoremodSitesNet`, the same places as 1.12.2's): `NetHandlerPlayClient`'s join (after the thread check), cleanup, block
     change, chunk data and multi block change (1.7.10 packet objects built from what the 1.21 packet changed, after it was applied;
     `ClientPacketListenerHook1710Mixin`), `EntityClientPlayerMP.respawnPlayer` (`LocalPlayer.respawn`), the world info the server sends a player
     (`ServerConfigurationManager.updateTimeAndWeatherForPlayer`, `PlayerList.sendLevelInfo`) and the start of `ModelRenderer.render` (the shim's).
     The connection offered is the shim's one `NetHandlerPlayClient`, which carries what the coremods added to it (generated mixins). Client
     scenario `xaero1710-net`.
  - 1.12.2 getters of the game's own classes that a coremod changed in place on the shim class (`CoremodGetters1122`): the modern game asks the jump power
    (`getJumpUpwardsMotion`; only `LivingEntity.jumpFromGround`, as only `EntityLivingBase.jump` did: slimes, magma cubes and jumping mounts keep numbers
    of their own), the enchantability of its items, how many items its blocks drop (`BlockDropsEvent`; explosions and a changed `getItemDropped`
    or `damageDropped` still follow the loot table; a changed plain number also counts without Fortune, where the table of 1.12.2's drops answers for the
    other blocks) and the moon phase with the brightness that follows from it, only for classes in the loader's swap list, read once at start.
  - 1.12.2 gravity places take a hook that stands in for the number and one put right after its load, which gets the number (`#after:ldc`, as 1.7.10's
    `GRAVITY`). `MobSpawnerBaseLogic.isActivated`: `SPAWNER_ASKED` (its head) and `SPAWNER_ACTIVE` (its end), on
    `BaseSpawner.isNearPlayer`, for spawner blocks and minecarts.
  - A hook at the head of a method that answers true or false is a condition (`if (Hooks.disabled(this)) return false;`), not the method's answer. The
    list's op column says what the method returned on it (`answers:true:0`, `answers:itself`; loader `CoremodHookDiscovery.ANSWERS`), and
    `Site.answers(...)` gives that, or null when the method went on. `CoremodHookAnswer` follows the patched method once for each answer, so a return of the
    transformer's own, a jump to a return the method already has, a turned condition and the hook's answer itself read alike; both answers can be
    listed (`answers:true:0,false:1`). A place whose hooks may use their answer in another way says what that means (`Site.answersOr`).
  - 1.12.2 methods every class of a family has, hooked at their start or end (`CoremodAsked1122`): the places are made from the hook list, one per class it
    names, and asked where the modern game asks its own object: `Container.canInteractWith` (where a player's tick or a click asks the menu),
    `Render.getEntityTexture` (`LivingEntityRenderer.getRenderType`, so the layers drawn over a mob keep their textures; a player's renderer is found by its skin model) and
    `initGui` of the game's screens (around the building of their button list, before `InitGuiEvent.Post`, with the object a mod made when it opened the screen itself; the hooks of the classes above run where the
    screen's own `initGui` called theirs). `Biome.getTemperature(pos)` (`TEMPERATURE`, outside the game's cache) and
    `NetHandlerPlayServer.processChatMessage` (`CHAT`: chat and commands, before and after the message; its start also on the network thread, where 1.12.2 called the method first; it cannot stop one). The
    temperature and texture mixins are applied only with such a hook.
  - 1.12.2 starts and ends of methods many coremods patch (`CoremodSitesMore1122`): `World.setBlockState` (`BLOCK_CHANGING`, on `Level.setBlock`; blocks
    placed by world generation go through the generation region and do not ask it), `EntityPlayer.onUpdate` and `updateSize` (`PLAYER_TICK_START`,
    `PLAYER_SIZE_UPDATED`, `PLAYER_TICK_END`, on NeoForge's player tick events), `EntityPlayer.getEyeHeight` (`PLAYER_EYE_HEIGHT` for a hook that gives the
    height or null, `PLAYER_EYE_HEIGHT_CHANGED` for one that changes it; the mixin on `Entity.getEyeHeight` and `getEyeY` is applied only with such a hook; a player that never joined a world is asked too),
    `EntityItem.attackEntityFrom` (`ITEM_ENTITY_HURT`, wherever at its start; the damage ends only when the method returned). `ModelBiped.setRotationAngles`: `BIPED_ANGLES` also takes hooks put before or
    inside the last statement; `RenderItem.renderItem` right after the quads: `ITEM_QUADS_DRAWN`.
   - 1.12.2 places: `CoremodSites1122` and `CoremodSitesMore1122` (declared with 1.12.2 types on the same lists and binding); 1.12.2 places that 1.21
     handles itself (performance replacements, fixes of 1.12.2 bugs) are in `CoremodNative1122`, the 1.12.2 half of the `NATIVE` map.
     Client places for Galacticraft's fog colour (`ViewportEvent.ComputeFogColor`, `ClientEvents1122`), sky colour (`ClientLevel.getSkyColor`), lightmap sun brightness (`LightTexture` redirect of `getSkyDarken`) and third-person distance (`Camera.getMaxZoom` argument); gated only, not seen in a client.
   - The old game's sound library (`paulscode.sound`, 1.7.10 and 1.12.2): its stand-ins are shown to the transformers (`CoremodHookScan.libraryChanges`), and
     code put at the start or the returns of a method runs in the stand-in's. A method changed inside is taken whole (`CoremodInPlaceSwaps.changedInside`): the transformer was shown the very class the run time has.
     1.12.2 played every sound through `SourceLWJGLOpenAL`; when a coremod changed that class, each sound the modern engine starts gets such a source and its
     `play` runs on the sound thread, just after the start, with the sound's OpenAL source (`SoundSources1122`; reverb for a dimension). Limits: no other method
     of a game sound's source is called, and 1.7.10 has no stand-ins of the OpenAL classes (no mod in the local collection changes them there).
   - 1.7.10 starts and ends of whole methods (`CoremodSitesEdits`): `ItemStack.loadItemStackFromNBT` and `TileEntity.createAndLoadEntity` (`STACK_LOADING`,
     `TILE_LOADING`: told, or answering the tag to read), a player's own saved data (`PLAYER_WRITE`, `PLAYER_READ`), `EntityPlayer.damageEntity`
     (`PLAYER_HURT_*`, before `LivingHurtEvent`), `Explosion.doExplosionA` (`EXPLOSION`), the anvil's result (`ANVIL`), the enchanting table's levels
     (`ENCHANTING`), `CraftingManager.findMatchingRecipe` (`CRAFTING`), leaves, trapdoors, slab bounds, lava beside water, the temperature of a biome at a
     place, `EntityTracker.addEntityToTracker`, `MobSpawnerBaseLogic.isActivated`; on the client `Tessellator.draw`, `RenderGlobal.renderEntities`,
     `EntityPlayerSP.onLivingUpdate`. The mixins behind them apply only when a coremod hooks the method (`LegacyMixinPlugin.ONLY_WITH_HOOK`); the shim's own
     methods, which mods call and extend, ask the same places. The game draws its entities and its own geometry whatever a hook of the two drawing methods
     answers, and slab models keep their shape: only the outline and the collision box follow the bounds.
   - The head of `EffectRenderer.addEffect` / `ParticleManager.addEffect` (`PARTICLE`, `PARTICLE_1122`) is asked for a mod's own particles by the shim and for the
     game's by `ParticleEngine.add` (`ParticleAddedHookMixin`, only with such a hook). A hook that takes the particle gets a view of the base class (`EntityFX`,
     `Particle`) with place, motion, colour, size and age, and what it changes is given to the game's particle (`GameParticles`); the old class of the kind
     (`EntityDiggingFX`, ...) is not told apart. A hook in `FoodStats.addStats` gets the object the method was called on.
   - 1.7.10 classes of FML's own (`CoremodHookScan.FORGE_CLASSES`): `FMLClientHandler.getGuiFactoryFor` (`GUI_FACTORY`: the config screen of a mod in
     NeoForge's list) and `GuiModList.initGui` (`MOD_LIST`: buttons a hook adds appear on NeoForge's list).
   - A static field of the mod's that a transformer reads in place of a constant is listed under `const:<value>` with the field's type in the descriptor
     column; the place reads it each time (`MinecraftServer.run`'s 50 ms: `TICK_MILLIS`).
   - A place's key that starts with `^` is matched by a hook's real key only, never by its earlier one: the start of a method, whose first load is also the
     earlier key of hooks further down (`CoremodHookIndex.heads`).
   - 1.6.4, 1.5.2, 1.4.7: the lists are rewritten to 1.7.10 names by `PreSeventeenKeys` (flat `net.minecraft.src` names and the forward class renames;
     methods MCP renumbered for 1.7, most of `Block` and `Item`, are joined to their 1.7.10 SRG id by class, MCP name and descriptor in
     `PreSeventeenMethods`) and replayed by the `CoremodSites` places: OpenBlocks' in-bed check, Xcraft's harvest bracket
     (`tools/dev/agent-tasks/coremod-sites-pre17.md`).
   - 1.2.5 and Beta 1.7.3 have no coremods (FML's loading plugins came with 1.3.2); their jar mods' edited game classes are whole-class replacements,
     dropped and reported (see [Limits](#limits)).
3. **Structural additions.** An interface that a transformer adds to a Minecraft class and that is a class of a mod jar, with the instance methods the
   transformer added, becomes a generated mixin on the shim class (`CoremodAdditionMixins` writes it into the jar before translation). Added instance
   fields live in `CoremodFields`, per game object (shim chunk and world views are made per lookup, so a field on the view would be lost): the loader
   (`CoremodAddedFields`) turns every direct read and write of such a field in the mod set into a `CoremodFields` call, a constructor initialiser of the
   field (`new X()` or a constant, column 6 of `coremod-structure-<mc>.txt`) is applied on first read, and reflection (`getDeclaredField`/`getField`
   through `ReflectionCompat`, the 1.12.2 `ReflectionHelper`) returns a stand-in `Field` over the same storage. The hook list's column 6 names the
   added field a hook's result is stored into. Methods a jar's own transformer adds without an interface (Inventory Tweaks' `invtweaks$*` container
   methods) go into the same kind of mixin, unless the shim class already declares that name. The linker treats every public instance method of the
   jar's generated mixins as present on the target class and its subclasses (`Hierarchy.addMixinMethod`), so the mod's own calls reach the added method
   instead of a missing-member stub. A coremod jar without `@Mod` gets these mixins too when it is listed by its plugin's mod container
   ([Architecture](Architecture.md), `CoreModContainers`): a game library has no `neoforge.mods.toml` to register them in. Not applied: static members, added constructors, and methods another jar's transformer adds without an interface
   (`tools/dev/agent-tasks/coremod-structural-additions.md` has the table).
   An annotation a jar's own transformer puts on the class (kept at run time) goes on the same mixin, and Mixin copies it to the shim class.
   **Constructor insertions** (`CoremodConstructorTails`): code a transformer inserted right after the super constructor call and right before the
   one return of a constructor of a class the shim has runs in the same mixin, the head part first. When the shim class has a constructor with the same
   parameters (`DamageSource(String)`, `PotionEffect(int, int, int, boolean)`, most classes, 1.7.10 and 1.12.2 alike), the code runs at the end of that
   one, with the arguments it was called with. The players are different: their shim objects are views built through the shim's own constructors
   (`EntityPlayerSP(Player)`), so the legacy constructor may never run; the code then runs at the end of every constructor, and the shim object gives the
   legacy arguments (an override of `mcc$legacyConstructorArgs`, asked once per object through `Entity.mcc$takeLegacyConstructorArgs`;
   `EntityPlayerSP`: game, world, session, dimension; `EntityPlayerMP`: server, world, profile, interaction manager). Player API creates its per-player
   object (`clientPlayerAPI = ClientPlayerAPI.create(this)`) there, and every Player API mod hangs on that object. A hook that a place of the runtime
   calls already (`CoremodSites.site` keys of a `<init>`, e.g. `EntityDamageSource`) is left to that place, so it never runs twice:
   `CoremodConstructorTails.REPLAYED` lists these keys, and the test fails when a new place is missing there. Fail closed: straight-line code only,
   reading nothing but `this` and the parameters; for the players one changed constructor per class, with the arguments' count and types checked.
   Anything else is named in the log with its reason ("added code at the end of N constructor(s) of ...; left alone: ..."). Unit test:
   `CoremodConstructorTailsTest`.
   **ASM4 visitors** (`LegacyAsmVisitorApi`): coremod visitors are raised to the host's ASM9 so they pass newer class features on. A method visitor
   written for ASM4 that overrides the old 4-argument `visitMethodInsn` would then never see a method call (ASM5+ calls the 5-argument form); it gets
   a 5-argument override that calls its own, and its `super` calls of the old form go to the new one. Before this, Player API's constructor visitor
   lost its insertion after the super call without a trace.
   **In-place swaps** (`CoremodInPlaceSwaps`, both shims): a transformer that *replaced* a method the shim class declares, rather than inserting a call
   into it, is applied in the same mixin. Player API turns `EntityPlayerSP.onUpdate()` into `ClientPlayerAPI.onUpdate(this)` and keeps the original body
   as an added `localOnUpdate()`. The shim method gets a HEAD injection that runs the transformer's new body (copied as `mcc$api$<name>`) and returns its
   result. The added method that carries the original body, instruction for instruction, arms a one-shot guard (`CoremodSwapGuard`) and calls the shim
   method, whose injection then lets the shim's own body run. A change counts as a replacement when the original body moved into an added method, or
   when the new body keeps none of the old body's calls and field accesses; an insertion stays a hook. Fail closed: a replaced method the shim class
   neither declares nor inherits, or whose moved original differs from the old body, is left alone and named once per class in the log ("swapped in place
   on the shim class: ...; left alone: ..."). A replaced method the shim class only inherits (Player API's `moveEntityWithHeading`, `jump`, `isOnLadder`
   on `EntityPlayerSP`) becomes an override in the mixin with the transformer's body, and its moved original calls the superclass method. The hook list
   keys the hooks of a site a swap takes apart (`swapped:<site>`), so the places keyed by that site do not take them and a dispatch never runs twice; a
   place of the modern game that the shim method never reaches lists the `swapped:` key too (`PANE_CONNECTS_AT`: CoFH Core replaces Forge's
   `BlockPane.canPaneConnectTo` whole, the shim's `BlockPane` declares it, and 1.21's `IronBarsBlock` never calls it). The class swap list (`coremod-swaps-<mc>.txt`) gets an `inplace` line per class with
   the swapped and added overrides a shim superclass declares; at run time the player swap slots dispatch those from the modern player (slots
   `TRAVEL`, `JUMP`, `LADDER`, `ACTION_STATE` on top of tick, living update, sneaking, eye height...: `LivingEntity.travel`, `jumpFromGround`,
   `onClimbable`, `serverAiStep` (1.7.10's `updateEntityActionState`, where the local player's input reaches the move fields and the jump flag), each
   guarded by `SwapGuard` against re-entry), and the start of a game logs which methods are reached from the modern player and which run only when
   legacy code calls them ("Legacy coremod in-place swap: EntityPlayerSP keeps its shim class..."). A coremod jar without `@Mod` gets its mixin through
   its plugin's mod container (`CoreModContainers`, see Structural additions above). Unit test: `CoremodInPlaceSwapsTest` (synthetic Player-API-style
   change, inherited method); client scenario `smartmoving1710` (Player API, Render Player API, Smart Moving, Smart Render: the player API interface,
   walking, jumping, climbing a ladder, crawling through a one-block tunnel, slot counts). Two 1.7.10 rules such a coremod's movement code relies on
   hold on players whose `moveEntity` it swapped: a `posY` field write moves nothing and holds for legacy reads until the next move (1.7.10 took `posY`
   from the box at the end of every move; Smart Moving lowers it after each crawling step), and `width`/`height` read the same in every pose (a
   legacy write's size, else the standing size), so adding to the height and taking it off again ends the size override. The player's legacy
   `isJumping` is the game's own jump flag. A hidden test client (`TestWindow`) never grabs the mouse, so `inGameHasFocus` there is true whenever no
   screen is open, as in a player's focused game.
4. **Guard.** `CoremodHookGuard` reads a hook's own leading checks (`if (entity == null) return false`, `if (!(entity instanceof X)) return false`) and skips
   the call, and the work of building legacy views for it, when the hook would return at once. It exists for hot places such as collision boxes.
   A hook on `World.getCollidingBoundingBoxes` answers only the collision queries of an entity's movement (`Entity.collide`, marked by
   `EntityMoveHookMixin`): 1.7.10 asked that method almost only from `moveEntity`, while the modern game asks for block collisions every tick from an
   item's free-space check, from each node a mob's pathfinder tries, and from spawn and teleport checks, where 1.7.10 read blocks directly. A hook
   that took the method over (block loops plus an entity search per call) ran several times per entity and tick there, and a few hundred items
   stalled the server for seconds; those queries keep the game's answer.
5. **Check.** The hook mixins inject with `require = 0` (a pack without the mods must not fail), so a mixin whose target no longer matches is silent.
   `CoremodMixinCheck1710` and `CoremodMixinCheck1122` look for each merged handler in the target class and report the ones that are missing (client smoke
   test and the server probes below).
   - 1.12.2 start of an entity's tick (`TICK_START`, on `EntityTickEvent.Pre`; falling blocks, primed TNT and minecarts, whose 1.12.2 ticks did not call
     `Entity.onUpdate`, have places of their own) and the check in front of the open container's validity check (`CONTAINER_KEPT`: false leaves it out,
     also on the clicks 1.12.2 did not check). Client scenario `coremod1122-hooks` (a test coremod of our own). A transformer that patched a class under
     its obfuscated names is no longer asked again with that name and SRG members, where it logged that its injection failed.

## Reading the log

One line at start-up (all versions together):

```
Legacy coremods put N hook(s) into their Minecraft's classes; M hook method(s) are replayed at K place(s) of the modern game, J place(s) have no equivalent yet, H place(s) are performance or bug-fix patches the modern game handles itself
```

- N: static hook calls the transformers inserted (a hook counts once per version list).
- M and K: distinct hook methods bound, and the places that are active. A hook that is replayed does what it did; "applies" in the state files means the
  mixin applies and the hook is called, not that every effect was watched in play.
- J: site keys with no place. Features of those mods that depend on them do nothing; the rest of the mod loads. Set
  `-Dlegacyconnector.coremodHooks.report=full` (Gradle: `-PcoremodReport`) to list every `no place yet` site with its hook methods; without it the list is
  at debug level. "A coremod hook failed" is a warning with the stack trace (at most three per place): a hook threw and the call was skipped.

Measured on the local 1.12.2 set (AppleCore, AutoRegLib, Charm, Quark, RandomThings, server and client): 103 hooks, 53 hook methods at 63 places, 32 places
without equivalent, no hook failure (`tools/dev/agent-tasks/coremod-sites-1122.md`). Fisk's Heroes on a server: 44 hooks visible, 34 hook methods replayed,
one place without equivalent. Every hook of a 70-jar 1.12.2 set, checked offline (`tools/dev/coremod-hooks/`): 580 hooks, 452 replayed, 25 native,
103 bridged (Fluidlogged API, see `Bridges`), none left documented, one row each in `tools/dev/agent-tasks/coremod-hooks-1122-triage.tsv`. 1.6.4 re-scan (OpenBlocks, OpenModsLib, NEI, Tinkers' Construct;
2026-12-10): 1 hook key, replayed (OpenBlocks' in-bed check); 1.5.2 and 1.4.7 are counted from earlier records (no official jars to re-scan), 1.2.5 and
Beta 1.7.3 have none. Counts of the other sets are in `coremod-sites-1710.md` and `coremod-sites-pre17.md`.

## Coremods of 1.8.9 to 1.11.2 jars

These jars are hosted as 1.12.2, so their coremods are run against 1.12.2's classes. SRG ids (`func_78087_a`) are the same in every version that has the
method; obfuscated names are not. `SourceCoremodNames` reads the string constants of a coremod's patching code (nothing is run) and sorts it:

- **Names its targets by SRG id** (Quark, Tough As Nails, Lucraft Core): it is told `runtimeDeobfuscationEnabled = true` and is shown 1.12.2's classes in SRG
  names only, never the obfuscated ones, where a name of its own version would match another member. Its hooks go to the same places as a 1.12.2
  coremod's; class names in the hook descriptors are brought to 1.12.2's (`VertexBuffer` to `BufferBuilder`). A patch that still writes its own
  version's obfuscated names is left out and logged; names it got from FML's remapper (`unmap`) are the hosting version's and are read back.
- **Names them otherwise** (Render Player API, issue 704; also a coremod with more than twice as many obfuscated descriptors as SRG ids, Customizable Player
  Models): told `false`, as in a development environment, and shown 1.12.2's classes under its version's MCP names only (since batch 21; never the obfuscated class, where it finds nothing). Patches that only add code are
  taken, and since 2026-12-25 those that keep every body of the game's: Render Player API moves `setRotationAngles` as it was to `localSetRotationAngles` and gives
  the old name a dispatch to the mods, which is swapped in place on the shim's `ModelPlayer` (see "In-place swaps"). From one that loses a body only the members it adds are.
  The modern player renderer runs the swapped `setRotationAngles` and `render` around its own (`CoremodSitesRender1122.playerPosed`, `playerBody`); the shim's `RenderPlayer`
  is not asked, so a mod's `RenderPlayerBase` and its pose of the first-person arm are not reached yet.
  **Correction (2026-12-26):** commit 65fd17b9b7 says this worked from 2026-12-25 on. It did not: such a coremod was still shown the obfuscated class first, the
  additions it made there were kept in place of the right patch, and no method was swapped (the player of the Skateboarding Mod went on sitting, #704). Fixed by
  no longer showing it that class; covered by a unit test with a made-up coremod (`SourceCoremodSrgNamesTest.replacedMethodIsFoundUnderItsMcpName`), not
  confirmed in a game with Render Player API itself: its jars cannot be fetched for the client scenarios.

Both kinds see the class names of their own version (`VertexBuffer`, `ServerConfigurationManager`) and the old SRG id of a method that only got a new one
(`forward/1.11.2/coremod-methods.tsv`); the result is read back into 1.12.2's names (`SourceCoremodView`).

A method 1.12 dropped and code 1.12 changed inside a method are not found. Suite: `tools/dev/verify.sh coremods1102`.
Not yet run in a game (2026-12-22): checked with made-up coremods in `SourceCoremodSrgNamesTest`.

**1.7.2** jars are hosted as 1.7.10 and sorted the same way, with one difference: only a coremod that writes obfuscated names is told `false`; one that names
members neither way (it patches mod classes) is told the truth as before.

**1.3.2** jars are hosted as 1.4.7, and their coremods know obfuscated names only (`agu` is BlockMobSpawner in 1.3.2, IntCache in 1.4.7). `Notch132View` shows
them 1.4.7's classes under 1.3.2's names, from the join table that also renames the jars, and renames the result back. What the table does not have carries the
prefix `mcc147$`. In a set with jars of both versions the mods' classes are shown the same way (2026-12-22): a 1.4.7 mod's class to a 1.3.2 coremod in 1.3.2's names, a
1.3.2 mod's class to a 1.4.7 coremod in 1.4.7's, and back. Not covered: classes of 1.2.5 and older mods are shown to both as they are. 1.2.5 and older had
no coremods (FML brought them with 1.3). Checked with made-up coremods only.

## What cannot be replayed

Each class below is a reason for "no equivalent"; examples are real sites.

- **Hook hands back or reads a legacy object that the modern game has no counterpart of.** A `DamageSource` subclass (Quark `createPlayerDamage`; the
  modern one is a final class from a registry type), AppleCore's event objects whose fields replace constants, a `BlockPistonStructureHelper` subclass, a
  player object built at login (Betweenlands), the legacy `NBTTagList` of enchantments (modern enchantments are data components).
- **Legacy GL state and vertex buffers.** Hooks that rotate the modelview matrix (Quark `renderNausea`), pose the legacy player model, draw at the matrix of
  a vanilla renderer, or write vertex colours into the chunk mesher's buffer (coloured lights, RandomThings `renderBlock`). The modern renderers use a
  `PoseStack` and other vertex formats, and chunk meshing is usually Sodium's.
- **Post-generation edits of base game structures.** Hooks that edit a legacy village church or the ocean monument after it was built (RandomThings, Charm
  `addComponentParts` events). Modern pieces are jigsaw template pieces; the project's rule is native extension points, not fills.
- **The transformer replaces or empties a whole method**, or rewrites code inline without a static hook call. There is nothing to call (Betweenlands'
  click handlers, the NEI and Xcraft transformers of 1.6.4/1.4.7).
- **Per-packet interception.** SpaceCore's `Packet.processPacket` heads (93 sites): legacy packets travel in the layer's own payload, vanilla ones are
  modern types.
- **Engine fixes the modern game does natively.** CoFH Core's stacking, collision-box and texture-tick patches; the 1.7.10 engine problem no longer exists.
  The 1.7.10 places whose hooks were only performance replacements or fixes of 1.7.10's bugs and limits are listed in `CoremodSitesWorld.NATIVE`
  with what handles them (1.21 itself, or the shim where it stands in for the 1.7.10 class); the start-up line counts them as handled, not missing,
  and the full report lists each one.
- **Pre-1.7 only methods** with no single 1.7.10 counterpart (`World.getBlockId`, a 1.6.4 method whose 1.7.10 version takes other arguments). The numeric-id
  clash reporter in `Block.<init>(int, Material)` is in `NATIVE`: the id facade has no clashes to report.
- **Data model differences** where the hook edits legacy data (the enchantment list above, the peaceful regeneration constants as event objects).

The per-site reasons are in the state files, so a site found there is not worth re-investigating without new information.

## Class swaps (a coremod makes the game construct its subclass)

Some coremods do not patch a method but change which class the game constructs: Galacticraft's transformer makes `PlayerList` build `GCEntityPlayerMP` in place
of `EntityPlayerMP`, `PlayerControllerMP` build `GCEntityClientPlayerMP`, `NetHandlerPlayClient` build `GCEntityOtherPlayerMP`. The
subclass overrides game methods (`move`, `updateRidden`, `dismountRidingEntity`, `attackEntityFrom`, `onUpdate`...) and the mod's own logic lives there.

- **Recording.** The scan (`CoremodClassSwaps`) compares each class before and after the transformers: a `NEW` of a Minecraft class that became a `NEW` of a
  non-Minecraft class with the same constructor descriptor is a swap (kind `new`). A changed superclass of a Minecraft class (kind `super`) is recorded and
  reported only. The list is the state file `coremod-swaps-<mc>.txt` beside `coremod-hooks-<mc>.txt` in `.legacyconnector/cache` (lines
  `kind TAB vanilla TAB mod TAB site TAB ctorDesc`, SRG names), one INFO line at start-up and a section of the full report.
- **Replay** (`core/swap`, 1.7.10 and 1.12.2; `AbstractPlayerSwaps` plus `PlayerSwaps1710` / `PlayerSwaps1122`). The legacy view of a real player is built as an
  instance of the mod subclass with the mod's own constructor, under a view binding that makes the shim's base constructors adopt the modern player (no stand-in
  fake player). Mixins at the head of the modern methods (`PlayerSwap*Mixin`, listed in `Mixin-Audit.md`) ask `PlayerSwapRuntime` whether the view's class
  overrides the slot; if so the override runs, and its `super` call reaches the shim, which marks the forward to the modern method with `SwapGuard`
  (a nested modern call inside the same slot runs natively, so there is no recursion). Tick-like slots have no shim behaviour of their own for a view: while
  `SwapGuard.inside` is set the shim's `onUpdate`/`onLivingUpdate` call the modern `tick`/`aiStep`.
- **Slots** (`SwapSlot`): tick, living update, ride (`updateRidden`), dismount, mount (`startRiding`; 1.7.10 `mountEntity(vehicle)` both ways), move, wake up, hurt,
  knockback, spectator (1.12.2 only), sneaking, inside wall, server world (`isServerWorld` at `isEffectiveAi`, 1.12.2), eye height (inside the final
  `Entity.getEyeHeight()`), bed orientation (`getBedOrientationInDegrees` at `getBedOrientation`, degrees mapped back to the nearest direction), cape
  (`getLocationCape` replaces the cape texture of the `getSkin` result, client), brightness (`getBrightnessForRender` at `EntityRenderer.getPackedLightCoords`),
  clone (1.7.10 `clonePlayer` at `ServerPlayer.restoreFrom`, called on the new player) and portal (1.7.10 `setInPortal` at `setAsInsidePortal`; the shim's
  `super` call replays the game's call with the arguments of the dispatch, `PlayerSwapRuntime.pending`). The start-up report names the overrides of the swapped
  class that are forwarded and the ones with "no place yet". 1.7.10 `isClientWorld` is the server-world slot (the shim now answers like the legacy method: true on the logical server); 1.12.2 `copyFrom` (clone) and `setPortal` are slots like the 1.7.10 ones. New slots are a mixin handler, a
  `SwapGuard.forward` in the shim where its `super` reaches the modern method, and a case in the adapters.
- **Other entities (1.12.2 and 1.7.10).** The slot machinery is not tied to players: `AbstractPlayerSwaps` builds the mod subclass for any entity whose legacy vanilla
  class has a recorded `new` swap, on join (`EntityJoinLevelEvent`) and in `EntityBridge(1122).create`. 1.12.2 picks the class with `VanillaEntities1122`; 1.7.10 with
  `VanillaMobViews.legacyClass` (the typed mob views' chain: zombie, creeper, wolf, ...; the shim `Entity(World)` constructor adopts the modern entity under the view
  binding, as the player constructors do). It is dormant unless a swap names a class other than a player's (`ClassSwaps.NON_PLAYER`), so a pack with only a player
  swap pays nothing. Tick (`ServerLevel`/`ClientLevel.tickNonPassenger`) and living update (`LivingEntity.tick`'s call of `aiStep`) are wrapped at the one call site every
  class passes through; move, sneaking, mount, dismount, knockback, in wall, eye height, server world, bed orientation and portal are the heads on `Entity` and
  `LivingEntity` already there. Hurt and ride are dispatched at the head of every vanilla class that overrides `hurt` / `rideTick` (`PlayerSwapMobHurtMixin`,
  `PlayerSwapMobRideMixin`: the outermost call, so the forwarded call does not run a subclass remainder such as the zombie's reinforcements twice). No local jar has such
  a swap: tested only with a synthetic class (`EntitySwapsTest`, 1.12.2) and compiled; the 1.7.10 mob swap is gated only.
- **Limits.** Only classes constructed through a recorded `new` are swapped. The override's `super` calls are the shim, so a coremod that also edits a base
  method sees its own change twice only if both are replayed. The client slots have not been exercised in a game client.

## Transformers that cannot run offline

The scan shows each Minecraft class to the transformers of that version's jars only. A transformer that fails while Minecraft is scanned is recorded
(`LegacyCoreModTransformers.scanFailures()`); one that gives up by asking the game to exit (it found nothing to patch, or the wrong build of its target:
Logistics Pipes' Thermal Dynamics handler) is warned about once and ignored, the game is not asked to exit. Transformers of 1.4.7 to 1.6.4 that name
obfuscated vanilla classes (`uk`, `c`) get them as bare classes (`notchStub`, the notch tables). The `codechicken.lib.asm` package that CodeChickenCore's and
NEI's transformers use is the real CodeChickenLib one: it runs when the CodeChickenLib jar is in the pack (NEI always needs it); without that jar these
transformers fail at creation.

What such code finds of LaunchWrapper's world while the classes are shown (loader test `CoremodShownOnceTest`): each class once in the form its transformer
patches (a transformer that changed it under the obfuscated name is not asked again with the deobfuscated one; Fisk's Superheroes logged "Patching Class ...
FAILED!" for 46 classes it had just patched), the obfuscated class files as resources of the launch class loader (BiomeTweaker reads superclasses), SRG names
from `FMLDeobfuscatingRemapper` (`mapMethodName` and the others; identity again afterwards, a mod's own classes have SRG names), the old client jar among the
URLs of the loader behind the launch class loader (Random Things' own class writer), and a code source: the class file's URL, for the plugin class the jar's.
ASM 5's habits are kept where ASM 9 refuses: `Type.getType` of an internal name (`CompatType`), methods added to a `ClassWriter` before a class is read into it
(`CompatClassWriter`).

The class a plugin names in `getAccessTransformerClass` is a transformer like the others, run behind the deobfuscation as FML did. Mostly it hands a rules file
to FML's `AccessTransformer` (skipped: the shim is public), but Astral Sorcery, LittleTiles, Steve's Addons, Applied Energistics 2 and others put
patches there. Astral Sorcery's change what a method answers; their places are in `CoremodSitesResults1122`: enchantment levels (`GetEnchantmentLevelEvent`),
sun brightness, drag in water, both ends of the elytra update, a potion effect that started or changed. No place yet: the enchantment tags
of the tooltip (the levels count, the tooltip shows the stack's own) and the attribute values (`ModifiableAttributeInstance.computeValue`).

Ends of drawing methods, and what is drawn (`CoremodSitesBodies1122`): the scale and the turning of a living model, the parts and arm poses of a player, the colour of
the arm in first person, the pose and the start of the biped model of vanilla mobs, whether an entity is drawn and by which renderer, the picture of armour and
wings, an armour slot left out, a block drawn as another, the end of the hotbar, the crosshair left out. `CoremodSitesClock1122`: the client's timer, the tick of the single
player server, the text of a server address. `CoremodSitesPictures1122`: a sprite of the block atlas made by a hook, the baked models before `ModelBakeEvent`, the
colour of the armour's glint, and a coremod's own `SuffixArray` in the item search. A mob's hook runs on the legacy model posed like the modern one, where 1.12.2 ran it: zombies, skeletons
and endermen set their arms after it, a charging vex lifts its arm after it. The block's picture is asked for in Sodium's chunks too (`SodiumDrawnAsMixin`); the word list
only for the creative search tab, not for other tabs or `#tags`. An address is given to its hook once. The poses of a skeleton, a vex, an enderman and a zombie were seen in a game (Thaumic Augmentation); the rest was not yet.

## Which coremods find nothing

`CoremodMissReport` (loader, package `tools`) shows Forge's patched classes to each coremod jar alone and notes what did not come of it; `tools/dev/coremod-hooks/rank_misses.py`
ranks the result by class and by mods into `docs/data/coremod-misses.tsv`. No game, no Gradle task: `java -Dlegacyconnector.runtimeClasses=<runtime jar>
-cp <loader and its libraries> org.kylebeep.legacyconnector.loader.tools.CoremodMissReport <client jar> <forge universal jar> <work folder> <out.tsv> <mod.jar or @list>...`
(the Forge jar with its `-binpatches.jar` beside it, both as a game leaves them in `.legacyconnector/vanilla`; `-DbudgetSeconds` for a run in rounds: it appends).
Kinds: `load` a plugin or transformer that could not be made (mostly another jar it needs: each jar is alone here), `throw` an exception in `transform`, `miss` a
Minecraft class the coremod names and does not change, `part` a method it names in a class it does change, `log` its own "failed" lines. A `miss` or `part`
is a lead, not a defect: names used only as types or calls are listed too. Shoulder Surfing 1.12.2 logs "Could not find method to apply" for every method,
patched or not; TerraFirmaCraft asks for obfuscated names of an older Minecraft; CoFH Core's are engine optimisations.

## Reading the scan when a transformer rewrites every class

A transformer that routes every class through ASM (Galacticraft's reference rewrite) changes bytes everywhere; the scan therefore compares structure (members,
instructions), not bytes (`CoremodHookDiscovery.sameStructure`). Transformers are shown the obfuscated names (`NotchNames`), and the stand-in
`FMLDeobfuscatingRemapper.unmap` maps SRG to the obfuscated names as FML did, since coremods build their tables with it. Before this, runtime recording of such a
coremod found nothing.

## Handlers of mixins on Minecraft's classes

A 1.7.10 or 1.12.2 mixin on a Minecraft class cannot be applied to 1.21.1's class, which is another one, and many cannot be applied to the shim class either. Such a mixin's `@Inject` handlers at the start, the end or the return of a method and its `@Redirect`s of a call are hooks like a transformer's.
A handler that answers for the method (`CallbackInfoReturnable`) is carried at the start (its result ends the method, null and false included) and at the end (it
gets the result, the one it sets is returned), also on Forge's own classes. After `RenderBlocks.renderBlockByRenderType` has set the bounds a handler may draw the
block itself and gets the render type; at the start of `ForgeHooksClient.renderInventoryItem`, `renderEntityItem` and `renderEquippedItem` it may draw the item
(asked for items an `IItemRenderer` draws; item frames, the left hand and the head keep their usual path). A handler that captures any other local variable is
reported and not run. In 1.7.10 `@ModifyReturnValue`, a `@ModifyConstant` of one number and a `@ModifyVariable` of a method's only parameter of its type (at
`HEAD`, `argsOnly`) are hooks too, and so is a `@ModifyExpressionValue` of a call (`value:<name><desc>`: what the call answered), for instance how far a tick of
digging gets with a block (`PlayerControllerMP.clickBlock`, `onPlayerDamageBlock`; not seen in a game yet). In 1.12.2 a handler at the start of these two methods or of `windowClick`
may answer in their place, which ends the click there (not seen in a game yet).
`VanillaMixinHooks` (loader) copies them into static methods of the jar and lists them under the same keys; a place that exists calls them.

- **The patched object.** A handler that uses `this`, a shadowed or an inherited member gets the object as its first parameter (a replaced call: as its last), and
  the member is that of the shim class. The mixin's own private methods and lambdas are copied along. Not carried over: a handler that uses a field the mixin adds, a
  `super` call, or a member the shim does not have or only has as a placeholder (it would run half); the translation report says which.
- **A list in code.** GTNH's `IEarlyMixinLoader.getMixins` picks the mixins at every start, by side, config file and the other coremods. The run time asks the
  coremod for that list anyway (`CoreModPlugins.askForMixins`), so the hook list names the config and the mixin of such a handler (eighth column), and a place calls
  it only when this start's answer has that mixin. The lists of config plugins are not asked for.
- **Late loaders.** A 1.7.10 mod's `@LateMixin` class (`ILateMixinLoader`) picks its mixins on other mods' classes by the installed mods, the side and its settings.
  `LateMixinLists1710` (loader) asks it before the translation, with stand-ins for the library's API, and puts the named mixins into the config's list; the early
  list is asked there too, for the next point. The lines of the mod's own config files that its code names are part of the translation cache key. A loader that
  fails is named in the report.
- **Applied to the layer's class (1.7.10).** The shim index lists the run time's places (`H` lines, read from the string constants of the runtime's classes). A
  handler without a place can still be applied by Mixin to the shim class when it means the same whatever code the method has (`MixinsInPlace1710`): `@Overwrite`,
  `@WrapMethod`, `@Inject` at `HEAD`, `RETURN` or `TAIL`, `@ModifyReturnValue`, `@ModifyVariable` of an argument at `HEAD`. Mods' calls and mods' own subclasses
  run it there; the modern game's own code does not go through these methods. Not applied, and named with the reason in the report: every point inside a method (calls,
  constants, locals, ordinals, slices), a method the shim class does not declare itself, an `@Overwrite` that works on a field of the class (the layer keeps that state in the modern
  object), and all handlers of a config whose choice is not known (a config plugin, a condition). A mod can move state of the game into fields of its mixins, so
  `MixinState1710` also leaves out a handler that only throws, one that empties a field of the class when it is made, handlers that share a mixin field with one that is
  not applied (together or not at all), and one that calls an interface which its mixin did not get onto the class. It follows calls through the
  mod's own helper classes, and applies what a mixin saves and what it loads together or not at all. Limit: state in a static field of a helper class is not followed
  (31 Dec: 5 applied handlers of 4 of 89 surveyed mods read one that a left out handler fills: LoTAS, e4mc, Et Futurum Requiem, Stereoscopic), nor are methods that a subclass
  of a helper overrides. `checkLegacyMod -Pcoremods=true` prints a line per
  handler (`mixin handler:`, with kind, class, method and verdict), so two builds can be compared over real jars. An `@Inject` handler that fails on something the shim object lacks is
  logged once (`MixinFaults`) and the method goes on.
- **Places first (1.12.2).** A 1.12.2 mixin whose members the shim class has is applied to it whole. The modern game's own code never goes through that class, so a
  handler with a place made for 1.12.2 (`J` lines of the shim index) is taken out of the mixin and runs at the place (`VanillaMixinHooks.takePlaced`); the mixin keeps
  its other handlers. A handler without any place is named in the report.
  Methods that the run time asks per class (`CoremodAsked1122`) are places too, a whole package of them as `<package>/*.<method>`.
- **Fields a mixin adds.** A handler that notes something in a field of its mixin for another one (the old state at the start of `Chunk.setBlockState`, read at its end) is
  carried as well: the mixin stays on the layer's class, so the field is in the object, and gets an interface with a getter and a setter that the copied handlers ask
  (`MixinFields`). In 307 jars of 1.12.2 with mixins 249 handlers were left out for such a field. A static field is one of the patched class and is asked for through the object too;
  a method of the mixin without an object cannot. A mixin that is not applied has no such field; its handlers are named.
- **Configs a coremod registers.** The plugins run before the translation, and each `Mixins.addConfiguration` they make is noted (`StagedMixins`), also the configs an
  `IEarlyMixinLoader` of 1.12.2 wants to have queued (`EarlyMixinLoaders1122`). Whatever condition stood before the call, it held, so the config counts as chosen. One
  that was not named there stays undecided: the mod may register it later.
- **Places both versions share.** `CoremodClientTicks1122` has the two ends of the client's tick and the pick block key: `Minecraft`'s methods have the same names in 1.7.10 and
  1.12.2, and each hook gets the game object of its version. The chunk data, block change and multi block change packets also take handlers at the method's end.
  `CoremodNameTags1122.LABEL` is the start of 1.12.2's `renderLivingLabel`. None of them has been seen in a game yet.
- **Ends of methods (1.7.10, `CoremodSitesEnds1710`).** `EntityPlayer.writeEntityToNBT` and `readEntityFromNBT` (what a mod keeps with the player), `EntityLivingBase.isOnLadder`,
  the lists of `World.getEntitiesWithinAABBExcludingEntity` and `selectEntitiesWithinAABB`, and a start of `World.notifyBlockOfNeighborChange` that may leave it out.
  Not seen in a game yet.
- **Whole methods (1.12.2, `CoremodSitesWhole1122`).** The block ray trace (`World.rayTraceBlocks`), one block told of another's change (`World.neighborChanged`), the end of a server
  world's tick, what an `EntityLivingBase`, `EntityLiving`, `EntityPlayer`, `EntityPlayerMP` or `EntityVillager` writes and reads of itself, `Entity.isImmuneToFire` and the colour of an outline (`Render.getTeamColor`): handlers at the start that look, leave the method out or answer in its place, and at
  the end. Asked on the game's own threads only. Not seen in a game yet.
- **Rules of the world (1.12.2, `CoremodSitesLimits1122`).** A block put into a chunk (`Chunk.setBlockState`, start, refusal, answer, end), the 12 blocks a piston moves, the 60 ticks
  after which a boat out of control throws its riders out, the speed of a minecart (`getMaximumSpeed`) and the blocks a tree grows through (`canGrowInto`). Boats and carts are
  asked about only when they are the game's own; a 1.12.2 mod's run the shim's method, and a modern mod's are left alone. Not open: the calls of `breakBlock` and
  `onBlockAdded` in `Chunk.setBlockState` (Moving Elevators, Litematica leave them out), and `EntityDataManager.set`, whose keys are only partly those of the modern
  game (no mod of the test collection edits it). Not seen in a game yet.
- **The server's loop.** `CoremodSitesServer.SERVER_RUN`, `SERVER_RUN_END` and `SERVER_LEVELS` are the first and the last thing of `MinecraftServer.run` on the server
  thread and the first thing of `updateTimeLightAndEntities` (1.21.1: `runServer` and `tickChildren`). Library mods keep the server and run the tasks other
  threads left for it there.

## A manifest's own tweaker

FML ran the `TweakClass` of a 1.7.10 jar's manifest before the first class was loaded, in the order of `TweakOrder`. A tweaker of the mod's own (not Mixin's, FML's or
LiteLoader's) runs with the coremod plugins: the transformers it registers change the mods' classes before the translation and are scanned for hooks like a coremod's.
At the start of the game it is made once more (`CoreModPlugins.runTweakers`), for what the mod's code asks of it. 1.12.2 manifests' tweakers are not run.

## Adding a place

1. Find the site: `./gradlew probeCoremodHooks -PlegacyJar=a.jar,b.jar [-Psites=true] [-PvanillaJar=client-<mc>.jar] [-PforgeJar=forge-<ver>-universal.jar]` lists what each
   transformer changes (added static members are marked). The `-PcoremodReport` server log lists what the running game could not place.
2. Find the equivalent spot of 1.21.1 and write a mixin there (`src/main/java/org/kylebeep/legacyconnector/mixin`, injected with `require = 0`; its
   handler is named `legacyconnector$coremod...`). The handler asks the site (`SITE.listed()`) before doing any work, so a pack without the hook pays one
   boolean read, then calls the site's apply method with the values it has.
3. Declare the site in `CoremodSites` (1.7.10 key) or `CoremodSites1122` (1.12.2 key): `CoremodSites.site(label, Class<?>[] offered, keys...)` names the
   values the hook parameters are bound to and the keys it is listed under. `Site.returns(type)`, `Site.plain()` (keeps a `(II)I` hook from being taken for a value
   joiner) and `Site.named(constant)` (a hook parameter of the mod's own enum type gets the constant the place names) cover the usual shapes; a key ending in
   `=n` addresses the nth occurrence of a repeated instruction.
4. Add the handler to the list of `CoremodMixinCheck1710` or `CoremodMixinCheck1122` so a target that stops matching is reported.
5. Check offline (`py -3 tools/dev/check_mixin_wrap_types.py`: wrap handler types; `py -3 tools/dev/check_mixin_targets.py`: every
   `method =`, `@At` target and ordinal exists in the 1.21.1 bytecode, since `require = 0` skips a miss silently; with `--any`, which `./gradlew check` passes, every mixin, feature mixins without `@CoremodHook` too; the mixins are the classes the `*.mixins.json` configs list, whatever their names and packages, and a `@Pseudo` mixin's targets in other mods are not looked for), then on a server (see [Development](Development.md#coremod-probes)): every mixin applies, no "A coremod hook failed", and the effect where a
   server can drive it. Write the result into the matching state file.
6. A change of the list format or of a key needs no version bump: cached lists are keyed by the loader build's content hash and are rewritten after any loader change.

Rules: the place implements a Minecraft behaviour for any hook listed there, never a mod's behaviour; a hook that needs a mod's own classes is called, not
copied. Plugins are constructed at the first mod construct, before any vanilla `Items` exist, as FML did before Bootstrap.

OpenMods Lib 0.6 to 0.7 also wraps `ItemInWorldManager.tryHarvestBlock` in a context frame (`push`, `pop`). It has no place: the library's outermost frame takes
over, and only a block broken without asking for its drops (silk touch) can leave a drop list behind for the next one.

## Limits

Forge's binary patches are applied before the transformers run only when the Forge universal jar was found (see step 1); without it a transformer
that looks for a Forge-added instruction finds nothing, and the keys are those of the vanilla classes. A place lists the keys of both: Forge adds
locals and turns some tests around, so the same edit has another key on Forge's class (`after:astore 8` becomes `after:astore 9`). Whole-class
replacements are not handled. A cached list is only as good as the jar it was recorded from: after changing the vanilla jar or the transformer, delete
`.legacyconnector/cache`.
