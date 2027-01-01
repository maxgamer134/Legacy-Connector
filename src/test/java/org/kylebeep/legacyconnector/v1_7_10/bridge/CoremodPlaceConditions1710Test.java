package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPressurePlate;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.swap.ClassSwaps;

/** Coremod places ask under the conditions the 1.7.10 method had around the hook, and with the values it had there. */
class CoremodPlaceConditions1710Test {
    /** What a superhero coremod's hooks answer. */
    public static class Hooks {
        static EntityPlayer named;

        public static EntityPlayer closest(Entity mob, double x, double y, double z, double distance) {
            return named;
        }

        public static double gravity(double gravity, Entity entity) {
            return gravity * 0.25;
        }

        public static long millis(long length) {
            return length * 250L / 50L;
        }

        public static List<Entity> onPlate(World world, Class<?> of, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box) {
            List<Entity> out = new ArrayList<>();
            for (var e : level.entities) out.add((Entity) EntityBridge.wrap(e));
            return out;
        }

        public static boolean ignored(boolean answer, Entity entity, BlockPressurePlate.Sensitivity sensitivity) {
            return answer;
        }

        @SuppressWarnings("rawtypes")
        public static Class pressClass(Class arrows, boolean wood) {
            return wood ? arrows : legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig.class;
        }

        public static int healRate(EntityPlayer player, int ticks) {
            return ticks / 4;
        }
    }

    private static final String OWNER = Hooks.class.getName().replace('.', '/');
    private static BlocksLevel level;
    private final List<Runnable> undo = new ArrayList<>();

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        level = BlocksLevel.of(Map.of()).withWorldData();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void aModWithTheHooks() throws ReflectiveOperationException {
        var mods = (List<LegacyModRecord>) field(LegacyMods.class, "MODS").get(null);
        List<LegacyModRecord> before = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.7.10", "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        mods.clear();
        mods.add(rec);
        undo.add(() -> {
            mods.clear();
            mods.addAll(before);
        });
        for (String flag : List.of("ready", "allMade")) {
            var f = field(CoremodSites.class, flag);
            Object was = f.get(null);
            f.set(null, true);
            undo.add(() -> set(f, null, was));
        }
        level.entities.clear();
        level.here = List.of();
        Hooks.named = null;
    }

    @AfterEach
    void gone() {
        for (int i = undo.size() - 1; i >= 0; i--) undo.get(i).run();
    }

