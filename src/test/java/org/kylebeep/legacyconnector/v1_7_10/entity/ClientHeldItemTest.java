package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import modtest.v1_7_10.TierMob;
import net.minecraft.core.NonNullList;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The client half of a legacy mob's held item (#542): the entity data and the equipment the server sends are applied to a client-side host the way
 * the client's packet handlers do ({@code assignValues}, {@code setItemSlot}), the mob ticks, and both getters are asked.
 * The host is built without a world (no constructor runs), so this covers the data path, not rendering.
 */
class ClientHeldItemTest {
    private static sun.misc.Unsafe unsafe;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        unsafe = (sun.misc.Unsafe) f.get(null);
    }

    /** A mob without its own held item shows what the equipment packet brought. */
    @Test
    void equipmentPacketReachesAnOrdinaryMob() throws Exception {
        LegacyMobHost client = clientHost(new PlainMob());
        client.setItemSlot(EquipmentSlot.MAINHAND, sword().mcc$modern());
        assertSword(client);
    }

    /** A mob that follows its watched value every tick shows the new item without being tracked again. */
    @Test
    void watchedValueReachesATrackedMob() throws Exception {
        TierMob server = new TierMob(false, false, sword());
        LegacyMobHost client = clientHost(new TierMob(true, false, sword()));
        receive(client, server);
        assertEmptyHanded(client);

        server.setFlavour(1);
        receive(client, server);
        assertSword(client);
    }

    /**
     * A mob that reloads itself once per client copy keeps its old item although the value and the equipment arrived, as on 1.7.10 (the equipment packet
     * filled the equipment array, which its getHeldItem does not read); a new copy, made when it is tracked again, has the item.
     */
    @Test
    void aMobThatReloadsOncePerCopyChangesOnlyWhenTrackedAgain() throws Exception {
        TierMob server = new TierMob(false, true, sword());
        LegacyMobHost client = clientHost(new TierMob(true, true, sword()));
        receive(client, server);
        assertEmptyHanded(client);

        server.setFlavour(1);
        receive(client, server);
        client.setItemSlot(EquipmentSlot.MAINHAND, sword().mcc$modern());
        client.mcc$legacy().onUpdate();
        assertEquals(1, client.mcc$legacy().getDataWatcher().getWatchableObjectInt(28));
        assertEmptyHanded(client);

        LegacyMobHost again = clientHost(new TierMob(true, true, sword()));
        receive(again, server);
        assertSword(again);
    }

    private static final class PlainMob extends EntityLiving {
        PlainMob() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }
    }

    /**
     * A legacy view of a wooden sword, already known to {@code ItemStack.mcc$wrap}: looking up the legacy item of a modern one needs the mixins,
     * which do not run in unit tests.
     */
    private static legacyconnector.v1_7_10.net.minecraft.item.ItemStack sword() throws Exception {
        var type = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class;
        var modern = new ItemStack(Items.WOODEN_SWORD);
        var make = type.getDeclaredConstructor(ItemStack.class, legacyconnector.v1_7_10.net.minecraft.item.Item.class);
        make.setAccessible(true);
        var view = make.newInstance(modern, null);
        var recent = type.getDeclaredField("RECENT");
        recent.setAccessible(true);
        Object[] table = (Object[]) ((ThreadLocal<?>) recent.get(null)).get();
        int at = (System.identityHashCode(modern) & (table.length / 2 - 1)) * 2;
        table[at] = modern;
        table[at + 1] = view;
        return view;
    }

    private static void assertSword(LegacyMobHost client) {
        var held = ((EntityLiving) client.mcc$legacy()).getHeldItem();
        assertNotNull(held);
        assertTrue(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(held).is(Items.WOODEN_SWORD));
        assertTrue(client.getMainHandItem().is(Items.WOODEN_SWORD));
    }

    private static void assertEmptyHanded(LegacyMobHost client) {
        assertNull(((EntityLiving) client.mcc$legacy()).getHeldItem());
        assertTrue(client.getMainHandItem().isEmpty());
    }

    /** The entity data packet (the watcher's compound), then one tick of the mob. */
    private static void receive(LegacyMobHost client, TierMob server) {
        client.getEntityData().assignValues(List.of(SynchedEntityData.DataValue.create(LegacyMobHost.WATCHER, server.getDataWatcher().mcc$toTag())));
        client.mcc$legacy().onUpdate();
    }

    private static LegacyMobHost clientHost(EntityLiving legacy) throws Exception {
        LegacyMobHost host = (LegacyMobHost) unsafe.allocateInstance(LegacyMobHost.class);
        var level = unsafe.allocateInstance(net.minecraft.client.multiplayer.ClientLevel.class);
        unsafe.putBoolean(level, unsafe.objectFieldOffset(net.minecraft.world.level.Level.class.getDeclaredField("isClientSide")), true);
        put(host, net.minecraft.world.entity.Entity.class, "level", level);
        put(host, net.minecraft.world.entity.LivingEntity.class, "activeEffects", new java.util.HashMap<>());
        put(host, Mob.class, "handItems", NonNullList.withSize(2, ItemStack.EMPTY));
        put(host, Mob.class, "armorItems", NonNullList.withSize(4, ItemStack.EMPTY));
        put(host, LegacyMobHost.class, "legacy", legacy);

        var builder = new SynchedEntityData.Builder(host);
        // what Entity's constructor defines before it asks defineSynchedData
        define(builder, "DATA_SHARED_FLAGS_ID", (byte) 0);
        define(builder, "DATA_AIR_SUPPLY_ID", 300);
        define(builder, "DATA_CUSTOM_NAME_VISIBLE", false);
        define(builder, "DATA_CUSTOM_NAME", java.util.Optional.empty());
        define(builder, "DATA_SILENT", false);
        define(builder, "DATA_NO_GRAVITY", false);
        define(builder, "DATA_POSE", net.minecraft.world.entity.Pose.STANDING);
        define(builder, "DATA_TICKS_FROZEN", 0);
        host.defineSynchedData(builder);
        put(host, net.minecraft.world.entity.Entity.class, "entityData", builder.build());
        legacy.mcc$entity = host;
        return host;
    }

    @SuppressWarnings("unchecked")
    private static <T> void define(SynchedEntityData.Builder builder, String field, T value) throws Exception {
        var f = net.minecraft.world.entity.Entity.class.getDeclaredField(field);
        f.setAccessible(true);
        builder.define((EntityDataAccessor<T>) f.get(null), value);
    }

    private static void put(Object target, Class<?> owner, String field, Object value) throws Exception {
        unsafe.putObject(target, unsafe.objectFieldOffset(owner.getDeclaredField(field)), value);
    }
}
