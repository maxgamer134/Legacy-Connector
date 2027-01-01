package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenFire;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** Fire that world generation writes asks the hook a 1.7.10 coremod put into BlockFire.onBlockAdded, and a patch of it the two around WorldGenFire.generate. */
class FireAddedHook1710Test {
    /** What a coremod's hooks do: note that a patch is being made, and put another block where fire was set. */
    public static final class Hooks {
        static final List<String> CALLS = java.util.Collections.synchronizedList(new ArrayList<>());

        public static boolean start(WorldGenFire generator, World world, Random random, int x, int y, int z) {
            CALLS.add("start " + x + " " + y + " " + z);
            return false;
        }

        public static boolean end(WorldGenFire generator, World world, Random random, int x, int y, int z) {
            CALLS.add("end");
            return false;
        }

        public static boolean added(Block fire, World world, int x, int y, int z) {
            CALLS.add("added " + (fire == Blocks.fire) + " " + x + " " + y + " " + z);
            return world.setBlock(x, y, z, Blocks.glowstone, 2, 3);
        }
    }

    private final List<LegacyModRecord> before = new ArrayList<>();
    private GenRegionForTests region;
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @SuppressWarnings("unchecked")
    private static List<LegacyModRecord> mods() throws ReflectiveOperationException {
        Field f = LegacyMods.class.getDeclaredField("MODS");
        f.setAccessible(true);
        return (List<LegacyModRecord>) f.get(null);
    }

    private static final CoremodSites.Site[] SITES = {CoremodSitesGen.FIRE_ADDED, CoremodSitesGen.FIRE_PATCH_START, CoremodSitesGen.FIRE_PATCH_END};

    @BeforeEach
    void listHooks() throws ReflectiveOperationException {
        region = GenRegionForTests.empty();
        world = World.mcc$wrap(region);
        Hooks.CALLS.clear();
        before.addAll(mods());
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        LegacyModRecord rec = new LegacyModRecord("1.7.10", "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        mods().clear();
        mods().add(rec);
        String w = "Lnet/minecraft/world/World;", patch = "(Lnet/minecraft/world/gen/feature/WorldGenFire;" + w + "Ljava/util/Random;III)Z";
        list(SITES[0], "added", "(Lnet/minecraft/block/Block;" + w + "III)Z");
        list(SITES[1], "start", patch);
        list(SITES[2], "end", patch);
    }

    @AfterEach
    void forget() throws ReflectiveOperationException {
        mods().clear();
        mods().addAll(before);
        for (CoremodSites.Site site : SITES) {
            Allocated.set(site, CoremodSites.Site.class, "listed", new ArrayList<>());
            any(site, false);
            Allocated.set(site, CoremodSites.Site.class, "hooks", null);
        }
    }

    private static void any(CoremodSites.Site site, boolean any) throws ReflectiveOperationException {
        Field f = CoremodSites.Site.class.getDeclaredField("any");
        f.setAccessible(true);
        f.setBoolean(site, any);
    }

    private static void list(CoremodSites.Site site, String name, String desc) throws ReflectiveOperationException {
        var listed = new CoremodSites.Listed("x", Hooks.class.getName().replace('.', '/'), name, desc, "");
        Method bind = CoremodSites.class.getDeclaredMethod("bind", CoremodSites.Listed.class, Class[].class, boolean.class, Class.class, String.class);
        bind.setAccessible(true);
        Field offered = CoremodSites.Site.class.getDeclaredField("offered");
        offered.setAccessible(true);
        Object bound = bind.invoke(null, listed, offered.get(site), false, null, null);
        Object hooks = Array.newInstance(bound.getClass(), 1);
        Array.set(hooks, 0, bound);
        Allocated.set(site, CoremodSites.Site.class, "listed", new ArrayList<>(List.of(listed)));
        any(site, true);
        Allocated.set(site, CoremodSites.Site.class, "hooks", hooks);
    }

    /** The lines the loader writes for a hook library that patches the three places (read off a run's hook list). */
    @Test
    void theLoadersKeysLandOnThePlaces() {
        CoremodHookIndex index = new CoremodHookIndex();
        String w = "Lnet/minecraft/world/World;";
        index.add("net/minecraft/block/BlockFire.func_149726_b(" + w + "III)V#after:aload 1\tm/H\tadded\t(Lnet/minecraft/block/BlockFire;" + w + "III)Z");
        index.add("net/minecraft/block/BlockFire.func_149726_b(" + w + "III)V#after:getfield net/minecraft/world/WorldProvider.field_76574_g I\tm/H\tdims\t(I)I");
        String patch = "net/minecraft/world/gen/feature/WorldGenFire.func_76484_a(" + w + "Ljava/util/Random;III)Z#";
        String desc = "\t(Lnet/minecraft/world/gen/feature/WorldGenFire;" + w + "Ljava/util/Random;III)Z";
        index.add(patch + "head\tm/H\tstart" + desc);
        index.add(patch + "tail\tm/H\tend" + desc);
        assertEquals(List.of("added"), names(index, CoremodSitesGen.FIRE_ADDED_KEYS));
        assertEquals(List.of("start"), names(index, CoremodSitesGen.FIRE_PATCH + "head"));
        assertEquals(List.of("end"), names(index, CoremodSitesGen.FIRE_PATCH + "tail"));
    }

    private static List<String> names(CoremodHookIndex index, String... keys) {
        return index.take(keys, new HashSet<>()).stream().map(CoremodSites.Listed::name).toList();
    }

    @Test
    void theHookChangesTheFireInTheRegion() {
        BlockPos pos = new BlockPos(5, 40, 6);
        region.setBlock(pos, net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState(), 2);
        assertTrue(CoremodSitesGen.fireAdded(region, pos));
        assertEquals(List.of("added true 5 40 6"), Hooks.CALLS);
        assertTrue(region.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.GLOWSTONE));
        assertFalse(World.mcc$inRegion(), "the thread's region is put back");
    }