    private static java.lang.reflect.Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        var f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void set(java.lang.reflect.Field f, Object of, Object value) {
        try {
            f.set(of, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Lists a hook at the place, as the loader's hook list would. */
    @SuppressWarnings("unchecked")
    private void hook(CoremodSites.Site site, String name, String desc) throws ReflectiveOperationException {
        var listed = (List<Object>) field(CoremodSites.Site.class, "listed").get(site);
        var any = field(CoremodSites.Site.class, "any");
        var hooks = field(CoremodSites.Site.class, "hooks");
        var l = new CoremodSites.Listed(((String[]) field(CoremodSites.Site.class, "keys").get(site))[0], OWNER, name, desc, "");
        Object was = any.get(site);
        listed.add(l);
        any.set(site, true);
        hooks.set(site, null);
        undo.add(() -> {
            listed.remove(l);
            set(any, site, was);
            set(hooks, site, null);
        });
        assertTrue(site.active(), name + " is bound");
    }

    private static AServerPlayer playerAt(double x) throws ReflectiveOperationException {
        var player = AServerPlayer.of(level, GameType.SURVIVAL);
        player.setPos(x, 64.0D, 0.0D);
        return player;
    }

    private static <T extends net.minecraft.world.entity.Entity> T at(EntityType<T> type, double x, double y, double z) {
        T e = type.create(level);
        e.setPos(x, y, z);
        return e;
    }

    @Test
    void aMobsOwnRulesForATargetStay() throws ReflectiveOperationException {
        hook(CoremodSites.CLOSEST_VULNERABLE, "closest", "(Lnet/minecraft/entity/Entity;DDDD)Lnet/minecraft/entity/player/EntityPlayer;");
        var near = playerAt(4.0D);
        var far = playerAt(8.0D);
        level.here = List.of(near, far);
        Mob piglin = at(EntityType.ZOMBIFIED_PIGLIN, 0, 64, 0);

        // the hook changes nothing: the piglin is angry at nobody, the game found no target
        Hooks.named = (EntityPlayer) EntityBridge.wrap(near);
        assertNull(CoremodSites.closestVulnerable(piglin, 16.0D, null, p -> false), "an unprovoked mob leaves the player alone");
        assertSame(far, CoremodSites.closestVulnerable(piglin, 16.0D, far, p -> true), "the game's own choice");

        Hooks.named = null;
        assertNull(CoremodSites.closestVulnerable(piglin, 16.0D, near, p -> true), "the hook hides everybody");
        Hooks.named = (EntityPlayer) EntityBridge.wrap(far);
        assertSame(far, CoremodSites.closestVulnerable(piglin, 16.0D, near, p -> true), "the hook hides the nearer one");
        assertNull(CoremodSites.closestVulnerable(piglin, 16.0D, near, p -> p != far), "the other one stands behind a wall");
    }

    @Test
    void mobsWithATargetTaskNeverAskedTheWorld() throws ReflectiveOperationException {
        hook(CoremodSites.CLOSEST_VULNERABLE, "closest", "(Lnet/minecraft/entity/Entity;DDDD)Lnet/minecraft/entity/player/EntityPlayer;");
        var player = playerAt(4.0D);
        level.here = List.of(player);
        for (var type : List.of(EntityType.ZOMBIE, EntityType.SKELETON, EntityType.CREEPER, EntityType.IRON_GOLEM, EntityType.WOLF)) {
            assertSame(player, CoremodSites.closestVulnerable(at(type, 0, 64, 0), 16.0D, player, p -> true), type.toString());
        }
        for (var type : List.of(EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.BLAZE, EntityType.SLIME, EntityType.MAGMA_CUBE, EntityType.GHAST, EntityType.SILVERFISH,
                EntityType.ENDERMAN)) {
            assertNull(CoremodSites.closestVulnerable(at(type, 0, 64, 0), 16.0D, player, p -> true), type.toString());
        }
    }

    @Test
    void aModsMobAsksTheWorldWithTheHook() throws ReflectiveOperationException {
        level.here = List.of(playerAt(4.0D));
        World world = World.mcc$wrap(level);
        var mob = (Entity) EntityBridge.wrap(at(EntityType.PIG, 0, 64, 0));
        assertNotNull(world.getClosestVulnerablePlayerToEntity(mob, 16.0D));
        hook(CoremodSites.CLOSEST_VULNERABLE, "closest", "(Lnet/minecraft/entity/Entity;DDDD)Lnet/minecraft/entity/player/EntityPlayer;");
        assertNull(world.getClosestVulnerablePlayerToEntity(mob, 16.0D));
    }

    @Test
    void theServerLoopTakesTheHooksLength() throws ReflectiveOperationException {
        assertEquals(50_000_000L, CoremodSites.tickNanos(50_000_000L));
        hook(CoremodSites.TICK_MILLIS, "millis", "(J)J");
        assertEquals(250_000_000L, CoremodSites.tickNanos(50_000_000L));
        assertEquals(500_000_000L, CoremodSites.tickNanos(100_000_000L), "under /tick rate 10 as many times longer");
    }

    public static class Letter extends legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable {
        public Letter(World world) {
            super(world);
        }

        @Override
        protected void onImpact(legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition hit) {}
    }

    @Test
    void aModsThrowableFallsByTheHooksGravity() throws ReflectiveOperationException {
        World world = World.mcc$wrap(level);
        var plain = new Letter(world);
        plain.setPosition(0.5D, 100.0D, 0.5D);
        plain.onUpdate();
        assertEquals(-0.03D, Entity.mcc$get$motionY(plain), 1.0E-6D);
        hook(CoremodSites.GRAVITY, "gravity", "(DLnet/minecraft/entity/Entity;)D");
        var light = new Letter(world);
        light.setPosition(0.5D, 100.0D, 0.5D);
        light.onUpdate();
        assertEquals(-0.0075D, Entity.mcc$get$motionY(light), 1.0E-6D);
    }

    @Test
    void theHooksReachIsTheSquareOfTheDistance() {
        assertEquals(4.5D, CoremodSites.reach(36.0D, 4.5D), "unchanged: the game's own range");
        assertEquals(35.0D, CoremodSites.reach(1296.0D, 3.0D), "36 blocks, one of them the game's own");
        assertEquals(4.0D, CoremodSites.reach(25.0D, 3.0D));
        assertEquals(0.0D, CoremodSites.reach(0.0D, 3.0D));
    }

    @Test
    void boatsAndOrbsKeepTheirGravity() throws ReflectiveOperationException {
        hook(CoremodSites.GRAVITY, "gravity", "(DLnet/minecraft/entity/Entity;)D");
        assertEquals(0.02D, CoremodSites.gravity(at(EntityType.PIG, 0, 64, 0), 0.08D), 1.0E-9D);
        assertEquals(0.04D, CoremodSites.gravity(at(EntityType.BOAT, 0, 64, 0), 0.04D));
        assertEquals(0.03D, CoremodSites.gravity(at(EntityType.EXPERIENCE_ORB, 0, 64, 0), 0.03D));
    }

    @Test
    void whatNeverPressedAPlateStillDoesNot() throws ReflectiveOperationException {
        var box = new AABB(0, 64, 0, 1, 64.25, 1);
        level.entities.add(at(EntityType.BAT, 0.5, 64, 0.5));
        hook(CoremodSites.PRESSURE_ENTITIES, "onPlate", "(Lnet/minecraft/world/World;Ljava/lang/Class;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;");
        assertEquals(0, CoremodSites.pressureCount(level, box, net.minecraft.world.entity.LivingEntity.class), "a list hook alone");
        hook(CoremodSites.PRESSURE_IGNORED, "ignored", "(ZLnet/minecraft/entity/Entity;Lnet/minecraft/block/BlockPressurePlate$Sensitivity;)Z");
        assertEquals(0, CoremodSites.pressureCount(level, box, net.minecraft.world.entity.LivingEntity.class), "the hook gets the bat's own answer");
        level.entities.add(at(EntityType.PIG, 0.5, 64, 0.5));
        assertEquals(1, CoremodSites.pressureCount(level, box, net.minecraft.world.entity.LivingEntity.class));
    }

    @Test
    void aStoneButtonIsPressedByTheClassTheHookNames() throws ReflectiveOperationException {
        var pos = new BlockPos(0, 64, 0);
        var stone = Blocks.STONE_BUTTON.defaultBlockState();
        level.put(pos, stone);
        level.entities.add(at(EntityType.PIG, 0.5, 64, 0.5));
        assertFalse(CoremodSitesGen.stoneButtonsAsked());
        assertFalse(CoremodSitesGen.buttonPressed(stone, level, pos, false, false));
        hook(CoremodSitesGen.BUTTON_PRESS_CLASS, "pressClass", "(Ljava/lang/Class;Z)Ljava/lang/Class;");
        assertTrue(CoremodSitesGen.stoneButtonsAsked());
        assertTrue(CoremodSitesGen.buttonPressed(stone, level, pos, false, false), "the class for a button that is not wooden");
        assertFalse(CoremodSitesGen.buttonPressed(Blocks.OAK_BUTTON.defaultBlockState(), level, pos, false, true), "a wooden one keeps to arrows");
        level.entities.clear();
        assertFalse(CoremodSitesGen.buttonPressed(stone, level, pos, false, false));
    }

    @Test
    void aFasterHealCostsLess() throws ReflectiveOperationException {
        var player = playerAt(0.0D);
        assertEquals(6.0F, CoremodSitesFood.healCost(player, 6.0F));
        hook(CoremodSitesFood.HEAL_COST, "healRate", "(Lnet/minecraft/entity/player/EntityPlayer;I)I");
        assertEquals(1.5F, CoremodSitesFood.healCost(player, 6.0F), "6 / (80 / 20)");
    }

    @Test
    @SuppressWarnings("unchecked")
    void anEntityMeetsTheBoxACoremodGaveABlock() throws ReflectiveOperationException {
        var inPlace = (Map<String, Set<String>>) field(ClassSwaps.class, "IN_PLACE").get(null);
        assertNull(AddedCollision1710.method("net/minecraft/block/BlockBed"));
        inPlace.put("1.7.10|net/minecraft/block/BlockBed", Set.of("getCollisionBoundingBoxFromPool/4"));
        inPlace.put("1.7.10|net/minecraft/block/BlockLeavesBase", Set.of("addCollisionBoxesToList/7"));
        inPlace.put("1.7.10|net/minecraft/block/BlockFence", Set.of("addCollisionBoxesToList/7"));
        try {
            assertNull(AddedCollision1710.method("net/minecraft/block/BlockFence"), "fences have a place of their own");
            var pos = new BlockPos(0, 64, 0);
            var bed = Blocks.RED_BED.defaultBlockState();
            level.put(pos, bed);
            var pig = CollisionContext.of(at(EntityType.PIG, 0.5, 65, 0.5));
            assertTrue(bed.getCollisionShape(level, pos).toAabbs().size() > 1, "the game's bed has legs");
            assertNull(AddedCollision1710.shape(bed, level, pos, CollisionContext.empty()), "nobody collides");
            assertEquals(List.of(new AABB(0, 0, 0, 1, 0.5625, 1)), AddedCollision1710.shape(bed, level, pos, pig).toAabbs(), "the class's one box");
            var leaves = Blocks.OAK_LEAVES.defaultBlockState();
            level.put(pos, leaves);
            assertEquals(List.of(new AABB(0, 0, 0, 1, 1, 1)), AddedCollision1710.shape(leaves, level, pos, pig).toAabbs());
            level.put(pos, Blocks.STONE.defaultBlockState());
            assertNull(AddedCollision1710.shape(Blocks.STONE.defaultBlockState(), level, pos, pig));
        } finally {
            for (String c : List.of("BlockBed", "BlockLeavesBase", "BlockFence")) inPlace.remove("1.7.10|net/minecraft/block/" + c);
        }
    }
}
