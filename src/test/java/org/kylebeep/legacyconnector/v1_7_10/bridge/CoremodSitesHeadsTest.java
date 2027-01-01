package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.FoodStats;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;

/** Hooks at the head of short methods, bound to the places as a start binds them: by their declared types, with the op the loader lists. */
class CoremodSitesHeadsTest {
    public static final List<String> TOLD = new ArrayList<>();

    public static class Hooks {
        public static boolean place(World world, int x, int y, int z, Block block, int meta, int flags) {
            TOLD.add("place " + x + " " + y + " " + z + " " + (block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone) + " " + meta + " " + flags);
            return y > 100;
        }

        public static boolean eats(FoodStats stats, int food, float modifier) {
            TOLD.add("eats " + stats.getFoodLevel() + " " + food + " " + modifier);
            return food == 13;
        }

        public static void ate(FoodStats stats, int food, float modifier) {
            TOLD.add("ate " + stats.getFoodLevel() + " " + food + " " + modifier);
        }

        public static void ate1122(legacyconnector.v1_12_2.net.minecraft.util.FoodStats stats, int food, float modifier) {
            TOLD.add("ate1122 " + stats.getFoodLevel());
        }

        public static float heal(EntityLivingBase entity, float amount) {
            return amount * 2;
        }

        public static boolean stays(World world, int x, int y, int z) {
            return y == 70;
        }

        public static boolean fuel(ItemStack stack) {
            return stack != null;
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void forget() {
        TOLD.clear();
    }

    /** The hook listed at the place while {@code run} runs. */
    @SuppressWarnings("unchecked")
    private static void with(CoremodSites.Site site, String name, String desc, String op, Runnable run) throws Exception {
        var modsField = LegacyMods.class.getDeclaredField("MODS");
        modsField.setAccessible(true);
        var mods = (List<LegacyModRecord>) modsField.get(null);
        List<LegacyModRecord> previous = new ArrayList<>(mods);
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test");
        var rec = new LegacyModRecord("1.7.10", "test", Hooks.class.getName(), null, null, meta);
        rec.mainClass = Hooks.class;
        var ready = CoremodSites.class.getDeclaredField("ready");
        var list = CoremodSites.Site.class.getDeclaredField("listed");
        var hooks = CoremodSites.Site.class.getDeclaredField("hooks");
        for (var f : List.of(ready, list, hooks)) f.setAccessible(true);
        Object readyBefore = ready.get(null), hooksBefore = hooks.get(site);
        var listed = new CoremodSites.Listed("test#head", Hooks.class.getName().replace('.', '/'), name, desc, op);
        try {
            mods.clear();
            mods.add(rec);
            ready.set(null, true);
            ((List<Object>) list.get(site)).add(listed);
            hooks.set(site, null);
            assertTrue(site.active(), name + " is bound");
            run.run();
            assertEquals(0, site.failureCount(), name);
        } finally {
            ((List<Object>) list.get(site)).remove(listed);
            hooks.set(site, hooksBefore);
            ready.set(null, readyBefore);
            mods.clear();
            mods.addAll(previous);
        }
    }

    private static final String WORLD = "Lnet/minecraft/world/World;";

    @Test
    void aBlockIsRefusedWithWhatTheMethodReturned() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        String desc = "(" + WORLD + "IIILnet/minecraft/block/Block;II)Z";
        with(CoremodSitesHeads.SET_BLOCK, "place", desc, "answers:true:0", () -> {
            assertEquals(false, CoremodSitesHeads.setBlock(level, new BlockPos(1, 120, 3), Blocks.STONE.defaultBlockState(), 3));
            assertNull(CoremodSitesHeads.setBlock(level, new BlockPos(1, 50, 3), Blocks.STONE.defaultBlockState(), 2));
        });
        assertEquals(List.of("place 1 120 3 true 0 3", "place 1 50 3 true 0 2"), TOLD);
        with(CoremodSitesHeads.SET_BLOCK, "place", desc, "answers:true:1",
                () -> assertEquals(true, CoremodSitesHeads.setBlock(level, new BlockPos(1, 120, 3), Blocks.STONE.defaultBlockState(), 3)));
        with(CoremodSitesHeads.SET_BLOCK, "place", desc, "",
                () -> assertNull(CoremodSitesHeads.setBlock(level, new BlockPos(1, 120, 3), Blocks.STONE.defaultBlockState(), 3), "a hook that is only told"));
    }