    @Test
    void aPatchIsMadeBetweenItsTwoHooks() {
        assertTrue(CoremodSitesGen.firePatch(region, new BlockPos(1, 30, 2), () -> {
            Hooks.CALLS.add("patch");
            return true;
        }));
        assertEquals(List.of("start 1 30 2", "patch", "end"), Hooks.CALLS);
        Hooks.CALLS.clear();
        assertThrows(IllegalStateException.class, () -> CoremodSitesGen.firePatch(region, BlockPos.ZERO, () -> {
            throw new IllegalStateException();
        }));
        assertEquals(List.of("start 0 0 0", "end"), Hooks.CALLS);
    }

    /** Two generation workers: the end of one patch would tell the mod "no fire is being generated" while the other still sets its fire. */
    @Test
    void aSlowPatchIsNotCutShortByAnother() throws Exception {
        var inside = new java.util.concurrent.CountDownLatch(1);
        Thread slow = new Thread(() -> CoremodSitesGen.firePatch(region, new BlockPos(1, 30, 2), () -> {
            inside.countDown();
            try {
                Thread.sleep(400);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            Hooks.CALLS.add("slow");
            return true;
        }));
        slow.start();
        assertTrue(inside.await(10, java.util.concurrent.TimeUnit.SECONDS));
        CoremodSitesGen.firePatch(GenRegionForTests.empty(), new BlockPos(3, 30, 4), () -> Hooks.CALLS.add("other"));
        slow.join(10_000);
        assertEquals(List.of("start 1 30 2", "slow", "end", "start 3 30 4", "other", "end"), List.copyOf(Hooks.CALLS));
    }

    @Test
    void theShimsOwnGeneratorHasThemToo() {
        assertTrue(new WorldGenFire().generate(world, new Random(3), 8, 40, 8));
        assertEquals(List.of("start 8 40 8", "end"), Hooks.CALLS);
    }

    /** Another mod's fire block runs the game's {@code onPlace} too, by its super call; fire that only ages is no new block. */
    @Test
    void onlyTheGamesOwnFireIsToldOf() {
        var fire = net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        var other = net.minecraft.world.level.block.Blocks.SOUL_FIRE.defaultBlockState();
        assertTrue(CoremodSitesGen.fireSet(fire, air));
        assertTrue(CoremodSitesGen.fireSet(fire, other));
        assertFalse(CoremodSitesGen.fireSet(fire.setValue(net.minecraft.world.level.block.FireBlock.AGE, 3), fire));
        assertFalse(CoremodSitesGen.fireSet(other, air));
    }

    @Test
    void onlyAPatchOfFireIsOne() {
        assertTrue(CoremodSitesGen.isFirePatch(patch(net.minecraft.world.level.block.Blocks.FIRE)));
        assertFalse(CoremodSitesGen.isFirePatch(patch(net.minecraft.world.level.block.Blocks.SOUL_FIRE)));
    }

    private static RandomPatchConfiguration patch(net.minecraft.world.level.block.Block block) {
        var one = new ConfiguredFeature<>(Feature.SIMPLE_BLOCK, new SimpleBlockConfiguration(BlockStateProvider.simple(block)));
        return new RandomPatchConfiguration(1, 1, 1, Holder.direct(new PlacedFeature(Holder.direct(one), List.of())));
    }

    /** The hook asks for a portal first, as the game's method does: in generation that reads and fills the region. */
    @Test
    void aPortalInGenerationIsMadeInTheRegion() {
        var obsidian = net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState();
        for (int x = 4; x <= 7; x++) for (int y = 20; y <= 24; y++) if (x == 4 || x == 7 || y == 20 || y == 24) region.setBlock(new BlockPos(x, y, 5), obsidian, 2);
        assertFalse(Blocks.portal.func_150000_e(world, 5, 30, 5));
        assertTrue(Blocks.portal.func_150000_e(world, 5, 21, 5));
        assertTrue(region.getBlockState(new BlockPos(6, 23, 5)).is(net.minecraft.world.level.block.Blocks.NETHER_PORTAL));
    }
}
