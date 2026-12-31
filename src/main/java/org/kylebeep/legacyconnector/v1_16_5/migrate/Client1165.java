package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.concurrent.Callable;
import java.util.function.Supplier;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client side of forward stage A1 (1.16.5): the item renderers Forge 1.16 mods gave with their item properties ({@link Isters1165}). */
public final class Client1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");

    private Client1165() {}

    public static void install(IEventBus modBus) {
        org.kylebeep.legacyconnector.v1_16_5.client.Tooltips1165.activate();
        org.kylebeep.legacyconnector.v1_16_5.client.ClientEvents1165.install();
        // materials mods add to 1.16's static ModelBakery.UNREFERENCED_TEXTURES (lexicon and block entity textures) join their atlas on the first load
        org.kylebeep.legacyconnector.v1_16_5.client.RemovedFields1165.installAtlasSprites();
        modBus.addListener(Client1165::registerExtensions);
        modBus.addListener(org.kylebeep.legacyconnector.v1_16_5.client.CoreShaders1165::register);
        // the fixed-function programs 1.16 render types draw with (RenderTypes1165); installed once for every version
        org.kylebeep.legacyconnector.core.glsl.FixedFunctionPrograms.install(modBus);
        // raw glClipPlane planes cut the draws no fixed-function program makes (vanilla types a mod wraps, a shader pack's programs)
        org.kylebeep.legacyconnector.core.glsl.ClipMesh.source(GlFixed1165::planes);
        // layers mods added to the player renderers before the game built any (getSkinMap() in a setup event)
        modBus.addListener(org.kylebeep.legacyconnector.v1_20_1.migrate.PendingSkinRenderersClient::addLayers);
        // player renderers mods put into 1.16's playerRenderers map take the game's place after every reload
        org.kylebeep.legacyconnector.v1_16_5.client.SkinRenderers1165.install(modBus);
        // layers mods added to the mobs' renderers at client setup, through 1.16's renderers map
        org.kylebeep.legacyconnector.v1_16_5.client.EntityRenderers1165.install(modBus);
        // the mods' own skull types: a model and a skin each (Forge 36 had no registration for either)
        modBus.addListener(org.kylebeep.legacyconnector.v1_16_5.client.Skulls1165::createSkullModels);
    }

    private static void registerExtensions(RegisterClientExtensionsEvent e) {
        registerBlockHooks(e);
        registerEffectHooks(e);
        java.util.Map<Item, Supplier<Callable<?>>> isters = Isters1165.items();
        java.util.Set<Item> items = new java.util.LinkedHashSet<>(isters.keySet());
        java.util.Map<Item, java.lang.reflect.Method> armorModels = armorModels();
        items.addAll(armorModels.keySet());
        java.util.Map<Item, java.lang.reflect.Method> overlays = helmetOverlays();
        items.addAll(overlays.keySet());
        java.util.Map<Item, java.lang.reflect.Method> fonts = ownHooks("getFontRenderer", net.minecraft.world.item.ItemStack.class);
        items.addAll(fonts.keySet());
        for (Item item : items) {
            try {
                e.registerItem(extensions(item, armorModels.get(item), overlays.get(item), fonts.get(item)), item);
            } catch (RuntimeException ex) {
                LOG.warn("Could not register the client extensions of {}: {}", item, ex.toString());
            }
        }
        extensionsRegistered = true;
        makeEarly(isters.keySet());
    }

    /**
     * Forge 36 made an item's renderer with the item, so what its constructor registers (a model or a resource listener of the mod's own loader) was
     * there for the first resource load. This event comes before that load, with the renderers' dispatchers in place; a renderer first made when the
     * item is drawn missed it and drew missing models. One that cannot be made yet is made when it is drawn.
     */
    private static void makeEarly(java.util.Set<Item> items) {
        for (Item item : items) {
            Supplier<Callable<?>> ister = Isters1165.of(item);
            if (ister == null) continue;
            Throwable failed = keepIfMade(OWN, item, () -> (BlockEntityWithoutLevelRenderer) ister.get().call());
            if (failed != null) LOG.debug("The item renderer of {} is made when it is drawn, not now: {}", item, failed.toString());
        }
    }

    /** Puts what {@code make} answers into {@code made} unless the key has a value; a failure or null leaves the key out, and the failure is answered. */
    static <K, V> Throwable keepIfMade(java.util.Map<K, java.util.Optional<V>> made, K key, Callable<? extends V> make) {
        if (made.containsKey(key)) return null;
        try {
            V value = make.call();
            if (value != null) made.putIfAbsent(key, java.util.Optional.of(value));
            return null;
        } catch (Exception | LinkageError e) {
            return e;
        }
    }

    /** Whether NeoForge's client extensions event ran: a renderer given later goes into its map ({@link #rendererChanged}). */
    private static volatile boolean extensionsRegistered;

    /**
     * An item got its renderer after the client extensions event ({@code Item.ister} written at client setup, {@link Isters1165#fieldSet}): its
     * extensions ask {@link #ownRenderer} each time, so an item that has them draws the new one; one that has none gets them now, in the map
     * {@code IClientItemExtensions.of} reads (as a Forge 1.20.1 {@code Item.renderProperties} write does, {@code ApiCompatClient}).
     */
    static void rendererChanged(Item item) {
        OWN.remove(item);
        if (!extensionsRegistered) return;
        java.util.Map<Item, IClientItemExtensions> map = org.kylebeep.legacyconnector.mixin.ClientExtensionsManagerAccess.legacyconnector$itemExtensions();
        synchronized (map) {
            if (!map.containsKey(item)) map.put(item, extensions(item, null, null, null));
        }
    }

    /** The client extensions of a 1.16 item: its own renderer (asked each time, so a later one counts), its own armor model, helmet overlay and font. */
    private static IClientItemExtensions extensions(Item item, java.lang.reflect.Method armorModel, java.lang.reflect.Method overlay,
            java.lang.reflect.Method font) {
        return new IClientItemExtensions() {
            private boolean armorFailed;
            private boolean overlayFailed;
            private boolean fontFailed;

            @Override
            public void renderHelmetOverlay(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player,
                    net.minecraft.client.gui.GuiGraphics graphics, net.minecraft.client.DeltaTracker partial) {
                if (overlay == null || overlayFailed) return;
                graphics.flush(); // the mod draws at once: what the HUD queued before belongs under it
                try {
                    overlay.invoke(item, stack, player, graphics.guiWidth(), graphics.guiHeight(), partial.getGameTimeDeltaPartialTick(false));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    overlayFailed = true; // once per item, this is asked every frame
                    Throwable cause = ex instanceof java.lang.reflect.InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : ex;
                    LOG.warn("The helmet overlay of {} failed and is not drawn any more: {}", item, cause.toString(), cause);
                }
            }

            // Forge 36 asked Item.getFontRenderer(stack) for the tooltip and the stack count alike
            @Override
            public net.minecraft.client.gui.Font getFont(net.minecraft.world.item.ItemStack stack, FontContext context) {
                if (font == null || fontFailed) return null;
                try {
                    return (net.minecraft.client.gui.Font) font.invoke(item, stack);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    fontFailed = true;
                    Throwable cause = ex instanceof java.lang.reflect.InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : ex;
                    LOG.warn("The font of {} failed, its text is drawn in the game's: {}", item, cause.toString(), cause);
                    return null;
                }
            }

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                BlockEntityWithoutLevelRenderer renderer = ownRenderer(item);
                return renderer != null ? renderer : IClientItemExtensions.super.getCustomRenderer();
            }

            @Override
            public net.minecraft.client.model.HumanoidModel<?> getHumanoidArmorModel(net.minecraft.world.entity.LivingEntity entity,
                    net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.client.model.HumanoidModel<?> original) {
                if (armorModel != null && !armorFailed) {
                    try {
                        Object model = armorModel.invoke(item, entity, stack, slot, original);
                        if (model instanceof net.minecraft.client.model.HumanoidModel<?> own) return own;
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                        // once per item: the vanilla model from here on (this is asked every frame)
                        armorFailed = true;
                        Throwable cause = ex instanceof java.lang.reflect.InvocationTargetException ite && ite.getCause() != null ? ite.getCause() : ex;
                        LOG.warn("The armor model of {} failed, the vanilla model is drawn: {}", item, cause.toString(), cause);
                    }
                }
                return IClientItemExtensions.super.getHumanoidArmorModel(entity, stack, slot, original);
            }
        };
    }

    /**
     * The blocks of Forge 1.16.5 mods that override Forge 36's client hooks {@code addHitEffects}, {@code addDestroyEffects} or {@code getFogColor}
     * (marked {@link Hooks1165.HitEffects} and so on by the migration). Forge 37 moved them to the block's client extensions; NeoForge asks only those.
     */
    private static void registerBlockHooks(RegisterClientExtensionsEvent e) {
        for (net.minecraft.world.level.block.Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            if (!(block instanceof Hooks1165.HitEffects || block instanceof Hooks1165.DestroyEffects || block instanceof Hooks1165.FogColor)) continue;
            try {
                e.registerBlock(new net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions() {
                    @Override
                    public boolean addHitEffects(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
                            net.minecraft.world.phys.HitResult target, net.minecraft.client.particle.ParticleEngine manager) {
                        return block instanceof Hooks1165.HitEffects own && guarded(() -> own.addHitEffects(state, level, target, manager), block, "addHitEffects");
                    }

                    @Override
                    public boolean addDestroyEffects(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
                            net.minecraft.core.BlockPos pos, net.minecraft.client.particle.ParticleEngine manager) {
                        return block instanceof Hooks1165.DestroyEffects own && guarded(() -> own.addDestroyEffects(state, level, pos, manager), block, "addDestroyEffects");
                    }

                    @Override
                    public org.joml.Vector3d getFogColor(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.LevelReader level,
                            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.Entity entity, org.joml.Vector3d originalColor, float partialTick) {
                        if (!(block instanceof Hooks1165.FogColor own)) return originalColor;
                        try {
                            net.minecraft.world.phys.Vec3 c = own.getFogColor(state, level, pos, entity,
                                    new net.minecraft.world.phys.Vec3(originalColor.x, originalColor.y, originalColor.z), partialTick);
                            return c == null ? originalColor : new org.joml.Vector3d(c.x, c.y, c.z);
                        } catch (RuntimeException | LinkageError ex) {
                            LOG.debug("getFogColor of {} failed", block, ex);
                            return originalColor;
                        }
                    }
                }, block);
            } catch (RuntimeException ex) {
                LOG.warn("Could not register the client extensions of {}: {}", block, ex.toString());
            }
        }
    }

    /**
     * The mob effects of Forge 1.16.5 mods that override Forge 36's {@code shouldRender}, {@code shouldRenderHUD} or {@code shouldRenderInvText}
     * (marked {@link Hooks1165.EffectVisible} and so on), or that draw their own {@code renderInventoryEffect} / {@code renderHUDEffect}. NeoForge asks
     * the effect's client extensions; a hidden text means the extension drew it, so the inventory leaves the name and time out. Forge 36 called
     * {@code renderInventoryEffect} in the inventory's text pass before asking {@code shouldRenderInvText} (NeoForge's {@code renderInventoryText}),
     * and {@code renderHUDEffect} where the HUD queues the vanilla icon, which it still draws (so the extension answers false).
     *
     * <p>1.13.2 had no sprite per effect: a mod's effect had an icon only if it drew one (Forge 25 calls the two methods without one), so the sprite, which
     * would be the missing texture, stays out for those mods, and the inventory's drawing comes in the icon pass, which the narrow list has too.
     */
    private static void registerEffectHooks(RegisterClientExtensionsEvent e) {
        for (net.minecraft.world.effect.MobEffect effect : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT) {
            boolean inventory = org.kylebeep.legacyconnector.v1_16_5.client.BlockItemClient1165.drawsInventory(effect);
            boolean hud = org.kylebeep.legacyconnector.v1_16_5.client.BlockItemClient1165.drawsHud(effect);
            boolean ownIcon = org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(effect.getClass()).startsWith("1.13");
            if (!(inventory || hud || ownIcon || effect instanceof Hooks1165.EffectVisible || effect instanceof Hooks1165.EffectHudVisible
                    || effect instanceof Hooks1165.EffectText)) continue;
            try {
                e.registerMobEffect(new net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions() {
                    @Override
                    public boolean isVisibleInInventory(net.minecraft.world.effect.MobEffectInstance instance) {
                        return !(effect instanceof Hooks1165.EffectVisible own) || guarded(() -> own.shouldRender(instance), effect, "shouldRender", true);
                    }

                    @Override
                    public boolean isVisibleInGui(net.minecraft.world.effect.MobEffectInstance instance) {
                        return !(effect instanceof Hooks1165.EffectHudVisible own) || guarded(() -> own.shouldRenderHUD(instance), effect, "shouldRenderHUD", true);
                    }

                    @Override
                    public boolean renderInventoryText(net.minecraft.world.effect.MobEffectInstance instance,
                            net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<?> screen, net.minecraft.client.gui.GuiGraphics graphics,
                            int x, int y, int blitOffset) {
                        if (inventory && !ownIcon) {
                            org.kylebeep.legacyconnector.v1_16_5.client.BlockItemClient1165.renderInventoryEffect(instance, screen,
                                    org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.pose(graphics), x, y, blitOffset);
                        }
                        return effect instanceof Hooks1165.EffectText own && !guarded(() -> own.shouldRenderInvText(instance), effect, "shouldRenderInvText", true);
                    }

                    /** {@code x} is where the game draws its icon; the old game drew it at +6, +7 of the panel's corner and gave the methods the corner. */
                    @Override
                    public boolean renderInventoryIcon(net.minecraft.world.effect.MobEffectInstance instance,
                            net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<?> screen, net.minecraft.client.gui.GuiGraphics graphics,
                            int x, int y, int blitOffset) {
                        if (ownIcon) indexedIcon(effect, graphics, x, y + 7, 1.0F);
                        if (inventory && ownIcon) {
                            org.kylebeep.legacyconnector.v1_16_5.client.BlockItemClient1165.renderInventoryEffect(instance, screen,
                                    org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.pose(graphics), x - 6, y, blitOffset);
                        }
                        return ownIcon;
                    }

                    @Override
                    public boolean renderGuiIcon(net.minecraft.world.effect.MobEffectInstance instance, net.minecraft.client.gui.Gui gui,
                            net.minecraft.client.gui.GuiGraphics graphics, int x, int y, float z, float alpha) {
                        if (ownIcon) indexedIcon(effect, graphics, x + 3, y + 3, alpha);
                        if (hud) {
                            if (ownIcon) graphics.setColor(1.0F, 1.0F, 1.0F, alpha); // 1.13 had set it for its own icon, an ending effect blinks
                            org.kylebeep.legacyconnector.v1_16_5.client.BlockItemClient1165.renderHUDEffect(instance, gui,
                                    org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.pose(graphics), x, y, z, alpha);
                            if (ownIcon) graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
                        }
                        return ownIcon;
                    }
                }, effect);
            } catch (RuntimeException ex) {
                LOG.warn("Could not register the client extensions of {}: {}", effect, ex.toString());
            }
        }
    }

    /** 1.13.2 drew the cell of the bound texture that the effect names before it called the effect's own drawing. */
    private static void indexedIcon(net.minecraft.world.effect.MobEffect effect, net.minecraft.client.gui.GuiGraphics graphics, int x, int y, float alpha) {
        try {
            org.kylebeep.legacyconnector.v1_13_2.client.EffectIcons1132.draw(effect, graphics, x, y, alpha);
        } catch (RuntimeException | LinkageError ex) {
            LOG.debug("The status icon of {} failed", effect, ex);
        }
    }

    private static boolean guarded(java.util.function.BooleanSupplier hook, Object owner, String name) {
        return guarded(hook, owner, name, false);
    }

    /** A mod hook asked every frame: its exception is logged at debug level and the Forge default stands. */
    private static boolean guarded(java.util.function.BooleanSupplier hook, Object owner, String name, boolean fallback) {
        try {
            return hook.getAsBoolean();
        } catch (RuntimeException | LinkageError ex) {
            LOG.debug("{} of {} failed", name, owner, ex);
            return fallback;
        }
    }

    /**
     * The items of Forge 1.16.5 mods that override Forge 36's {@code Item.getArmorModel(entity, stack, slot, default)} (gone since Forge 37, where it moved to
     * the item's render properties; NeoForge asks {@code IClientItemExtensions.getHumanoidArmorModel}). Without it a mod's armor texture, laid out for its own
     * model, was drawn on the vanilla one.
     */
    private static java.util.Map<Item, java.lang.reflect.Method> armorModels() {
        return ownHooks("getArmorModel", net.minecraft.world.entity.LivingEntity.class, net.minecraft.world.item.ItemStack.class,
                net.minecraft.world.entity.EquipmentSlot.class, net.minecraft.client.model.HumanoidModel.class);
    }

    /** The items that override Forge 25 to 36's {@code Item.renderHelmetOverlay(stack, player, width, height, partialTicks)}, a client extension since. */
    private static java.util.Map<Item, java.lang.reflect.Method> helmetOverlays() {
        return ownHooks("renderHelmetOverlay", net.minecraft.world.item.ItemStack.class, net.minecraft.world.entity.player.Player.class,
                int.class, int.class, float.class);
    }

    /** The items of mods up to 1.16.5 whose class declares the hook itself. */
    private static java.util.Map<Item, java.lang.reflect.Method> ownHooks(String name, Class<?>... parameters) {
        java.util.Map<Item, java.lang.reflect.Method> out = new java.util.LinkedHashMap<>();
        for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            if (!org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.upTo1165(id.getNamespace())) continue;
            try {
                java.lang.reflect.Method m = Declared.publicMethod(item.getClass(), name, parameters);
                String owner = m.getDeclaringClass().getName();
                if (owner.startsWith("net.minecraft.") || owner.startsWith("net.neoforged.") || owner.startsWith("org.kylebeep.") || owner.startsWith("legacyconnector.")) continue;
                m.setAccessible(true);
                out.put(item, m);
            } catch (NoSuchMethodException | RuntimeException | LinkageError ignored) {
                // no hook of its own
            }
        }
        return out;
    }

    /** Forge 36's {@code Item.getFontRenderer(stack)} as a mod calls it on any item: the font of the item's own, null for the game's. */
    public static Object itemFont(Item item, net.minecraft.world.item.ItemStack stack) {
        return IClientItemExtensions.of(item).getFont(stack, IClientItemExtensions.FontContext.TOOLTIP);
    }

    private static BlockEntityWithoutLevelRenderer make(Supplier<Callable<?>> ister) {
        try {
            return (BlockEntityWithoutLevelRenderer) ister.get().call();
        } catch (Exception ex) {
            LOG.warn("A legacy item renderer could not be made: {}", ex.toString());
            return null;
        }
    }

    /** The renderers made of the items' own suppliers, one per item (the extensions and Forge 36's getter answer the same instance). */
    private static final java.util.Map<Item, java.util.Optional<BlockEntityWithoutLevelRenderer>> OWN = new java.util.concurrent.ConcurrentHashMap<>();

    /** The renderer the item was built with ({@code Item.Properties.setISTER}), made once; null when it has none or it could not be made. */
    static BlockEntityWithoutLevelRenderer ownRenderer(Item item) {
        Supplier<Callable<?>> ister = Isters1165.of(item);
        if (ister == null) return null;
        return OWN.computeIfAbsent(item, i -> java.util.Optional.ofNullable(make(ister))).orElse(null);
    }

    /** Forge 36's {@code Item.getItemStackTileEntityRenderer()}, put back on every item ({@code LegacyItemStackRendererMixin}): a mod's mixin may answer it. */
    public interface LegacyRendererGetter {
        BlockEntityWithoutLevelRenderer getItemStackTileEntityRenderer();
    }

    /**
     * Forge 36 {@code Item.getItemStackTileEntityRenderer()} as a 1.16 mod calls it: the item's own method, so that a mod's mixin of it answers (Forge 36's
     * item renderer and its callers asked the same method).
     */
    public static BlockEntityWithoutLevelRenderer getItemStackTileEntityRenderer(Item item) {
        return item instanceof LegacyRendererGetter g ? g.getItemStackTileEntityRenderer() : layerRenderer(item);
    }

    /**
     * The renderer the item's put-back {@code getItemStackTileEntityRenderer()} answers when no mixin changes it: the renderer the item was built with,
     * else the one its client extensions give (the vanilla one when it has none). Forge 36 answered from the item itself, so mods asked while their items
     * registered (Create files the items whose renderer is its own type); NeoForge's default asks the item renderer, which does not exist yet then: null
     * until it does.
     */
    public static BlockEntityWithoutLevelRenderer layerRenderer(Item item) {
        BlockEntityWithoutLevelRenderer own = ownRenderer(item);
        if (own != null) return own;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.getItemRenderer() == null) return null;
        return IClientItemExtensions.of(item).getCustomRenderer();
    }

    /** The renderer the item renderer draws a built-in model item with: the item's put-back method (a mod's mixin may answer it); null: the game's own. */
    public static BlockEntityWithoutLevelRenderer drawRenderer(Item item) {
        return item instanceof LegacyRendererGetter g ? g.getItemStackTileEntityRenderer() : null;
    }
}
