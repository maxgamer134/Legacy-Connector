package org.kylebeep.legacyconnector.v1_20_1.migrate;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.item.ItemStack;

/**
 * Entity data a 1.20.1 mod added to a <b>vanilla</b> entity class with a mixin ({@code SynchedEntityData.defineId(Entity.class, ...)} in a static field and the
 * {@code define} call at the end of {@code Entity.<init>}). In 1.21.1 the data is collected by a builder before the entity exists, and {@code build()} refuses
 * ids that nobody defined. The ids reserved here are recorded, and {@code build()} (see {@code SynchedEntityDataBuilderMixin}) defines the missing ones with the
 * default of their serializer; the mod's later {@code define} call then sets the value it wanted.
 */
public final class LegacyEntityData {
    private record Reserved(Class<?> owner, EntityDataAccessor<?> accessor) {}

    /** Every accessor made by {@code SynchedEntityData.defineId}, whoever called it (the mixin {@code SynchedEntityDataDefineIdMixin}); only holes are ever filled. */
    public static void record(Class<?> owner, EntityDataAccessor<?> accessor) {
        RESERVED.add(new Reserved(owner, accessor));
    }

    private static final boolean DIAG = Flags.ENTITY_DATA_DIAG.on();
    private static final List<Reserved> RESERVED = new CopyOnWriteArrayList<>();

    private LegacyEntityData() {}

