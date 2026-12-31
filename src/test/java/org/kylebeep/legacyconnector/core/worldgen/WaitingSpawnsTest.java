package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.perf.LegacySlot;
import org.kylebeep.legacyconnector.v1_12_2.entity.EntityHost1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.entity.LegacyEntityHost;

/** What a mod asks its world for two chunks off the chunk that is generated: that one may be finished, and its stand-in keeps nothing. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class WaitingSpawnsTest {
    /** Entities of classes the mod registered nowhere. */
    public static class Unregistered1710 extends legacyconnector.v1_7_10.net.minecraft.entity.Entity {
        public Unregistered1710(legacyconnector.v1_7_10.net.minecraft.world.World world) {
            super(world);
        }

        @Override public void entityInit() {}
        @Override public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {}
        @Override public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {}
    }

    public static class Unregistered1122 extends legacyconnector.v1_12_2.net.minecraft.entity.Entity {
        public Unregistered1122(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            super(world);
        }

        @Override public void entityInit() {}
        @Override public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {}
        @Override public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {}
    }

    /** With the field a mixin gives every entity in the game. */
    private static class Host1710 extends LegacyEntityHost implements LegacySlot {
        private Object view;

        @SuppressWarnings({"unchecked", "rawtypes"})
        Host1710(EntityType<?> type, net.minecraft.world.level.Level level, Unregistered1710 legacy) {
            super((EntityType) type, level, legacy);
        }

        @Override public Object legacyconnector$slot1710() { return view; }
        @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
    }

    private static class Item1710 extends net.minecraft.world.entity.item.ItemEntity implements LegacySlot {
        private Object view;

        Item1710(net.minecraft.world.level.Level level) {
            super(level, 40.5, 70, 5.5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
        }

        @Override public Object legacyconnector$slot1710() { return view; }
        @Override public void legacyconnector$setSlot1710(Object value) { view = value; }
    }

    private final Map<Map<Object, Object>, Map<Object, Object>> before = new HashMap<>();
    private BlocksLevel level;
    private GenRegionForTests region;
    private EntityType<?> type1710;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @SuppressWarnings("unchecked")
    private void fallback(Class<?> hosts, Object kind, EntityType<?> type) throws ReflectiveOperationException {
        var field = hosts.getDeclaredField("FALLBACK");
        field.setAccessible(true);
        var types = (Map<Object, Object>) field.get(null);
        before.put(types, new HashMap<>(types));
        types.put(kind, type);
    }

    @BeforeEach
    @SuppressWarnings({"unchecked", "rawtypes"})
    void aStep() throws Exception {
        if (BuiltInRegistries.ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        // as registerFallbacks builds them
        type1710 = EntityType.Builder.<LegacyEntityHost>of((t, l) -> new LegacyEntityHost((EntityType) t, l, null), MobCategory.MISC).noSave().build("test");
        fallback(Hosts1122.class, Hosts1122.Kind.ENTITY, EntityType.Builder.<EntityHost1122>of((t, l) -> new EntityHost1122((EntityType) t, l, null), MobCategory.MISC).noSave().build("test"));
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.END);
        Allocated.set(level.getServer(), MinecraftServer.class, "serverThread", null); // the test's thread is one that generates
        region = GenRegionForTests.readable();
        Allocated.set(region, GenRegionForTests.class, "level", level);
        Allocated.set(region, WorldGenRegion.class, "level", level);
    }

    @AfterEach
    void theTypesAgain() {
        before.forEach((types, old) -> {
            types.clear();
            types.putAll(old);
        });
    }

    /** What the server does between two ticks. */
    private void serverWorks() throws ReflectiveOperationException {
        var queue = BlockableEventLoop.class.getDeclaredField("pendingRunnables");
        queue.setAccessible(true);
        for (Runnable task; (task = (Runnable) ((java.util.Queue<?>) queue.get(level.getServer())).poll()) != null; ) task.run();
    }

    private void joinsTheLevel(BlockPos at, net.minecraft.world.entity.Entity modern) throws ReflectiveOperationException {
        assertFalse(modern.getType().canSerialize());
        assertTrue(region.entities.isEmpty(), "the chunk's stand-in would drop it");
        assertFalse(DeferredGenWrites.entityWaits(level, at), "nothing of it can be saved");
        serverWorks();
        assertEquals(1, level.added.size());
        assertSame(modern, level.added.getFirst());
    }

    @Test
    void anUnregisteredEntityOf1710JoinsTheLevel() throws Exception {
        var world = new legacyconnector.v1_7_10.net.minecraft.world.World(region) {};
        var entity = new Unregistered1710(world);
        EntityBridge.bind(entity, new Host1710(type1710, level, entity));
        entity.setPosition(40.5, 70, 5.5);
        assertTrue(world.spawnEntityInWorld(entity));
        joinsTheLevel(new BlockPos(40, 70, 5), entity.mcc$entity);
    }

    @Test
    void anUnregisteredEntityOf1122JoinsTheLevel() throws Exception {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(region) {};
        var entity = new Unregistered1122(world);
        entity.setPosition(40.5, 70, 5.5);
        assertTrue(world.spawnEntity(entity));
        assertSame(region, entity.mcc$region());
        joinsTheLevel(new BlockPos(40, 70, 5), entity.mcc$modern());
        assertNull(entity.mcc$region(), "it is in the level now, not in the step it was made in");
    }

    /** What it rides can be saved, the rider cannot. */
    @Test
    void aRiderOfAnUnregisteredClassKeepsItsPlace() throws Exception {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(region) {};
        var rider = new Unregistered1122(world);
        rider.setPosition(40.5, 70, 5.5);
        var cart = EntityType.MINECART.create(level);
        cart.setPos(40.5, 70, 5.5);
        assertTrue(rider.mcc$modern().startRiding(cart, true));
        assertTrue(DeferredGenWrites.entity(region, cart));
        assertFalse(DeferredGenWrites.entityWaits(level, new BlockPos(40, 70, 5)), "saved, it would come back without its rider");
        serverWorks();
        assertSame(cart, level.added.getFirst());
        assertSame(cart, rider.mcc$modern().getVehicle());
        assertNull(rider.mcc$region());
    }

    @Test
    void oneOfAStepThatIsUndoneDoesNot() throws Exception {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(region) {};
        var entity = new Unregistered1122(world);
        entity.setPosition(40.5, 70, 5.5);
        DeferredGenWrites.dropped(() -> assertTrue(world.spawnEntity(entity)));
        serverWorks();
        assertTrue(level.added.isEmpty());
    }

    @Test
    void anItemOf1710WaitsForItsChunk() {
        var world = new legacyconnector.v1_7_10.net.minecraft.world.World(region) {};
        assertTrue(world.spawnEntityInWorld(new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem(new Item1710(level))));
        assertTrue(region.entities.isEmpty());
        assertTrue(DeferredGenWrites.entityWaits(level, new BlockPos(40, 70, 5)));
    }

    @Test
    void anItemOf1122WaitsForItsChunk() {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(region) {};
        assertTrue(world.spawnEntity(new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem(world, 40.5, 70, 5.5,
                new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.DIAMOND, 1))));
        assertTrue(region.entities.isEmpty());
        assertTrue(DeferredGenWrites.entityWaits(level, new BlockPos(40, 70, 5)));
    }

    @Test
    void bothTickMethodsOf1122Wait() {
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(region) {};
        var stone = legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE;
        world.scheduleUpdate(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(40, 70, 5), stone, 5);
        world.scheduleBlockUpdate(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(41, 70, 5), stone, 5, 0);
        world.scheduleUpdate(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(5, 70, 5), stone, 5);
        assertTrue(DeferredGenWrites.tickWaits(level, new BlockPos(40, 70, 5)));
        assertTrue(DeferredGenWrites.tickWaits(level, new BlockPos(41, 70, 5)));
        assertFalse(DeferredGenWrites.tickWaits(level, new BlockPos(5, 70, 5)));
        assertEquals(1, region.ticks.size(), "one in the step's own chunk is asked for there");
    }
}
