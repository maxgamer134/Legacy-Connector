package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.concurrent.Callable;
import java.util.function.Supplier;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client side of forward stage A1 (1.16.5): the item renderers Forge 1.16 mods gave with their item properties ({@link Isters1165}). */
public final class Client1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");

    private Client1165() {}

    public static void install(IEventBus modBus) {
        org.kylepitcock.legacyconnector.v1_16_5.client.Tooltips1165.activate();
        org.kylepitcock.legacyconnector.v1_16_5.client.ClientEvents1165.install();
        // materials mods add to 1.16's static ModelBakery.UNREFERENCED_TEXTURES (lexicon and block entity textures) join their atlas on the first load
        org.kylepitcock.legacyconnector.v1_16_5.client.RemovedFields1165.installAtlasSprites();
        modBus.addListener(Client1165::registerExtensions);
        modBus.addListener(org.kylepitcock.legacyconnector.v1_16_5.client.CoreShaders1165::register);
        // layers mods added to the player renderers before the game built any (getSkinMap() in a setup event)
        modBus.addListener(org.kylepitcock.legacyconnector.v1_20_1.migrate.PendingSkinRenderersClient::addLayers);
        // the mods' own skull types: a model and a skin each (Forge 36 had no registration for either)
        modBus.addListener(org.kylepitcock.legacyconnector.v1_16_5.client.Skulls1165::createSkullModels);
    }

    private static void registerExtensions(RegisterClientExtensionsEvent e) {
        registerBlockHooks(e);
        registerEffectHooks(e);
        java.util.Map<Item, Supplier<Callable<?>>> isters = Isters1165.items();
        java.util.Set<Item> items = new java.util.LinkedHashSet<>(isters.keySet());
        java.util.Map<Item, java.lang.reflect.Method> armorModels = armorModels();
        items.addAll(armorModels.keySet());
        for (Item item : items) {
            Supplier<Callable<?>> ister = isters.get(item);
            java.lang.reflect.Method armorModel = armorModels.get(item);
            try {
                e.registerItem(new IClientItemExtensions() {
                    private BlockEntityWithoutLevelRenderer renderer;
                    private boolean armorFailed;

                    @Override
                    public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                        if (renderer == null && ister != null) renderer = make(ister);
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
                }, item);
            } catch (RuntimeException ex) {
                LOG.warn("Could not register the client extensions of {}: {}", item, ex.toString());
            }
        }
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
     * (marked {@link Hooks1165.EffectVisible} and so on). NeoForge asks the effect's client extensions; a hidden text means the extension drew it
     * (nothing), so the inventory leaves the name and time out.
     */
    private static void registerEffectHooks(RegisterClientExtensionsEvent e) {
        for (net.minecraft.world.effect.MobEffect effect : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT) {
            if (!(effect instanceof Hooks1165.EffectVisible || effect instanceof Hooks1165.EffectHudVisible || effect instanceof Hooks1165.EffectText)) continue;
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
                        return effect instanceof Hooks1165.EffectText own && !guarded(() -> own.shouldRenderInvText(instance), effect, "shouldRenderInvText", true);
                    }
                }, effect);
            } catch (RuntimeException ex) {
                LOG.warn("Could not register the client extensions of {}: {}", effect, ex.toString());
            }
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
        java.util.Map<Item, java.lang.reflect.Method> out = new java.util.LinkedHashMap<>();
        for (Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            if (!"1.16.5".equals(org.kylepitcock.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(id.getNamespace()))) continue;
            try {
                java.lang.reflect.Method m = item.getClass().getMethod("getArmorModel", net.minecraft.world.entity.LivingEntity.class,
                        net.minecraft.world.item.ItemStack.class, net.minecraft.world.entity.EquipmentSlot.class, net.minecraft.client.model.HumanoidModel.class);
                String owner = m.getDeclaringClass().getName();
                if (owner.startsWith("net.minecraft.") || owner.startsWith("net.neoforged.") || owner.startsWith("org.kylepitcock.") || owner.startsWith("legacyconnector.")) continue;
                m.setAccessible(true);
                out.put(item, m);
            } catch (NoSuchMethodException | RuntimeException | LinkageError ignored) {
                // no armor model of its own
            }
        }
        return out;
    }

    private static BlockEntityWithoutLevelRenderer make(Supplier<Callable<?>> ister) {
        try {
            return (BlockEntityWithoutLevelRenderer) ister.get().call();
        } catch (Exception ex) {
            LOG.warn("A legacy item renderer could not be made: {}", ex.toString());
            return null;
        }
    }

    /** Forge 36 {@code Item.getItemStackTileEntityRenderer()}: the item's renderer (the vanilla one when it has none of its own). */
    public static BlockEntityWithoutLevelRenderer getItemStackTileEntityRenderer(Item item) {
        return IClientItemExtensions.of(item).getCustomRenderer();
    }
}
