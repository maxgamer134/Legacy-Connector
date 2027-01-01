package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.core.worldgen.RegionRef;

/** A world view an old mod keeps in a static field must not keep the levels of a server that has stopped. */
class StoppedServerViewsTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** The game's levels with the field the layer mixes into them; never constructed. */
    private static class Server extends ServerLevel implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object slot;

        Server() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return slot;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            slot = value;
        }
    }

    private static class Client extends net.minecraft.client.multiplayer.ClientLevel implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object slot;

        Client() {
            super(null, null, null, null, 0, 0, null, null, false, 0);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return slot;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            slot = value;
        }
    }

    private static ServerLevel level(MinecraftServer server) throws ReflectiveOperationException {
        ServerLevel level = Allocated.of(Server.class);
        Allocated.set(level, ServerLevel.class, "server", server);
        Allocated.set(level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.NETHER);
        return level;
    }

    private static boolean collected(WeakReference<?> ref) throws InterruptedException {
        for (int i = 0; i < 50 && ref.get() != null; i++) {
            System.gc();
            Thread.sleep(20);
        }
        return ref.get() == null;
    }

    private static void letsGo(Function<LevelAccessor, StoppedServerViews.View> wrap) throws Exception {
        var server = Allocated.of(DedicatedServer.class);
        var other = Allocated.of(DedicatedServer.class);
        ServerLevel level = level(server);
        var ref = new WeakReference<>(level);
        StoppedServerViews.View view = wrap.apply(level);
        assertSame(level, view.mcc$standsOn());
        StoppedServerViews.letGo(other);
        assertSame(level, view.mcc$standsOn(), "another server stopped");
        StoppedServerViews.letGo(server);
        level = null;
        assertTrue(collected(ref), "the view a mod kept holds the level of the stopped server");
        assertNull(view.mcc$standsOn());
    }

    @Test
    void aKeptWorldOfOneSevenTenLetsItsLevelGo() throws Exception {
        letsGo(level -> new legacyconnector.v1_7_10.net.minecraft.world.World(level) {});
    }

    @Test
    void aKeptWorldOfOneTwelveTwoLetsItsLevelGo() throws Exception {
        letsGo(level -> new legacyconnector.v1_12_2.net.minecraft.world.World(level) {});
    }

    private static final List<Function<LevelAccessor, StoppedServerViews.View>> SHIMS = List.of(
            access -> new legacyconnector.v1_7_10.net.minecraft.world.World(access) {},
            access -> new legacyconnector.v1_12_2.net.minecraft.world.World(access) {});

    private static WorldGenRegion region(ServerLevel level) throws ReflectiveOperationException {
        var region = Allocated.of(WorldGenRegion.class);
        Allocated.set(region, WorldGenRegion.class, "level", level);
        return region;
    }

    /** Weakly held objects stay until a full collection with ZGC, so a list of all views kept every region of the last minutes with its chunks. */
    @Test
    void theViewOfARegionIsNotInTheList() throws Exception {
        for (var shim : SHIMS) {
            ServerLevel level = level(Allocated.of(DedicatedServer.class));
            WorldGenRegion region = region(level);
            StoppedServerViews.View view = shim.apply(region);
            assertFalse(StoppedServerViews.tracked(view));
            assertTrue(StoppedServerViews.tracked(shim.apply(level)), "the level's own view");
            assertNotNull(view.mcc$standsOn());
            assertFalse(StoppedServerViews.tracked(view), "used while its region is there");
            java.lang.ref.Reference.reachabilityFence(region);
        }
    }

    @Test
    void aKeptViewOfARegionLetsTheLevelGoWithItsServer() throws Exception {
        for (boolean usedLater : new boolean[] {false, true}) {
            for (var shim : SHIMS) {
                var server = Allocated.of(DedicatedServer.class);
                ServerLevel level = level(server);
                WorldGenRegion region = region(level);
                StoppedServerViews.View view = shim.apply(region);
                var land = new WeakReference<>(region);
                region = null;
                assertTrue(collected(land), "the region");
                if (usedLater) {
                    assertSame(level, access(view), "the full level answers");
                    assertTrue(StoppedServerViews.tracked(view));
                    StoppedServerViews.letGo(Allocated.of(DedicatedServer.class));
                    assertSame(level, access(view), "another server stopped");
                }
                StoppedServerViews.letGo(server);
                var ref = new WeakReference<>(level);
                level = null;
                assertTrue(collected(ref), "the level of the stopped server");
                assertNull(access(view));
            }
        }
    }

    private static LevelAccessor access(StoppedServerViews.View view) {
        return view instanceof legacyconnector.v1_12_2.net.minecraft.world.World w ? w.mcc$access()
                : ((legacyconnector.v1_7_10.net.minecraft.world.World) view).mcc$access();
    }

    @Test
    void theAccessorStaysWhileSomebodyElseHoldsTheLevel() throws Exception {
        ServerLevel level = level(Allocated.of(DedicatedServer.class));
        var ref = new RegionRef(level);
        ref.letGo();
        assertSame(level, ref.get());
        ref.letGo();
        assertSame(level, ref.get(), "twice");
    }

    // ------------------------------------------------------------------ an old mod's own objects

    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> T blockEntity(Class<T> type, net.minecraft.world.level.Level level) throws ReflectiveOperationException {
        T be = Allocated.of(type);
        Allocated.set(be, net.minecraft.world.level.block.entity.BlockEntity.class, "level", level);
        Allocated.set(be, net.minecraft.world.level.block.entity.BlockEntity.class, "worldPosition", new net.minecraft.core.BlockPos(1, 2, 3));
        return be;
    }

    private static class Tile1710 extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity {}

    private static class Tile1122 extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity {}

    /** What an old mod may keep in a static field, over a level. */
    private static List<Function<net.minecraft.world.level.Level, StoppedServerViews.Kept>> kept() {
        return List.of(level -> {
            var tile = new Tile1710();
            tile.mcc$host = made(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity.class, level);
            return tile;
        }, level -> {
            var tile = new Tile1122();
            tile.mcc$host = made(org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.class, level);
            return tile;
        }, level -> new legacyconnector.v1_7_10.net.minecraft.entity.Entity(entity(level)) {
            @Override
            public void readEntityFromNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {}

            @Override
            public void writeEntityToNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {}
        }, level -> {
            viewed(level);
            return new Entity1122(entity(level));
        }, level -> ofABlock(new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFlowerPot(), level),
                level -> ofABlock(new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityNote(), level));
    }

    /** A tile entity of a block that has no block entity any more: it has the level itself. */
    private static StoppedServerViews.Kept ofABlock(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity tile, net.minecraft.world.level.Level level) {
        try {
            Allocated.set(tile, tile.getClass(), "mcc$pos", net.minecraft.core.BlockPos.ZERO);
            Allocated.set(tile, tile.getClass(), "mcc$level", new org.kylebeep.legacyconnector.core.worldgen.RegionRef(level));
            return tile;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static class Entity1122 extends legacyconnector.v1_12_2.net.minecraft.entity.Entity {
        Entity1122(net.minecraft.world.entity.Entity modern) {
            super(modern);
        }

        @Override
        public void entityInit() {}

        @Override
        public void readEntityFromNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {}

        @Override
        public void writeEntityToNBT(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {}
    }

    /** The mod has seen this level's world before (a first view of a server's level reads its save, which these levels have not). */
    @SuppressWarnings("unchecked")
    private static void viewed(net.minecraft.world.level.Level level) {
        try {
            var views = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.class.getDeclaredField("WORLDS");
            views.setAccessible(true);
            ((Map<net.minecraft.world.level.Level, Object>) views.get(null)).put(level, new legacyconnector.v1_12_2.net.minecraft.world.World(level) {});
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> T made(Class<T> type, net.minecraft.world.level.Level level) {
        try {
            return blockEntity(type, level);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static net.minecraft.world.entity.Entity entity(net.minecraft.world.level.Level level) {
        try {
            var item = Allocated.of(net.minecraft.world.entity.item.ItemEntity.class);
            Class<?> own = net.minecraft.world.entity.Entity.class;
            Allocated.set(item, own, "level", level);
            Allocated.set(item, own, "position", new net.minecraft.world.phys.Vec3(10.5, 64, -3.25));
            Allocated.set(item, own, "deltaMovement", net.minecraft.world.phys.Vec3.ZERO);
            Allocated.set(item, own, "dimensions", net.minecraft.world.entity.EntityDimensions.scalable(0.25F, 0.5F));
            item.tickCount = 77;
            return item;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void whatAModKeepsOfAStoppedServerLetsTheLevelGo() throws Exception {
        for (var kind : kept()) {
            var server = Allocated.of(DedicatedServer.class);
            ServerLevel level = level(server);
            StoppedServerViews.Kept object = kind.apply(level);
            StoppedServerViews.letGo(Allocated.of(DedicatedServer.class));
            assertSame(level, object.mcc$keptOn(), "another server stopped");
            StoppedServerViews.letGo(server);
            var ref = new WeakReference<>(level);
            level = null;
            assertTrue(collected(ref), object.getClass() + " holds the level of the stopped server");
        }
    }

    @Test
    void whatAModKeepsOfALeftClientLevelLetsItGo() throws Exception {
        List<Function<net.minecraft.world.level.Level, Object>> all = new java.util.ArrayList<>();
        for (var kind : kept()) all.add(kind::apply);
        for (var shim : SHIMS) all.add(shim::apply);
        for (var kind : all) {
            var level = Allocated.of(Client.class);
            var side = net.minecraft.world.level.Level.class.getDeclaredField("isClientSide");
            var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafe.setAccessible(true);
            var u = (sun.misc.Unsafe) unsafe.get(null);
            u.putBoolean(level, u.objectFieldOffset(side), true);
            Object object = kind.apply(level);
            StoppedServerViews.letGoClient(on -> false);
            assertSame(level, on(object), "the level is still in use (a mod's own preview)");
            LevelAccessor left = level;
            StoppedServerViews.letGoClient(on -> on == left);
            assertNull(object instanceof StoppedServerViews.Kept k ? k.mcc$keptOn() : null);
            var ref = new WeakReference<>(level);
            assertLetGo(ref, level, object);
        }
    }

    private static void assertLetGo(WeakReference<?> ref, Object level, Object object) throws Exception {
        assertSame(level, ref.get());
        for (Class<?> c = object.getClass(); c != Object.class; c = c.getSuperclass()) {
            for (var f : c.getDeclaredFields()) {
                if (f.getType().isPrimitive() || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                assertFalse(f.get(object) == level, f + " leads to the left level");
            }
        }
    }

    private static LevelAccessor on(Object object) {
        return object instanceof StoppedServerViews.Kept k ? k.mcc$keptOn() : ((StoppedServerViews.View) object).mcc$standsOn();
    }

    /** The mod's object keeps what it said last, as an object of the original did. */
    @Test
    void aKeptEntityStaysWhereItWas() throws Exception {
        var server = Allocated.of(DedicatedServer.class);
        var level = level(server);
        var old = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) kept().get(2).apply(level);
        var newer = (legacyconnector.v1_12_2.net.minecraft.entity.Entity) kept().get(3).apply(level);
        StoppedServerViews.letGo(server);
        assertEntity(10.5, 64, -3.25, 77, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(old), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(old),
                legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(old), legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$ticksExisted(old));
        assertEntity(10.5, 64, -3.25, 77, legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posX(newer), legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posY(newer),
                legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posZ(newer), legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$ticksExisted(newer));
        assertNotNull(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(old), "its world, empty now");
        assertNotNull(legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$world(newer), "its world, empty now");
    }

    /** Item entities had their stack through the game's entity: the stack and the ages stay, the entity goes. */
    @Test
    void aKeptItemKeepsItsStackAndLetsItsLevelGo() throws Exception {
        for (int version : new int[] {7, 12}) {
            var server = Allocated.of(DedicatedServer.class);
            ServerLevel level = level(server);
            var modern = item(level);
            var seven = version == 7 ? new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem(modern) : null;
            if (version == 12) viewed(level);
            var twelve = version == 12 ? new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem(modern) : null;
            if (twelve != null) assertEquals(5, twelve.getItem().getCount()); // the view of the stack is made now
            var ref = new WeakReference<>(level);
            modern = null;
            level = null;
            if (version == 12) stacksOfTheServerStop();
            StoppedServerViews.letGo(server);
            assertTrue(collected(ref), "1." + version + " holds the level");
            if (seven != null) {
                assertEquals(5, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(seven.getEntityItem()));
                assertEquals(List.of(300, 7000), List.of(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.mcc$get$age(seven),
                        legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.mcc$get$lifespan(seven)));
            } else {
                assertEquals(5, twelve.getItem().getCount());
                assertEquals(List.of(300, 7000), List.of(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.mcc$get$age(twelve),
                        legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.mcc$get$lifespan(twelve)));
            }
        }
    }

    /** What the stopping server does with the stacks that were handed out ({@code LiveStacks1122.register}). */
    private static void stacksOfTheServerStop() throws Exception {
        var stacks = org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122.class;
        var server = stacks.getDeclaredField("SERVER");
        server.setAccessible(true);
        var release = stacks.getDeclaredMethod("release", server.getType());
        release.setAccessible(true);
        release.invoke(null, server.get(null));
        // the views kept beside the stacks where no mixin runs; in a game each is on its stack and goes with it
        var views = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.class.getDeclaredField("VIEWS");
        views.setAccessible(true);
        ((Map<?, ?>) views.get(null)).clear();
        org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.flushViews();
    }

    private static net.minecraft.world.entity.item.ItemEntity item(net.minecraft.world.level.Level level) throws Exception {
        org.kylebeep.legacyconnector.GameForTests.entities();
        var item = new net.minecraft.world.entity.item.ItemEntity(net.minecraft.world.entity.EntityType.ITEM, org.kylebeep.legacyconnector.BlocksLevel.of(Map.of()));
        item.setItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5));
        item.lifespan = 7000;
        org.kylebeep.legacyconnector.v1_12_2.entity.ItemEntityAccess1122.setAge(item, 300);
        Allocated.set(item, net.minecraft.world.entity.Entity.class, "level", level);
        return item;
    }

    private static void assertEntity(double x, double y, double z, int age, double gotX, double gotY, double gotZ, int gotAge) {
        org.junit.jupiter.api.Assertions.assertEquals(List.of(x, y, z, age), List.of(gotX, gotY, gotZ, gotAge));
    }

    /** A kept mob's task lists reached the game's goals, and those the mob with its level. */
    @Test
    void theTaskListsOfAKeptMobLetTheMobGo() throws Exception {
        var mob = Allocated.of(net.minecraft.world.entity.animal.Cow.class);
        var ref = new WeakReference<>(mob);
        var goals = new net.minecraft.world.entity.ai.goal.GoalSelector(() -> null);
        goals.addGoal(1, new net.minecraft.world.entity.ai.goal.FollowParentGoal(mob, 1.0));
        var seven = new legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAITasks();
        seven.mcc$host(mob, goals, false);
        var twelve = new legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks();
        Allocated.set(twelve, legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks.class, "mcc$goalOwner", mob);
        goals = null;
        mob = null;
        assertFalse(collected(ref), "the lists hold the mob while its world is there");
        seven.mcc$left();
        twelve.mcc$left();
        assertTrue(collected(ref));
        assertTrue(legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAITasks.mcc$get$taskEntries(twelve).isEmpty());
        java.lang.ref.Reference.reachabilityFence(seven);
    }

    @Test
    void theHungerOfAKeptPlayerStaysWithoutThePlayersFoodData() throws Exception {
        for (int version : new int[] {7, 12}) {
            var food = new net.minecraft.world.food.FoodData();
            food.setFoodLevel(11);
            food.setSaturation(3.5F);
            var ref = new WeakReference<>(food);
            var seven = version == 7 ? new legacyconnector.v1_7_10.net.minecraft.util.FoodStats(food) : null;
            var twelve = version == 12 ? legacyconnector.v1_12_2.net.minecraft.util.FoodStats.mcc$of(food) : null;
            food = null;
            if (seven != null) seven.mcc$left();
            else twelve.mcc$left();
            assertTrue(collected(ref), "1." + version);
            assertEquals(11, seven != null ? seven.getFoodLevel() : twelve.getFoodLevel());
            assertEquals(3.5F, seven != null ? seven.getSaturationLevel() : twelve.getSaturationLevel());
        }
    }

    /** The game's border is listened to by the server's player list: a kept world must not lead there. */
    @Test
    void theBorderOfAKeptWorldStaysWithoutTheServer() throws Exception {
        var server = Allocated.of(DedicatedServer.class);
        ServerLevel level = level(server);
        var border = new net.minecraft.world.level.border.WorldBorder();
        Allocated.set(level, net.minecraft.world.level.Level.class, "worldBorder", border);
        border.setCenter(12, -7);
        border.setSize(300);
        border.setWarningBlocks(9);
        var world = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        var old = world.getWorldBorder();
        assertSame(border, old.mcc$modern());
        StoppedServerViews.letGo(server);
        var ref = new WeakReference<>(border);
        Allocated.set(level, net.minecraft.world.level.Level.class, "worldBorder", null);
        border = null;
        assertTrue(collected(ref), "the kept world holds the border of the stopped server");
        assertSame(old, world.getWorldBorder());
        assertEquals(12, old.getCenterX());
        assertEquals(-7, old.getCenterZ());
        assertEquals(300, old.getDiameter());
        assertEquals(9, old.getWarningDistance());
    }

    @Test
    void theCooldownsOfAKeptPlayerStayWithoutThePlayer() throws Exception {
        var pearl = net.minecraft.world.item.Items.ENDER_PEARL;
        var own = new net.minecraft.world.item.ItemCooldowns();
        for (int i = 0; i < 5; i++) own.tick();
        own.addCooldown(pearl, 20);
        for (int i = 0; i < 5; i++) own.tick();
        var tracker = legacyconnector.v1_12_2.net.minecraft.util.CooldownTracker.mcc$of(own);
        tracker.mcc$left();
        var f = legacyconnector.v1_12_2.net.minecraft.util.CooldownTracker.class.getDeclaredField("modern");
        f.setAccessible(true);
        var last = (net.minecraft.world.item.ItemCooldowns) f.get(tracker);
        assertFalse(last == own, "the kept player's cooldowns lead to the player who left");
        assertEquals(0.75F, last.getCooldownPercent(pearl, 0));
    }
}