    /** {@code SynchedEntityData.defineId}: the real call, recorded when the class is a Minecraft one. */
    public static <T> EntityDataAccessor<T> defineId(Class<? extends net.minecraft.network.syncher.SyncedDataHolder> owner, EntityDataSerializer<T> serializer) {
        EntityDataAccessor<T> accessor = SynchedEntityData.defineId(owner, serializer);   // the mixin below records it too
        if (Flags.ENTITY_DATA_DIAG.on()) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/EntityData").info("defineId {} -> id {} by {}", owner.getSimpleName(), accessor.id(),
                    java.util.Arrays.stream(new Throwable().getStackTrace()).skip(1).limit(2).map(StackTraceElement::toString).toList());
        }
        return accessor;
    }

    /**
     * Called at the start of {@code Builder.build()}: defines the recorded ids of vanilla classes the builder's entity belongs to and that nobody defined.
     * {@code ownCount} is the entity class's own id count: ids past it come from an array grown for a legacy id, and the builder mixin gives the ones
     * nobody defined a placeholder, so only a hole below it (which {@code build()} refuses) is reported.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void fillHoles(Object entity, Object[] itemsById, SynchedEntityData.Builder builder, int ownCount) {
        if (RESERVED.isEmpty() || entity == null) return;
        if (DIAG && entity != null) org.slf4j.LoggerFactory.getLogger("LegacyConnector/EntityData").info("build {} ids {} on {}", entity.getClass().getName(), itemsById.length, Thread.currentThread().getName());
        // every entity made comes by here, and nearly all have every id: only an empty slot is anything to look for
        boolean holes = false;
        for (Object item : itemsById) {
            if (item == null) {
                holes = true;
                break;
            }
        }
        if (!holes) return;
        for (Reserved r : RESERVED) {
            int id = r.accessor().id();
            if (id < 0 || id >= itemsById.length || itemsById[id] != null || !r.owner().isInstance(entity)) continue;
            Object value = defaultOf(r.accessor().serializer());
            if (value == null) {
                // a mod's own serializer (a fluid stack) has no default here. 1.20.1 kept entity data in a map, so a class that never defined an id its
                // ancestor reserved simply had no entry; the id gets the fixed placeholder the grown range gets, never set, never sent
                builder.define(new EntityDataAccessor<>(id, EntityDataSerializers.BYTE), (byte) 0);
                continue;
            }
            builder.define((EntityDataAccessor) r.accessor(), value);
        }
        for (int i = 0; i < Math.min(ownCount, itemsById.length); i++) {
            if (itemsById[i] == null && REPORTED.add(entity.getClass().getName() + "#" + i)) {
                StringBuilder known = new StringBuilder();
                for (Reserved r : RESERVED) known.append(r.owner().getSimpleName()).append('#').append(r.accessor().id()).append(' ');
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/EntityData").warn("{} has no data for id {} (legacy accessors recorded: {}); the id was reserved by code that did not define it, or its serializer has no default", entity.getClass().getName(), i, known);
            }
        }
    }

    private static final java.util.Set<String> REPORTED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * {@code define} on an entity that already exists, for an id its data does not hold: 1.16's {@code EntityDataManager.define} added the entry at any
     * time, and mods defined their data on vanilla entities in an {@code EntityConstructing} handler whose class reserves the ids in its static
     * initializer, so the first entity is built before the ids exist (Pixelmon 9's player data). The entity's data grows by the entry, with the value as
     * its default; true when it was added here, false when the id is already there (the caller sets it).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean defineLate(SynchedEntityData data, EntityDataAccessor<?> accessor, Object value) {
        int id = accessor.id();
        if (id < 0 || value == null) return false;
        synchronized (data) {
            SynchedEntityData.DataItem<?>[] items = data.itemsById;
            if (id < items.length && items[id] != null) return false;
            SynchedEntityData.DataItem<?>[] grown = id < items.length ? items : java.util.Arrays.copyOf(items, id + 1);
            grown[id] = new SynchedEntityData.DataItem(accessor, value);
            if (grown != items) ((org.kylebeep.legacyconnector.mixin.SynchedEntityDataItemsAccess) data).legacyconnector$setItemsById(grown);
        }
        if (DIAG) org.slf4j.LoggerFactory.getLogger("LegacyConnector/EntityData").info("defined id {} late", id);
        return true;
    }

    private static Object defaultOf(EntityDataSerializer<?> s) {
        if (s == EntityDataSerializers.BYTE) return (byte) 0;
        if (s == EntityDataSerializers.INT) return 0;
        if (s == EntityDataSerializers.LONG) return 0L;
        if (s == EntityDataSerializers.FLOAT) return 0.0F;
        if (s == EntityDataSerializers.STRING) return "";
        if (s == EntityDataSerializers.BOOLEAN) return false;
        if (s == EntityDataSerializers.COMPONENT) return Component.empty();
        if (s == EntityDataSerializers.OPTIONAL_COMPONENT || s == EntityDataSerializers.OPTIONAL_UUID || s == EntityDataSerializers.OPTIONAL_BLOCK_POS
                || s == EntityDataSerializers.OPTIONAL_BLOCK_STATE || s == EntityDataSerializers.OPTIONAL_UNSIGNED_INT
                || s == EntityDataSerializers.OPTIONAL_GLOBAL_POS) return Optional.empty();
        if (s == EntityDataSerializers.PARTICLES) return java.util.List.of();
        if (s == EntityDataSerializers.VILLAGER_DATA) return new net.minecraft.world.entity.npc.villager.VillagerData(
                net.minecraft.world.entity.npc.villager.VillagerType.PLAINS, net.minecraft.world.entity.npc.villager.VillagerProfession.NONE, 1);
        if (s == EntityDataSerializers.SNIFFER_STATE) return net.minecraft.world.entity.animal.sniffer.Sniffer.State.IDLING;
        if (s == EntityDataSerializers.ARMADILLO_STATE) return net.minecraft.world.entity.animal.armadillo.Armadillo.ArmadilloState.IDLE;
        if (s == EntityDataSerializers.ITEM_STACK) return ItemStack.EMPTY;
        if (s == EntityDataSerializers.BLOCK_POS) return BlockPos.ZERO;
        if (s == EntityDataSerializers.BLOCK_STATE) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        if (s == EntityDataSerializers.ROTATIONS) return new net.minecraft.core.Rotations(0, 0, 0);
        if (s == EntityDataSerializers.DIRECTION) return net.minecraft.core.Direction.DOWN;
        if (s == EntityDataSerializers.VECTOR3) return new org.joml.Vector3f();
        if (s == EntityDataSerializers.QUATERNION) return new org.joml.Quaternionf();
        if (s == EntityDataSerializers.POSE) return net.minecraft.world.entity.Pose.STANDING;
        if (s == EntityDataSerializers.COMPOUND_TAG) return new net.minecraft.nbt.CompoundTag();
        return null;
    }
}
