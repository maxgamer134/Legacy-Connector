package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapelessOreRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;

/**
 * Which of the game's recipes a mod finds as ore recipes, by the release it is for. Read from {@code OreDictionary.initVanillaEntries} of Forge 9.11.1.1345
 * (1.6.4), 7.8.1.738 (1.5.2) and 6.6.2.534 (1.4.7); 4.2.5.303 (1.3.2) and 3.4.9.171 (1.2.5) have no such step.
 */
@ExtendWith(NumberTablesReset.class)
class OreFormsByReleaseTest {
    private static final Map<String, Function<CraftingManager, List<?>>> CALLERS = new HashMap<>();

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        for (String release : List.of("1.6.4", "1.5.2", "1.4.7", "1.3.2", "1.2.5", "1.1", "1.0")) CALLERS.put(release, caller(release));
    }

    /** The caller as a class of a mod for that release. */
    @SuppressWarnings("unchecked")
    private static Function<CraftingManager, List<?>> caller(String release) throws ReflectiveOperationException {
        String name = "testmod164.RecipeListCaller";
        var loader = new ClassLoader(OreFormsByReleaseTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String n, boolean resolve) throws ClassNotFoundException {
                if (!n.equals(name)) return super.loadClass(n, resolve);
                Class<?> known = findLoadedClass(n);
                if (known != null) return known;
                try (var in = getParent().getResourceAsStream(n.replace('.', '/') + ".class")) {
                    byte[] b = in.readAllBytes();
                    return defineClass(n, b, 0, b.length);
                } catch (java.io.IOException e) {
                    throw new ClassNotFoundException(n, e);
                }
            }
        };
        Ids.markRelease(release, loader, null);
        Ids.leave(Ids.enter(List.of("1.3.2", "1.2.5", "1.1", "1.0").contains(release) ? "1.4.7" : release, loader));
        return (Function<CraftingManager, List<?>>) loader.loadClass(name).getConstructor().newInstance();
    }

    private static boolean isOre(Object recipe) {
        return recipe instanceof ShapedOreRecipe || recipe instanceof ShapelessOreRecipe;
    }

    private static IRecipe making(List<?> list, ItemStack what) {
        return list.stream().map(r -> (IRecipe) r).filter(r -> r.getRecipeOutput() != null && r.getRecipeOutput().getItem() == what.getItem()
                && r.getRecipeOutput().getItemDamage() == what.getItemDamage()).findFirst().orElseThrow(() -> new AssertionError("no recipe for " + what));
    }

    private static IRecipe making(List<?> list, Block what) {
        return making(list, new ItemStack(what));
    }

    /** For the chest (planks), the ladder (sticks), the furnace (cobblestone), the cobblestone slab, the block of iron: whether each is an ore recipe. */
    private static List<Boolean> forms(List<?> list) {
        return List.of(isOre(making(list, Blocks.chest)), isOre(making(list, Blocks.ladder)), isOre(making(list, Blocks.furnace)),
                isOre(making(list, new ItemStack(Blocks.stone_slab, 1, 3))), isOre(making(list, Blocks.iron_block)));
    }

    @Test
    void eachReleaseHasItsOwn() {
        var manager = new CraftingManager();
        assertEquals(List.of(true, true, true, true, true), forms(manager.getRecipeList()), "1.7.10: the exclusion of the slabs is any metadata, asked the other way round, so it never counts");
        assertEquals(List.of(true, true, true, true, false), forms(CALLERS.get("1.6.4").apply(manager)), "1.6.4: of the stone slabs only the first is left out");
        for (String old : List.of("1.5.2", "1.4.7")) assertEquals(List.of(true, true, false, false, false), forms(CALLERS.get(old).apply(manager)), old);
        for (String old : List.of("1.3.2", "1.2.5", "1.1", "1.0")) {
            List<?> list = CALLERS.get(old).apply(manager);
            assertTrue(list.stream().noneMatch(OreFormsByReleaseTest::isOre), old);
            ShapedRecipes chest = assertInstanceOf(ShapedRecipes.class, making(list, Blocks.chest));
            assertSame(Item.getItemFromBlock(Blocks.planks), chest.recipeItems[0].getItem());
            assertEquals(OreDictionary.WILDCARD_VALUE, chest.recipeItems[0].getItemDamage(), "planks of any kind");
        }
    }

    /** Mods of 1.6.4 cast what this list held then. */
    @Test
    void metalsWereStacksIn164() {
        List<?> list = CALLERS.get("1.6.4").apply(new CraftingManager());
        ShapedRecipes bucket = assertInstanceOf(ShapedRecipes.class, making(list, new ItemStack(Items.bucket)));
        assertTrue(Arrays.stream(bucket.recipeItems).anyMatch(s -> s != null && s.getItem() == Items.iron_ingot));
        ShapedOreRecipe rail = assertInstanceOf(ShapedOreRecipe.class, making(list, Blocks.golden_rail)); // for its stick
        assertEquals(6, Arrays.stream(rail.getInput()).filter(c -> c instanceof ItemStack s && s.getItem() == Items.gold_ingot).count());
        assertEquals(1, Arrays.stream(rail.getInput()).filter(c -> c instanceof List<?>).count());
        for (Block left : List.of(Blocks.oak_stairs, Blocks.stone_stairs, Blocks.cobblestone_wall, Blocks.stone_slab, Blocks.stonebrick, Blocks.lapis_block, Blocks.glass_pane))
            assertFalse(isOre(making(list, left)), left.getUnlocalizedName());
    }

    @Test
    void theReplacedOnesStandAtTheEnd() {
        for (var caller : CALLERS.entrySet()) {
            boolean ore = false;
            for (Object r : caller.getValue().apply(new CraftingManager())) {
                assertTrue(isOre(r) || !ore, caller.getKey());
                ore = isOre(r);
            }
        }
    }

    @Test
    void itIsOneListForAllOfThem() throws ReflectiveOperationException {
        var manager = new CraftingManager();
        List<?> now = manager.getRecipeList(), then = CALLERS.get("1.6.4").apply(manager);
        assertSame(now, manager.getRecipeList());
        assertSame(then, CALLERS.get("1.6.4").apply(manager));
        assertEquals(now.size(), then.size());
        Object own = new ShapelessRecipes(new ItemStack(Items.bow), List.of(new ItemStack(Items.stick)));
        manager.mcc$track((IRecipe) own);
        assertTrue(now.contains(own) && then.contains(own));

        Set<Object> removed = removed(), was = Set.copyOf(removed);
        try {
            int size = now.size();
            assertTrue(then.remove(making(then, Blocks.chest)));
            assertEquals(was.size() + 1, removed.size());
            for (List<?> list : List.of(now, then, CALLERS.get("1.5.2").apply(manager))) {
                assertEquals(size - 1, list.size());
                assertTrue(list.stream().noneMatch(r -> ((IRecipe) r).getRecipeOutput().getItem() == Item.getItemFromBlock(Blocks.chest)));
                assertSame(own, list.get(size - 2));
            }
        } finally {
            removed.retainAll(was);
        }
    }

    /** A mod of 1.6.4 writes a copy of its list without one recipe into the field: the others are not taken for removed. */
    @Test
    void aCopyOfAnOlderReleasesList() throws ReflectiveOperationException {
        var manager = new CraftingManager();
        manager.getRecipeList();
        List<Object> own = new ArrayList<>(CALLERS.get("1.6.4").apply(manager));
        own.remove(making(own, Blocks.chest));
        List<Object> before = List.copyOf(own);
        Set<Object> removed = removed(), was = Set.copyOf(removed);
        try {
            var field = CraftingManager.class.getDeclaredField("recipes");
            field.setAccessible(true);
            field.set(manager, own);
            assertSame(own, manager.getRecipeList());
            assertEquals(before, own);
            assertEquals(was.size() + 1, removed.size());
        } finally {
            removed.retainAll(was);
        }
    }

    @SuppressWarnings("unchecked")
    private static Set<Object> removed() throws ReflectiveOperationException {
        var field = VanillaRecipes1710.class.getDeclaredField("REMOVED");
        field.setAccessible(true);
        return (Set<Object>) field.get(null);
    }
}
