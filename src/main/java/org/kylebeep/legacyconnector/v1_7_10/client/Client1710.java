package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;

/** Client-only registrations for 1.7.10 content (screens, tile entity renderers, special item renderers). */
public final class Client1710 {
    private Client1710() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(ClientGui::onRegisterScreens);
        LegacyFontLines.register(modBus);
        org.kylebeep.legacyconnector.compat.nei.TipLines.register(modBus);
        modBus.addListener(org.kylebeep.legacyconnector.core.client.WorldTypeEditors::onRegister);
        modBus.addListener(LegacyDepthMaskShader::register);
        modBus.addListener(LegacySkyFogShader::register);
        org.kylebeep.legacyconnector.core.glsl.FixedFunctionPrograms.install(modBus);
        org.kylebeep.legacyconnector.core.client.SuffixedSprites.install(modBus);
        // an older mod's GLSL reads its own glFog parameters as gl_Fog (the frame's fog where it set none)
        org.kylebeep.legacyconnector.core.glsl.LegacyGlFog.source(false, () -> {
            LegacyFog.WorldFog own = LegacyFog.worldFog();
            return own == null ? null : new org.kylebeep.legacyconnector.core.glsl.LegacyGlFog.Params(own.start(), own.end(), own.density());
        });
        org.kylebeep.legacyconnector.core.glsl.LegacyGlCoordinates.source(false, () -> {
            LegacyVertices last = RenderContext.immediate();
            return new org.kylebeep.legacyconnector.core.glsl.LegacyGlCoordinates.Current((float) last.lastU(), (float) last.lastV(),
                    legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessX,
                    legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.lastBrightnessY);
        });
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent e) -> {
            for (var key : legacyconnector.v1_7_10.net.minecraft.client.settings.KeyBinding.mcc$registered()) {
                try {
                    e.register(key.mcc$modern());
                } catch (RuntimeException ex) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Keys").warn("Could not register key binding {}", key.getKeyDescription(), ex);
                }
            }
            legacyconnector.v1_7_10.net.minecraft.client.settings.KeyBinding.mcc$mappingsCollected();
        });
        modBus.addListener(Client1710::onRegisterRenderers);
        modBus.addListener((net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent e) -> {
            // 1.7.10 fired SoundSetupEvent and SoundLoadEvent each time its sound system (re)started
            LegacySoundSources.engineReloaded(e.getEngine());
            boolean loaded = LegacySoundSources.engineLoaded();
            var manager = legacyconnector.v1_7_10.net.minecraft.client.audio.SoundManager.INSTANCE;
            manager.mcc$engineLoaded(loaded);
            if (!loaded) return;
            var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            try {
                bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.sound.SoundSetupEvent(manager));
                bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.sound.SoundLoadEvent(manager));
            } catch (RuntimeException | LinkageError ex) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SoundSystem").error("A legacy sound load handler failed", ex);
            }
            // 1.4-1.6 mods add their sound files to the sound pools by name (no sounds.json): make those events known to the engine
            try {
                var modern = net.minecraft.client.Minecraft.getInstance().getSoundManager();
                int n = LegacySoundFiles.registerPoolEvents(modern, legacyconnector.v1_6_4.net.minecraft.client.audio.SoundPool.SOUNDS.mcc$urlsByEvent());
                n += LegacySoundFiles.registerPoolEvents(modern, legacyconnector.v1_6_4.net.minecraft.client.audio.SoundPool.STREAMING.mcc$urlsByEvent());
                if (n > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/SoundSystem").info("{} sound events added from legacy sound pools", n);
            } catch (RuntimeException | LinkageError ex) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SoundSystem").error("Legacy sound pools could not be registered", ex);
            }
        });
        LegacyParticles.register();
        LegacyMusic.register();
        ClientSelfTest.register();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> {
            LegacySoundSources.frame();
            KeptDraw.nextFrame();
        });
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.any()) { // development aid: the hook mixins inject with require = 0, so a miss is silent
            int[] ticks = {0};
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
                if (++ticks[0] != 200) return; // the renderers exist by now
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").info("1.12.2 coremod mixins on the client: {}",
                        org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodMixinCheck1122.report(true));
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Coremods").info("1.7.10 coremod mixins on the client: {}",
                        org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodMixinCheck1710.report(true));
            });
        }
        if (org.kylebeep.legacyconnector.v1_6_4.bridge.Mc125Host.active()) {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
                var mc = net.minecraft.client.Minecraft.getInstance();
                var server = mc.getSingleplayerServer();
                var there = server == null || mc.level == null || mc.player == null || mc.isPaused() ? null : server.getLevel(mc.level.dimension());
                if (there != null) org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity.mcc$followServer(mc.level, there, mc.player.blockPosition());
            });
        }
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> IsbrhBlockModel.drawFailedAgain());
        LoadingScreens1710.register(net.neoforged.neoforge.common.NeoForge.EVENT_BUS);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                (net.neoforged.neoforge.client.event.ClientTickEvent.Pre e) -> ReplacedKeys1710.tick());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,
                (net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> LeafGraphics.tellGameLeaves(false)); // before the mods' render ticks, which copy it
        WorldScreenshotTest.register();
        ScreenEvents1710.register();
        org.kylebeep.legacyconnector.core.client.TooltipOnTop.register();
        org.kylebeep.legacyconnector.compat.gtnhlib.RenderTooltipEvents.register();
        org.kylebeep.legacyconnector.compat.gtnhlib.MeshTessellator.register();
        RenderEvents1710.register();
        RenderContext.guardListeners();
        FirstPersonPose.register();
        LegacyKeyConflicts.register();
        LegacyArmorLayer.registerOverlayHiding();
        HudEvents1710.register();
        ClientCommands1710.register();
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent e) ->
                e.register(org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.EFFECTS, new LegacyDimensionEffects()));
        modBus.addListener((net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent e) -> {
            if (!e.getAtlas().location().equals(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS)) return;
            AtlasUV.invalidate();
            TextureAlpha.clear(); // the block atlas is stitched again on every resource reload
            DisplayLists.clearBaked(); // baked display lists hold atlas coordinates
            org.kylebeep.legacyconnector.v1_7_10.Assets1710.postStitched();
        });
        // after the game's own listeners (the models are the new ones then): answers taken from the packs before are asked again
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) -> e.registerReloadListener(
                (net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
                    VanillaModelIcons.clear();
                    ClasspathTextures.reloaded();
                    LegacyParticleSheets.reloaded();
                    BoundTextureSize.reloaded();
                }));
        modBus.addListener(Client1710::onRegisterExtensions);
        modBus.addListener(Client1710::onRegisterItemColors);
        modBus.addListener(Client1710::onRegisterBlockColors);
        modBus.addListener(Client1710::onModifyBaking);
        modBus.addListener(LateHeldDisplay::onModifyBaking);
        SharedItemModels.register(modBus);
        modBus.addListener(Client1710::onAddLayers);
        // after the mods that add layers to the game's renderers
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, VanillaOverrides1710::onAddLayers);
    }

    /** Legacy armor is drawn by its own layer on players and humanoid mobs. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        // nothing to add when no 1.7.10-family mod is installed: the renderers stay exactly as vanilla and other mods built them
        if (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily("1.7.10")) return;
        for (var skin : event.getSkins()) {
            var renderer = event.getSkin(skin);
            if (renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer player) {
                player.addLayer(new LegacyArmorLayer(player));
                player.layers.add(0, new LegacyPlayerSpecialsLayer(player, true));
                player.addLayer(new LegacyPlayerSpecialsLayer(player, false));
            }
        }
        for (var type : event.getEntityTypes()) {
            var renderer = event.getRenderer((net.minecraft.world.entity.EntityType) type);
            if (renderer instanceof net.minecraft.client.renderer.entity.HumanoidMobRenderer humanoid) {
                humanoid.addLayer(new LegacyArmorLayer(humanoid));
            } else if (renderer instanceof net.minecraft.client.renderer.entity.ArmorStandRenderer stand) {
                // armor stands show legacy armor too (1.7.10 had none, but players put legacy suits and armor on them)
                stand.addLayer(new LegacyArmorLayer(stand));
            }
        }
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        org.kylebeep.legacyconnector.core.client.ReplacedSignRenderer.add(new SignRenderer1710());
        if (TileEntityBridge.type() != null) event.registerBlockEntityRenderer(TileEntityBridge.type(), ctx -> new LegacyBlockEntityRenderer());
        for (var type : org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.allTypes()) {
            @SuppressWarnings("unchecked")
            var t = (net.minecraft.world.entity.EntityType<net.minecraft.world.entity.Entity>) type;
            event.registerEntityRenderer(t, LegacyEntityRenderer::new);
        }
    }

    /** Blocks drawn by a legacy ISimpleBlockRenderingHandler get a model that runs it (see IsbrhBlockModel). */
    private static void onModifyBaking(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        int replaced = 0;
        for (Block block : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modBlocks()) {
            if (block.mcc$modern == null) continue;
            int renderId;
            try {
                renderId = block.getRenderType();
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            // a mod's handler, or 1.7.10's own renderer of a vanilla render type that no static model can show (panes)
            var builtIn = legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(renderId) == null
                    ? VanillaBlockRenderers.forBlock(block, renderId) : null;
            boolean own = builtIn != null || legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(renderId) != null;
            // a block its generated model shows, but not everywhere
            var inFront = own ? null : VanillaBlockRenderers.inFront(block, renderId);
            if (!own && inFront == null) continue;
            var states = familyStates(block.mcc$modern);
            if (block.mcc$modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a && a.deepVariant() != null) {
                states.addAll(familyStates(a.deepVariant().block())); // the deepslate ore variant is drawn by the same handler
            }
            for (var state : states) {
                var location = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                var original = models.get(location);
                if (original == null || original instanceof IsbrhBlockModel || original instanceof DispatchedBlockModel) continue;
                if (!own) {
                    models.put(location, new DispatchedBlockModel(original, block, renderId, inFront));
                    continue;
                }
                var model = IsbrhBlockModel.create(original, block, renderId, builtIn);
                boolean deep = state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a && a.isDeepVariant();
                models.put(location, deep ? model.onDeepslate() : model);
                replaced++;
            }
        }
        for (var entry : org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaSwap1710.ownLooks().entrySet()) {
            Block block = entry.getKey();
            int renderId = block.getRenderType();
            // render type -1: 1.7.10 drew nothing in the chunk, the tile entity's renderer draws the block
            boolean handled = legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(renderId) != null;
            if (!handled && renderId >= 0) continue;
            for (var state : entry.getValue()) {
                var location = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                var original = models.get(location);
                if (original == null || original instanceof IsbrhBlockModel || original instanceof DrawnElsewhere) continue;
                models.put(location, handled ? IsbrhBlockModel.create(original, block, renderId, null) : new DrawnElsewhere(original));
                replaced++;
            }
        }
        if (replaced > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/ISBRH").info("{} block states are drawn by legacy block renderers", replaced);
    }

    /** The model of a block its tile entity's renderer draws: no faces, the particles of the one it wraps. */
    private static final class DrawnElsewhere extends net.neoforged.neoforge.client.model.BakedModelWrapper<net.minecraft.client.resources.model.BakedModel> {
        DrawnElsewhere(net.minecraft.client.resources.model.BakedModel original) {
            super(original);
        }

        @Override
        public java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.core.Direction side, net.minecraft.util.RandomSource random) {
            return java.util.List.of();
        }

        @Override
        public java.util.List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.core.Direction side, net.minecraft.util.RandomSource random, net.neoforged.neoforge.client.model.data.ModelData data,
                net.minecraft.client.renderer.RenderType type) {
            return java.util.List.of();
        }
    }

    /** Blocks that colour themselves (leaves, grass, anything overriding colorMultiplier/getRenderColor) tint index 0 of their model. */
    private static void onRegisterBlockColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        for (legacyconnector.v1_7_10.net.minecraft.block.Block block : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modBlocks()) {
            if (block.mcc$modern == null || !org.kylebeep.legacyconnector.v1_7_10.Assets1710.tinted(block)) continue;
            event.register((state, level, pos, tint) -> {
                try {
                    if (level != null && pos != null) {
                        return 0xFF000000 | block.colorMultiplier(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ());
                    }
                    return 0xFF000000 | block.getRenderColor(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(state));
                } catch (RuntimeException | LinkageError e) {
                    // a tint getter that cannot answer block queries (Distant Horizons' LOD colours throw from getBlockState): the block's
                    // own colour for this state, not white, which would leave the grey leaf texture untinted
                    try {
                        return 0xFF000000 | block.getRenderColor(org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(state));
                    } catch (RuntimeException | LinkageError e2) {
                        return 0xFFFFFFFF;
                    }
                }
            }, familyBlocks(block.mcc$modern));
        }
    }

    /** A legacy block's modern block and its flattened subtype blocks (see BlockFlattening1710). */
    private static net.minecraft.world.level.block.Block[] familyBlocks(net.minecraft.world.level.block.Block modern) {
        if (!(modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a)) return new net.minecraft.world.level.block.Block[] {modern};
        return a.familyBlocks().toArray(net.minecraft.world.level.block.Block[]::new);
    }

    /** Every state of a legacy block, flattened subtype blocks included. */
    private static java.util.List<net.minecraft.world.level.block.state.BlockState> familyStates(net.minecraft.world.level.block.Block modern) {
        java.util.List<net.minecraft.world.level.block.state.BlockState> out = new java.util.ArrayList<>();
        for (var b : familyBlocks(modern)) out.addAll(b.getStateDefinition().getPossibleStates());
        return out;
    }

    /** Legacy items tinted per render pass (spawn eggs, dyed items): layer N of the item model is pass N. */
    private static final java.util.Set<String> TINT_FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * A mod item of a vanilla class that colours its icon itself (a potion's liquid, a firework charge, an egg): it need not override
     * {@code getColorFromItemStack} to be tinted (ChromatiCraft's crystal potions only answer {@code getColorFromDamage}, which the potion asks).
     */
    static boolean coloursItself(Item item) {
        return item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemPotion
                || item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemFireworkCharge
                || item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemMonsterPlacer
                || item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemColored
                || item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemLeaves
                || item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemDoublePlant
                || item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemLilyPad;
    }

    private static void onRegisterItemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        for (Item item : ItemBridge.modItems()) {
            try {
                boolean tintedBlock = item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib && ib.mcc$block() != null
                        && org.kylebeep.legacyconnector.v1_7_10.Assets1710.tinted(ib.mcc$block());
                boolean colouredArmour = item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor armour && armour.mcc$coloured();
                if (!tintedBlock && !colouredArmour && !coloursItself(item) && !org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.overrides(item, "getColorFromItemStack",
                        legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class)) continue;
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            event.register((stack, tint) -> {
                try {
                    var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
                    var tinting = blockTint(item);
                    return 0xFF000000 | (tinting != null ? tinting.getRenderColor(view.getItemDamage()) : item.getColorFromItemStack(view, tint));
                } catch (RuntimeException | LinkageError e) {
                    // a failing colour answers white: say so once per item class, or a whole mod's items silently lose their tint
                    if (TINT_FAILED.add(item.getClass().getName())) {
                        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").warn("Item colour of {} failed (items drawn white): {}", item.getClass().getName(), e.toString(), e);
                    }
                    return 0xFFFFFFFF;
                }
            }, item.mcc$variants.values().toArray(new net.minecraft.world.item.Item[0]));
        }
    }

    /**
     * The block whose render colour an item drawn as a 3D block takes, or null when the item's own colour counts. 1.2.5 to 1.7.10
     * ({@code RenderBlocks.renderBlockAsItem}) set the colour of {@code Block.getRenderColor} right before drawing the block, over what
     * {@code getColorFromItemStack} had set; that one is seen on flat icons only. Vanilla's grass block was the exception.
     */
    private static legacyconnector.v1_7_10.net.minecraft.block.Block blockTint(Item item) {
        if (!(item instanceof ItemBlock ib) || ib.getSpriteNumber() != 0) return null;
        var block = ib.mcc$block();
        return block != null && block != legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass && org.kylebeep.legacyconnector.v1_7_10.Assets1710.inventory3d(block) ? block : null;
    }

    private static void onRegisterExtensions(RegisterClientExtensionsEvent event) {
        LegacyEffectIcons.register(event);
        for (var block : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.modBlocks()) {
            if (block.mcc$modern != null) LegacyBlockEffects.register(event, block, familyBlocks(block.mcc$modern));
        }
        IClientItemExtensions chest = new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new LegacyChestItemRenderer();
                return renderer;
            }

            // Forge's Item.getFontRenderer: the tooltip and stack count in the item's own font
            @Override
            public net.minecraft.client.gui.Font getFont(net.minecraft.world.item.ItemStack stack, FontContext context) {
                return LegacyFont1710.forItem(stack);
            }

            // Forge's Item.renderHelmetOverlay: what a worn helmet draws over the view (gas masks, goggles)
            @Override
            public void renderHelmetOverlay(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player,
                    net.minecraft.client.gui.GuiGraphics graphics, net.minecraft.client.DeltaTracker partial) {
                HudEvents1710.helmetOverlay(stack, graphics, partial.getGameTimeDeltaPartialTick(false));
            }
        };
        IClientItemExtensions custom = new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            // 1.7.10 turned a sword across the view while it blocked; the game has no such pose
            @Override
            public boolean applyForgeHandTransform(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.player.LocalPlayer player,
                    net.minecraft.world.entity.HumanoidArm arm, net.minecraft.world.item.ItemStack stack, float partialTick, float equip, float swing) {
                if (!SwordBlock1710.blocking(player, arm, stack)) return false;
                SwordBlock1710.firstPerson(pose, arm == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1, equip, swing);
                return true;
            }

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new LegacyItemRenderer();
                return renderer;
            }

            // Forge's Item.getFontRenderer: the tooltip and stack count in the item's own font
            @Override
            public net.minecraft.client.gui.Font getFont(net.minecraft.world.item.ItemStack stack, FontContext context) {
                return LegacyFont1710.forItem(stack);
            }

            // Forge's Item.renderHelmetOverlay: what a worn helmet draws over the view (gas masks, goggles)
            @Override
            public void renderHelmetOverlay(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player,
                    net.minecraft.client.gui.GuiGraphics graphics, net.minecraft.client.DeltaTracker partial) {
                HudEvents1710.helmetOverlay(stack, graphics, partial.getGameTimeDeltaPartialTick(false));
            }
        };
        for (var twin : org.kylebeep.legacyconnector.v1_7_10.bridge.TwinOreItems1710.all()) event.registerItem(custom, twin.item());
        for (Item item : ItemBridge.modItems()) {
            // a name another hosted version registered first stays that version's item (LegacyRegistrar keeps the first): not ours to draw
            var variants = item.mcc$variants.values().stream()
                    .filter(v -> !v.getClass().getName().startsWith("org.kylebeep.legacyconnector.v1_12_2.")).toArray(net.minecraft.world.item.Item[]::new);
            if (variants.length == 0) continue;
            try {
                if (item instanceof ItemBlock ib && isChestStyle(ib.mcc$block())) {
                    event.registerItem(chest, variants);
                } else {
                    // Only used where the generated model is builtin/entity: items with a Forge IItemRenderer, which mods
                    // may register after this event (the renderer is looked up per stack).
                    event.registerItem(custom, variants);
                }
            } catch (RuntimeException | LinkageError e) {
                // A mod whose classes failed to initialise must not take the whole game down at start-up.
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Client").debug("Skipping client extensions of {}: {}", item, e.toString());
                continue;
            }
        }
    }

    public static boolean isChestStyle(Block block) {
        try {
            return block.getRenderType() == 22;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
