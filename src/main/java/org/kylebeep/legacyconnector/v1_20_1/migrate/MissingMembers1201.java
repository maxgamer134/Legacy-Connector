package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StemBlock;

/**
 * Minecraft 1.20.1 methods that 1.21.1 removed or reshaped, for translated mods' calls ({@code mc-calls.tsv}): each does what the 1.20.1 method did,
 * through the 1.21.1 API (bundle contents are a data component, spawn placement checks moved to the placement type).
 */
public final class MissingMembers1201 {
    private MissingMembers1201() {
    }

    private static BundleContents contents(ItemStack bundle) {
        BundleContents c = bundle.get(DataComponents.BUNDLE_CONTENTS);
        return c == null ? BundleContents.EMPTY : c;
    }

    /** 1.20.1 {@code BundleItem.add(bundle, stack)}: puts what fits into the bundle and answers that count (the caller shrinks its stack by it). */
    public static int bundleAdd(ItemStack bundle, ItemStack stack) {
        if (bundle.isEmpty() || stack.isEmpty() || !stack.getItem().canFitInsideContainerItems()) return 0;
        BundleContents.Mutable mutable = new BundleContents.Mutable(contents(bundle));
        int added = mutable.tryInsert(stack.copy());
        if (added > 0) bundle.set(DataComponents.BUNDLE_CONTENTS, mutable.toImmutable());
        return added;
    }

    /** 1.20.1 {@code BundleItem.removeOne(bundle)}: takes the stack put in last out of the bundle. */
    public static Optional<ItemStack> bundleRemoveOne(ItemStack bundle) {
        BundleContents.Mutable mutable = new BundleContents.Mutable(contents(bundle));
        ItemStack removed = mutable.removeOne();
        if (removed == null) return Optional.empty();
        bundle.set(DataComponents.BUNDLE_CONTENTS, mutable.toImmutable());
        return Optional.of(removed);
    }

    /** 1.20.1 {@code BundleItem.getContents(bundle)}: copies of the stacks in the bundle. */
    public static Stream<ItemStack> bundleContents(ItemStack bundle) {
        return contents(bundle).itemCopyStream();
    }

    /** Forge 1.20.1 {@code NaturalSpawner.canSpawnAtBody}: the placement type's own position check (1.21.1 asks the type). */
    public static boolean canSpawnAtBody(SpawnPlacementType type, LevelReader level, BlockPos pos, EntityType<?> entityType) {
        return type.isSpawnPositionOk(level, pos, entityType);
    }

    /** 1.20.1 {@code StemBlock.getFruit()}: the block the stem grows (1.21.1 keeps its registry key). */
    public static Block stemFruit(StemBlock stem) {
        return BuiltInRegistries.BLOCK.getValue(stem.fruit);
    }

    /** 1.20.1 {@code ReloadableServerResources.updateRegistryTags(access)}: 1.21.1 updates the resources' own full registries. */
    public static void updateRegistryTags(net.minecraft.server.ReloadableServerResources resources, net.minecraft.core.RegistryAccess access) {
        resources.updateRegistryTags();
    }

    /**
     * 1.20.1 {@code ReloadableServerResources.loadResources(manager, access, features, commands, level, background, game)}: 1.21.1 takes the layered
     * registry access, from which it loads the reloadable (loot) layer itself. The access the caller loaded against is every layer below the reloadable
     * one, so it becomes the static layer and the layers above stay empty.
     */
    public static java.util.concurrent.CompletableFuture<net.minecraft.server.ReloadableServerResources> loadResources(
            net.minecraft.server.packs.resources.ResourceManager manager, net.minecraft.core.RegistryAccess.Frozen access,
            net.minecraft.world.flag.FeatureFlagSet features, net.minecraft.commands.Commands.CommandSelection commands, int functionLevel,
            java.util.concurrent.Executor background, java.util.concurrent.Executor game) {
        return net.minecraft.server.ReloadableServerResources.loadResources(manager, layeredOf(access), features, commands, functionLevel, background, game);
    }