    /** A generator writes into chunks being made, which are no level: the legacy call asks there. */
    @Test
    void aGeneratorsBlockIsRefusedToo() throws Exception {
        var region = GenRegionForTests.readable();
        with(CoremodSitesHeads.SET_BLOCK, "place", "(" + WORLD + "IIILnet/minecraft/block/Block;II)Z", "answers:true:0",
                () -> assertFalse(World.mcc$wrap(region).setBlock(1, 120, 3, legacyconnector.v1_7_10.net.minecraft.init.Blocks.stone, 0, 2)));
        assertEquals(List.of("place 1 120 3 true 0 2"), TOLD);
        assertTrue(region.blocks.isEmpty());
    }

    @Test
    void foodIsAskedBeforeAndToldAfter() throws Exception {
        String desc = "(Lnet/minecraft/util/FoodStats;IF)";
        var data = new FoodData();
        data.setFoodLevel(5);
        with(CoremodSitesHeads.FOOD_BEFORE, "eats", desc + "Z", "", () -> {
            assertFalse(CoremodSitesHeads.foodRefused(data, 4, 0.5F));
            assertTrue(CoremodSitesHeads.foodRefused(data, 13, 0.5F));
        });
        with(CoremodSitesHeads.FOOD_AFTER, "ate", desc + "V", "", () -> CoremodSitesHeads.foodAdded(data, 4, 0.5F));
        with(CoremodSitesHeads.FOOD_AFTER, "ate1122", desc + "V", "", () -> CoremodSitesHeads.foodAdded(data, 4, 0.5F));
        assertEquals(List.of("eats 5 4 0.5", "eats 5 13 0.5", "ate 5 4 0.5", "ate1122 5"), TOLD);
    }

    @Test
    void theAmountHealedIsTheHooks() throws Exception {
        with(CoremodSitesHeads.HEAL_AMOUNT, "heal", "(Lnet/minecraft/entity/EntityLivingBase;F)F", "",
                () -> assertEquals(6F, CoremodSitesHeads.HEAL_AMOUNT.modify(2, null, null, 3F)));
    }

    @Test
    void theCactusStaysWhereTheHookSays() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        var cactus = Blocks.CACTUS.defaultBlockState();
        with(CoremodSitesHeads.CACTUS, "stays", "(" + WORLD + "III)Z", "answers:true:1", () -> {
            assertEquals(true, CoremodSitesHeads.cactusStays(cactus, level, new BlockPos(0, 70, 0)));
            assertNull(CoremodSitesHeads.cactusStays(cactus, level, new BlockPos(0, 71, 0)), "the cactus decides");
        });
        with(CoremodSitesHeads.CACTUS, "stays", "(" + WORLD + "III)Z", "answers:itself",
                () -> assertEquals(false, CoremodSitesHeads.cactusStays(cactus, level, new BlockPos(0, 71, 0))));
    }

    @Test
    void anItemIsFuelWhenTheHookSays() throws Exception {
        with(CoremodSitesHeads.FUEL, "fuel", "(Lnet/minecraft/item/ItemStack;)Z", "answers:true:1", () -> {
            assertEquals(true, CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)));
            assertTrue(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace.isItemFuel(
                    ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE))));
        });
        assertNull(CoremodSitesHeads.isFuel(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK)), "nobody asks without a hook");
    }
}