    /** A layered registry access whose static layer is {@code access} (the layers above it empty). */
    static net.minecraft.core.LayeredRegistryAccess<net.minecraft.server.RegistryLayer> layeredOf(net.minecraft.core.RegistryAccess.Frozen access) {
        return new net.minecraft.core.LayeredRegistryAccess<>(java.util.List.of(net.minecraft.server.RegistryLayer.values()))
                .replaceFrom(net.minecraft.server.RegistryLayer.STATIC, access);
    }

    /**
     * 1.20.1's {@code Entity.findDimensionEntryPoint(destination)}: where the entity would arrive in {@code destination}, or null. 1.21.1 asks the
     * portal block the entity entered ({@code Portal.getPortalDestination}, which also finds or builds the exit portal, as 1.20.1 did); the entry
     * is the entity's {@code portalEntrancePos} (a mod's probe entity sets it at the portal before asking). Null when there is no portal there or it
     * leads elsewhere.
     */
    public static LegacyPortalInfo findDimensionEntryPoint(Object receiver, net.minecraft.server.level.ServerLevel destination) {
        net.minecraft.world.entity.Entity entity = (net.minecraft.world.entity.Entity) receiver;
        // an override's super call while the layer asks it whether the entity may go (LegacyEntryPointSource): the portal decides the arrival
        if (LegacyEntryPointSource.ASKING.get() == entity) return LegacyEntryPointSource.DEFAULT;
        if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel here)) return null;
        net.minecraft.core.BlockPos pos = Round6Compat.portalEntrancePos(entity);
        if (pos == null || !(here.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.Portal portal)) return null;
        net.minecraft.world.level.portal.TeleportTransition t = portal.getPortalDestination(here, entity, pos);
        if (t == null || t.newLevel() != destination) return null;
        return new LegacyPortalInfo(t.pos(), t.speed(), t.yRot(), t.xRot());
    }

    private static final java.util.Map<Class<?>, java.util.Optional<java.lang.invoke.MethodHandle>> LEGACY_GET_BOAT = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean legacyBoatFailed;

    /**
     * A boat item's override of 1.20.1's {@code getBoat(level, hit)} (1.21.1's {@code use} calls {@code getBoat(level, hit, stack, player)}, which a
     * 1.20.1 subclass never overrides): the boat it builds, with the stack's entity config applied as 1.21.1's method does; null when the item's class
     * keeps vanilla's (the caller builds the vanilla boat).
     */
    public static net.minecraft.world.entity.vehicle.boat.Boat legacyBoat(net.minecraft.world.item.BoatItem item, net.minecraft.world.level.Level level,
            net.minecraft.world.phys.HitResult hit, net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player) {
        java.lang.invoke.MethodHandle m = LEGACY_GET_BOAT.computeIfAbsent(item.getClass(), MissingMembers1201::legacyGetBoat).orElse(null);
        if (m == null) return null;
        net.minecraft.world.entity.vehicle.boat.Boat boat;
        try {
            boat = (net.minecraft.world.entity.vehicle.boat.Boat) m.invoke(item, level, hit);
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Throwable e) {
            if (!legacyBoatFailed) org.slf4j.LoggerFactory.getLogger("LegacyConnector").warn("1.20.1 BoatItem.getBoat override of {} failed (reported once): {}",
                    item.getClass().getName(), e.toString());
            legacyBoatFailed = true;
            return null;
        }
        if (boat != null && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            net.minecraft.world.entity.EntityType.<net.minecraft.world.entity.vehicle.boat.Boat>createDefaultStackConfig(serverLevel, stack, player).accept(boat);
        }
        return boat;
    }

    private static java.util.Optional<java.lang.invoke.MethodHandle> legacyGetBoat(Class<?> type) {
        return java.util.Optional.ofNullable(OwnMethods1201.nearest(type, c -> c != net.minecraft.world.item.BoatItem.class, "getBoat",
                net.minecraft.world.entity.vehicle.boat.Boat.class, net.minecraft.world.level.Level.class, net.minecraft.world.phys.HitResult.class))
                .map(OwnMethods1201.Own::handle);
    }

    private static volatile java.lang.reflect.Method chunkTracking;
    private static volatile boolean chunkTrackingFailed;

    /**
     * A call of 1.20.1's {@code ChunkMap.updateChunkTracking(player, chunk, packetCache, wasLoaded, load)} (a camera mod's shadow of it sends or drops
     * the chunks around a camera): the method the layer puts back ({@code E} row), with the injections into it; when it is absent, the chunk is sent
     * or dropped as it does.
     */
    public static void updateChunkTracking(net.minecraft.server.level.ChunkMap map, net.minecraft.server.level.ServerPlayer player,
            net.minecraft.world.level.ChunkPos pos, org.apache.commons.lang3.mutable.MutableObject<?> packetCache, boolean wasLoaded, boolean load) {
        java.lang.reflect.Method m = chunkTracking;
        if (m == null && !chunkTrackingFailed) {
            try {
                m = net.minecraft.server.level.ChunkMap.class.getDeclaredMethod("updateChunkTracking", net.minecraft.server.level.ServerPlayer.class,
                        net.minecraft.world.level.ChunkPos.class, org.apache.commons.lang3.mutable.MutableObject.class, boolean.class, boolean.class);
                m.setAccessible(true);
                chunkTracking = m;
            } catch (ReflectiveOperationException | RuntimeException e) {
                chunkTrackingFailed = true;
            }
        }
        if (m != null) {
            try {
                m.invoke(map, player, pos, packetCache, wasLoaded, load);
                return;
            } catch (java.lang.reflect.InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException r) throw r;
                if (e.getCause() instanceof Error r) throw r;
                throw new IllegalStateException(e.getCause());
            } catch (ReflectiveOperationException e) {
                chunkTrackingFailed = true;
            }
        }
        if (load && !wasLoaded) {
            net.minecraft.world.level.chunk.LevelChunk chunk = player.level().getChunkSource().getChunkNow(pos.x(), pos.z());
            if (chunk != null) player.connection.chunkSender.markChunkPendingToSend(chunk);
        } else if (!load && wasLoaded) {
            player.connection.chunkSender.dropChunk(player, pos);
        }
    }

    /** 1.20.1 {@code HolderLookup.filterElements(predicate)}: 1.21.1 offers it on registry lookups, which every lookup a mod is handed is. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.core.HolderLookup filterElements(net.minecraft.core.HolderLookup lookup, java.util.function.Predicate predicate) {
        return ((net.minecraft.core.HolderLookup.RegistryLookup) lookup).filterElements(predicate);
    }

    /** 1.20.1 {@code EntityEquipmentPredicate.Builder.mainhand(ItemPredicate)}: 1.21.1 takes a predicate builder; the built predicate is stored as is. */
    public static net.minecraft.advancements.criterion.EntityEquipmentPredicate.Builder equipmentMainhand(
            net.minecraft.advancements.criterion.EntityEquipmentPredicate.Builder builder, net.minecraft.advancements.criterion.ItemPredicate predicate) {
        builder.mainhand = java.util.Optional.ofNullable(predicate);
        return builder;
    }

    /** 1.20.1 {@code MobEffectsPredicate.and(effect)}: a copy that also asks for the effect, at any amplifier and duration. */
    public static net.minecraft.advancements.criterion.MobEffectsPredicate effectsAnd(net.minecraft.advancements.criterion.MobEffectsPredicate predicate,
            net.minecraft.world.effect.MobEffect effect) {
        java.util.Map<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>, net.minecraft.advancements.criterion.MobEffectsPredicate.MobEffectInstancePredicate> map =
                new java.util.LinkedHashMap<>(predicate.effectMap());
        map.put(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect), new net.minecraft.advancements.criterion.MobEffectsPredicate.MobEffectInstancePredicate());
        return new net.minecraft.advancements.criterion.MobEffectsPredicate(map);
    }
}
