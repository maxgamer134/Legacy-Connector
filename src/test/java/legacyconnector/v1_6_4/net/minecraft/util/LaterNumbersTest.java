package legacyconnector.v1_6_4.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.common.config.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** The numbers of what the game got after a mod's release: 1.4.7 had nothing at item 404 and block 150, and mods look into the lists before they use a number. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class LaterNumbersTest {
    private static final class TestBlock extends Block {
        TestBlock() {
            super(Material.rock);
        }
    }

    @TempDir
    Path folder;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    @AfterEach
    void afresh() throws Exception {
        Ids.forgetForTest();
        for (String name : new String[] {"HANDED_OUT", "HANDED_BY"}) {
            var field = legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.class.getDeclaredField(name);
            field.setAccessible(true);
            ((Map<?, ?>) field.get(null)).clear();
        }
    }

    private static boolean empty(int id) {
        return Ids.itemsList()[id] == null && (id >= Ids.blocksList().length || Ids.blocksList()[id] == null);
    }

    private Configuration config(String name) {
        return new Configuration(new File(folder.toFile(), name + ".cfg"));
    }

    /** What every number is that the layer's search finds when the default is taken, as Immibis Core tests it before it makes its item. */
    private void theSearchFindsEmptyPlaces(String version) {
        Ids.enter(version, null);
        Configuration file = config(version);
        for (int i = 0; i < 24; i++) {
            int item = legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.getItem(file, "item", "i" + i, 397, null).getInt();
            assertTrue(empty(item), version + ": item " + item + " is " + Ids.itemsList()[item]);
            int block = legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.getTerrainBlock(file, "block", "b" + i, 50, null).getInt();
            assertTrue(empty(block), version + ": block " + block);
        }
    }

    @Test
    void theSearchFindsEmptyPlacesFor147() {
        theSearchFindsEmptyPlaces("1.4.7");
    }

    @Test
    void theSearchFindsEmptyPlacesFor152() {
        theSearchFindsEmptyPlaces("1.5.2");
    }

    @Test
    void theSearchFindsEmptyPlacesFor164() {
        theSearchFindsEmptyPlaces("1.6.4");
    }

    @Test
    void theSearchFindsEmptyPlacesFor125() {
        ClassLoader old = new ClassLoader() {};
        Ids.markSource("1.2.5", old, null);
        Ids.enter("1.4.7", old);
        assertTrue(empty(126));
        theSearchFindsEmptyPlaces("1.4.7");
    }

    @Test
    void theListsEndWithTheModsRelease() {
        Ids.enter("1.4.7", null);
        assertNotNull(Ids.blocksList()[145]);
        assertNotNull(Ids.itemsList()[403]);
        assertNotNull(Ids.itemsList()[2256], "records are counted on their own");
        for (int id : new int[] {146, 150, 159, 170, 404, 408, 417, 421}) assertTrue(empty(id), "1.4.7: " + id);
        Ids.enter("1.5.2", null);
        for (int id : new int[] {146, 158, 404, 408}) assertNotNull(Ids.itemsList()[id], "1.5.2: " + id);
        for (int id : new int[] {159, 170, 417, 421}) assertTrue(empty(id), "1.5.2: " + id);
        Ids.enter("1.6.4", null);
        for (int id : new int[] {150, 159, 170, 404, 417, 421}) assertNotNull(Ids.itemsList()[id], "1.6.4: " + id);
    }

    /** A 1.2.5 mod is hosted with those of 1.4.7: alone it sees its own game's list, beside one of them theirs. */
    @Test
    void theNewestModOfASpaceDecides() {
        ClassLoader old = new ClassLoader() {}, newer = new ClassLoader() {};
        Ids.markSource("1.2.5", old, null);
        Ids.enter("1.4.7", old);
        assertNotNull(Ids.blocksList()[124]);
        for (int id : new int[] {126, 137, 150, 388, 403, 404}) assertTrue(empty(id), "1.2.5: " + id);
        Ids.enter("1.4.7", newer);
        for (int id : new int[] {126, 137, 388, 403}) assertNotNull(Ids.itemsList()[id], "with 1.4.7: " + id);
        assertNotNull(Ids.blocksList()[137]);
        for (int id : new int[] {150, 404}) assertTrue(empty(id), "with 1.4.7: " + id);
    }

    /** A number in a config file of an earlier start: the mod finds the place empty, takes it, and what the game has there gets another. */
    @Test
    void aStoredNumberIsTheMods() {
        Ids.enter("1.4.7", null);
        Configuration file = config("stored");
        file.get("item", "machine", 404);
        int id = legacyconnector.v1_6_4.facade.net.minecraftforge.common.config.Configuration.getItem(file, "item", "machine", 397, null).getInt();
        assertEquals(404, id);
        assertTrue(empty(404));
        Item comparator = Ids.item(404), mods = new Item();
        assertNotNull(comparator, "a stack of a number still finds it");
        assertNull(Ids.itemsList()[404]);
        Ids.claimItem(mods, 404 - 256);
        assertEquals(404, Ids.itemId(mods));
        assertSame(mods, Ids.itemsList()[404]);
        int now = Ids.itemId(comparator);
        assertNotEquals(404, now);
        assertSame(comparator, Ids.itemsList()[now]);
    }

    /** A recipe's result or a block of the world: who asks for the number finds the thing in the list. */
    @Test
    void whatAModAsksForIsInTheList() {
        Ids.enter("1.4.7", null);
        Item comparator = Ids.item(404);
        Block block = Ids.block(150);
        assertEquals(404, Ids.itemId(comparator));
        assertSame(comparator, Ids.itemsList()[404]);
        assertEquals(150, Ids.blockId(block));
        assertSame(block, Ids.blocksList()[150]);
        TestBlock mods = new TestBlock();
        assertTrue(Ids.blockIdFree(150), "it still makes room for a mod's own");
        Ids.claimBlock(mods, 150);
        assertSame(mods, Ids.block(150));
        assertNotEquals(150, Ids.blockId(block));
    }

    /** A mod's block written into the list itself replaces nothing: there was nothing in its game. */
    @Test
    void aStoreIntoTheListTakesTheNumber() {
        Ids.enter("1.4.7", null);
        Block comparator = Ids.block(150);
        Item quartz = Ids.item(406);
        TestBlock mods = new TestBlock();
        Item item = new Item();
        Ids.blocksList()[150] = mods;
        Ids.itemsList()[406] = item;
        Ids.reconcileBlocks();
        Ids.reconcileItems();
        assertEquals(150, Ids.blockId(mods));
        assertSame(mods, Ids.blocksList()[150]);
        assertEquals(406, Ids.itemId(item));
        assertNotEquals(150, Ids.blockId(comparator));
        assertNotEquals(406, Ids.itemId(quartz));
    }

    @Test
    void anOpenedWorldKeepsThePlacesEmpty() {
        Ids.enter("1.4.7", null);
        assertTrue(empty(404));
        Ids.useWorld("1.4.7", null, null, Map.of());
        assertTrue(empty(404));
        assertEquals(404, Ids.itemId(Ids.item(404)));
        assertNotNull(Ids.itemsList()[404]);
    }

    private static java.util.List<?> recipes() {
        return legacyconnector.v1_6_4.facade.net.minecraft.item.crafting.CraftingManager.mcc$legacy$getRecipeList(
                legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.getInstance());
    }

    /** What a mod that takes a recipe out does: every entry, and the number of what it makes. */
    private static java.util.Set<Integer> made() {
        var out = new java.util.HashSet<Integer>();
        for (Object o : recipes()) {
            ItemStack made = ((legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe) o).getRecipeOutput();
            if (made != null) out.add(Ids.itemId(made.getItem()));
        }
        return out;
    }

    private static java.util.Set<Object> smelted() {
        var list = legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes.smelting();
        var out = new java.util.HashSet<Object>(legacyconnector.v1_6_4.facade.net.minecraft.item.crafting.FurnaceRecipes.mcc$legacy$getSmeltingList(list).keySet());
        for (Object key : legacyconnector.v1_6_4.forward.Forward164.getMetaSmeltingList(list).keySet()) out.add(((java.util.List<?>) key).get(0));
        return out;
    }

    private static java.util.Set<Integer> ores(String name) {
        var out = new java.util.HashSet<Integer>();
        for (ItemStack s : legacyconnector.v1_6_4.facade.net.minecraftforge.oredict.OreDictionary.mcc$legacy$getOres(name)) out.add(Ids.itemId(s.getItem()));
        return out;
    }

    /** A mod that walks the recipes leaves the places empty for the next one that looks there. */
    @Test
    void aWalkOverTheRecipesShowsNothingLater() {
        legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.registerOre("laterNumbers", legacyconnector.v1_7_10.net.minecraft.init.Blocks.quartz_ore);
        legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.registerOre("laterNumbers", legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_ore);
        for (String version : new String[] {"1.4.7", "1.5.2"}) {
            Ids.enter(version, null);
            var made = made();
            assertTrue(made.contains(54), version + ": the chest");
            boolean old = version.equals("1.4.7");
            assertEquals(!old, made.contains(404), version + ": the comparator");
            assertTrue(!made.contains(170) && !made.contains(159), version);
            assertEquals(!old, smelted().contains(153), version + ": quartz ore");
            assertTrue(smelted().contains(15), version + ": iron ore");
            assertEquals(old ? java.util.Set.of(14) : java.util.Set.of(14, 153), ores("laterNumbers"));
            for (int id : old ? new int[] {146, 150, 153, 154, 158, 404, 406} : new int[] {159, 170, 172}) assertTrue(empty(id), version + ": " + id);
        }
        Ids.enter("1.6.4", null);
        assertTrue(made().containsAll(java.util.List.of(54, 404, 170)), "1.6.4 had them all");
        assertSame(legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList(), recipes());
        assertTrue(smelted().contains(153));
        assertEquals(java.util.Set.of(14, 153), ores("laterNumbers"));
    }

    /** Railcraft 5.0.0 for 1.2.5 reads the number of what every recipe makes. */
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void everyRecipeOf125HasAResult() {
        assertTrue(Ids.beforeSpecialRecipes("1.2.5") && Ids.beforeSpecialRecipes("1.3.2") && Ids.beforeSpecialRecipes("1.0"));
        assertTrue(!Ids.beforeSpecialRecipes("1.4.7") && !Ids.beforeSpecialRecipes("1.5.2") && !Ids.beforeSpecialRecipes("1.12.2") && !Ids.beforeSpecialRecipes(null));
        Ids.enter("1.4.7", null);
        var manager = legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.getInstance();
        java.util.List all = manager.getRecipeList();
        boolean[] hiding = {true};
        java.util.List old = manager.mcc$recipeList("1.4.7", true, () -> hiding[0], stack -> Ids.lacks("1.4.7", stack));
        java.util.List newer = manager.mcc$recipeList("1.4.7", false, () -> hiding[0], stack -> Ids.lacks("1.4.7", stack));
        int none = 0, nothing = 0;
        for (Object o : newer) if (((legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe) o).getRecipeOutput() == null) none++;
        assertTrue(none > 0, "1.4.7 had recipes without a result");
        for (boolean hide : new boolean[] {true, false}) {
            hiding[0] = hide;
            assertEquals(all.size(), old.size());
            for (Object o : old) {
                ItemStack made = ((legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe) o).getRecipeOutput();
                assertNotNull(made);
                if (legacyconnector.v1_6_4.facade.net.minecraft.item.ItemStack.mcc$get$itemID(made) == 0) nothing++;
            }
            assertTrue(nothing > 0);
        }
        var later = new legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes(new ItemStack(Ids.item(404)), new java.util.ArrayList<>());
        old.add(later);
        hiding[0] = true;
        assertTrue(old.contains(later), "hiding again, as after a world was left");
        old.remove(later);
        assertTrue(!all.contains(later));
    }

    /** What a mod adds stands at the end of its list and of everybody's; what it takes out is gone from both. */
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void aChangeOfTheListReachesTheWholeOne() {
        Ids.enter("1.4.7", null);
        java.util.List all = legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.getInstance().getRecipeList(), list = recipes();
        assertSame(list, recipes());
        assertEquals(all.size(), list.size());
        var own = new legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes(new ItemStack(Ids.item(280)), new java.util.ArrayList<>(java.util.List.of(new ItemStack(Ids.item(404)))));
        list.add(own);
        assertSame(own, list.get(list.size() - 1), "its own recipe is never hidden");
        assertSame(own, all.get(all.size() - 1));
        for (var it = list.iterator(); it.hasNext();) if (it.next() == own) it.remove();
        assertTrue(!all.contains(own) && !list.contains(own));
        assertEquals(all.size(), list.size());
    }

    /** A recipe made with a shortened list takes every stack of the name. */
    @Test
    void aShortenedOreListKeepsItsName() {
        Ids.enter("1.4.7", null);
        legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.registerOre("laterNumbersName", legacyconnector.v1_7_10.net.minecraft.init.Blocks.quartz_ore);
        legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.registerOre("laterNumbersName", legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_ore);
        var some = legacyconnector.v1_6_4.facade.net.minecraftforge.oredict.OreDictionary.mcc$legacy$getOres("laterNumbersName");
        assertEquals(1, some.size());
        assertEquals("laterNumbersName", legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$wholeName(some));
        assertNull(legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$wholeName(legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres("laterNumbersName")));
    }

    /** A jar's main class, in a loader of its own. */
    public static final class Main {}

    private static final class Own extends ClassLoader {
        Own() {
            super(LaterNumbersTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.equals(Main.class.getName())) return super.loadClass(name, resolve);
            Class<?> known = findLoadedClass(name);
            if (known != null) return known;
            try (var in = LaterNumbersTest.class.getResourceAsStream("LaterNumbersTest$Main.class")) {
                byte[] bytes = in.readAllBytes();
                return defineClass(name, bytes, 0, bytes.length);
            } catch (java.io.IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }

    /** The release is known before the mod's constructor runs: a 1.3.2 mod is no 1.4.7 one there either. */
    @Test
    void aModFor132EndsTheListsThereFromItsConstructorOn() {
        var meta = new com.google.gson.JsonObject();
        meta.addProperty("modernId", "test_132");
        meta.addProperty("sourceVersion", "1.3.2");
        var mod = new org.kylebeep.legacyconnector.core.LegacyModRecord("1.4.7", "test_132", Main.class.getName(), null, null, meta);
        org.kylebeep.legacyconnector.v1_7_10.Platform1710Access.knowVersion(mod, new Own());
        String previous = Ids.enter("1.4.7", null);
        try {
            assertEquals("1.3.2", Ids.newest("1.4.7"));
            assertNotNull(Ids.blocksList()[136]);
            assertNotNull(Ids.itemsList()[388]);
            for (int id : new int[] {137, 145, 389, 403}) assertTrue(empty(id), "1.3.2: " + id);
        } finally {
            Ids.leave(previous);
        }
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe making(java.util.List<?> list, int id) {
        for (Object o : list) {
            var recipe = (legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe) o;
            ItemStack made = recipe.getRecipeOutput();
            if (made != null && made.getItem() == Ids.item(id)) return recipe;
        }
        return null;
    }

    private static java.util.List<?> shown(legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager manager, boolean results) {
        return manager.mcc$recipeList("1.4.7", results, () -> true, stack -> Ids.lacks("1.4.7", stack));
    }

    private static boolean nothing(Object recipe) {
        ItemStack made = ((legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe) recipe).getRecipeOutput();
        return made == null || made.getItem() == null;
    }

    @SuppressWarnings("unchecked")
    private static java.util.Set<Object> removed() throws ReflectiveOperationException {
        var field = org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaRecipes1710.class.getDeclaredField("REMOVED");
        field.setAccessible(true);
        return (java.util.Set<Object>) field.get(null);
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes recipeFor(int id) {
        return new legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes(new ItemStack(Ids.item(id)), new java.util.ArrayList<>(java.util.List.of(new ItemStack(Ids.item(280)))));
    }

    /** An old mod that writes on an empty place gets its recipe there, and the recipe it could not see, another mod's or the game's, is lost to nobody. */
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void writingOnAnEmptyPlaceLosesNothingHidden() {
        Ids.enter("1.4.7", null);
        for (boolean results : new boolean[] {true, false}) for (boolean ofGame : new boolean[] {false, true}) {
            String what = (ofGame ? "the game's" : "a mod's") + ", results " + results;
            var manager = new legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager();
            java.util.List all = manager.getRecipeList(), list = shown(manager, results);
            Object theirs = ofGame ? making(all, 404) : recipeFor(404), after = recipeFor(264);
            if (!ofGame) all.add(theirs);
            all.add(after);
            int size = list.size(), at = all.indexOf(theirs), wholeSize = all.size();
            Object empty = list.get(at);
            assertTrue(nothing(empty), what);
            list.replaceAll(r -> r);
            assertEquals(wholeSize, all.size(), what);
            assertSame(theirs, all.get(at), what + ": an empty place put back");

            Object mine = recipeFor(265), mineToo = recipeFor(266);
            int walked = 0;
            for (java.util.ListIterator it = list.listIterator(); it.hasNext(); walked++) if (it.next() == empty) it.set(mine);
            assertEquals(size, walked, what);
            for (int round = 0; round < 2; round++) {
                assertSame(theirs, all.get(at), what + ": still on its place");
                assertEquals(wholeSize + 1 + round, all.size(), what);
                assertSame(mine, list.get(at), what + ": where the mod wrote it");
                assertEquals(at, list.lastIndexOf(mine), what + ": and only there");
                assertEquals(size + round, list.size(), what);
                assertSame(after, list.get(list.indexOf(after)), what);
                if (round == 0) all.add(recipeFor(263)); // registered another way: the list is made anew
            }
            assertSame(mine, list.set(at, mineToo), what);
            assertTrue(!all.contains(mine) && all.contains(mineToo) && all.get(at) == theirs, what);
            assertSame(mineToo, list.get(at), what);
            assertSame(mineToo, list.remove(at), what);
            assertTrue(!all.contains(mineToo) && !list.contains(mineToo), what);
            assertSame(theirs, all.get(at), what + ": after the other was taken out");
            assertEquals(size, list.size(), what + ": its place is gone");
            assertTrue(list.contains(after), what);
        }
    }

    /** A recipe a mod writes in the place of another is handed to the game like one it adds, and every list shows it there. */
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void aRecipeWrittenOverAnotherIsCrafted() throws Exception {
        Ids.enter("1.4.7", null);
        var field = legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.class.getDeclaredField("bridged");
        field.setAccessible(true);
        var game = (java.util.Set<?>) field.get(legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.getInstance());
        var manager = new legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager();
        java.util.List all = manager.getRecipeList(), list = shown(manager, true);
        Object before = recipeFor(264), over = recipeFor(265), again = recipeFor(266);
        all.add(before);
        int at = list.indexOf(before);
        assertSame(before, list.set(at, over));
        assertTrue(game.contains(over), "written through the list of an old release");
        assertSame(over, all.get(at));
        assertSame(over, all.set(at, again));
        assertTrue(game.contains(again), "written through the whole list");
        assertSame(again, list.get(at));
        assertTrue(!all.contains(before) && !all.contains(over));
    }

    /** One recipe written on several empty places, and the list sorted afterwards: as many entries as before, nothing hidden is lost. */
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void oneRecipeOnManyEmptyPlaces() {
        Ids.enter("1.4.7", null);
        var manager = new legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager();
        java.util.List all = manager.getRecipeList(), list = shown(manager, true);
        Object one = recipeFor(404), two = recipeFor(406), blank = recipeFor(265);
        all.add(one);
        all.add(two);
        int a = all.indexOf(one), b = all.indexOf(two), size = list.size();
        list.set(a, blank);
        list.set(b, blank);
        all.add(recipeFor(263));
        assertEquals(size + 1, list.size());
        assertSame(blank, list.get(a));
        assertSame(blank, list.get(b));
        list.sort((x, y) -> 0);
        assertEquals(size + 1, list.size());
        assertTrue(all.contains(one) && all.contains(two));
        assertEquals(2, list.stream().filter(r -> r == blank).count());
    }

    /** What is taken out or replaced by its index is the entry the mod saw there, also when the list was made anew since. */
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void aChangeByIndexMeetsTheEntrySeen() {
        Ids.enter("1.4.7", null);
        var manager = new legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager();
        java.util.List all = manager.getRecipeList(), list = shown(manager, false);
        Object first = recipeFor(263), second = recipeFor(264), third = recipeFor(265), last = recipeFor(266), other = recipeFor(280);
        for (Object o : new Object[] {first, second, third, last}) all.add(o);
        int at = list.indexOf(second);
        all.remove(first);
        assertSame(second, list.remove(at));
        assertTrue(!all.contains(second) && all.contains(third) && all.contains(last));
        at = list.indexOf(third);
        all.add(at - 1, first);
        assertSame(third, list.set(at, other));
        assertTrue(!all.contains(third) && all.contains(first) && all.contains(last) && all.contains(other));
    }

    /** A mod that takes out every recipe without a result takes none its game did not have; one of its game's is gone for everybody. */
    @Test
    void whatIsHiddenCannotBeTakenOut() throws Exception {
        Ids.enter("1.4.7", null);
        var removed = removed();
        var was = java.util.Set.copyOf(removed);
        try {
            for (boolean results : new boolean[] {true, false}) {
                var manager = new legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager();
                java.util.List<?> all = manager.getRecipeList(), list = shown(manager, results);
                var comparator = making(all, 404);
                var chest = making(all, 54);
                assertNotNull(comparator);
                assertNull(making(list, 404));
                int before = all.size(), empty = 0;
                for (Object o : list) if (nothing(o)) empty++;
                assertTrue(empty > 0);
                if (results) {
                    assertTrue(list.removeIf(LaterNumbersTest::nothing));
                    assertEquals(before, all.size());
                    assertEquals(was, removed);
                } else {
                    for (var it = list.iterator(); it.hasNext();) if (nothing(it.next())) it.remove();
                }
                assertSame(comparator, making(all, 404), "the comparator stays");
                for (Object o : list) assertTrue(!nothing(o));
                int whole = all.size(), part = list.size();
                assertSame(chest, making(list, 54), "the places after the gaps still fit");
                assertTrue(list.remove(chest));
                assertNull(making(all, 54));
                assertEquals(whole - 1, all.size());
                assertEquals(part - 1, list.size());
                assertEquals(java.util.List.of(), list.stream().filter(o -> !all.contains(o)).toList());
                removed.retainAll(was);
            }
        } finally {
            removed.retainAll(was);
        }
    }

    /** A mod copies its list, leaves one recipe out and writes the copy into the manager: the hidden ones are not taken for left out. */
    @Test
    void aCopyOfTheListLosesNothingHidden() throws Exception {
        Ids.enter("1.4.7", null);
        var field = legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager.class.getDeclaredField("recipes");
        field.setAccessible(true);
        var removed = removed();
        var was = java.util.Set.copyOf(removed);
        try {
            for (boolean withPlaces : new boolean[] {true, false}) {
                var manager = new legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager();
                manager.getRecipeList();
                java.util.List<Object> copy = new java.util.ArrayList<>(shown(manager, false));
                copy.remove(making(copy, 54));
                if (!withPlaces) copy.removeIf(LaterNumbersTest::nothing);
                field.set(manager, copy);
                assertSame(copy, manager.getRecipeList());
                var gone = new java.util.HashSet<>(removed);
                gone.removeAll(was);
                assertEquals(!withPlaces, making(copy, 404) == null);
                assertTrue(gone.contains(net.minecraft.resources.ResourceLocation.withDefaultNamespace("chest")), "the chest was left out");
                for (String later : new String[] {"comparator", "hay_block", "hopper", "quartz_block"}) {
                    assertTrue(!gone.contains(net.minecraft.resources.ResourceLocation.withDefaultNamespace(later)), later);
                }
                removed.retainAll(was);
            }
            // the list itself written back is no list of the mod's own
            var manager = new legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager();
            var all = manager.getRecipeList();
            field.set(manager, shown(manager, false));
            assertSame(all, manager.getRecipeList());
            assertEquals(was, removed);
        } finally {
            removed.retainAll(was);
        }
    }

    /** Mods of two releases that ask in turn each keep the list they got, and every one of them counts as the game's. */
    @Test
    void eachReleaseKeepsItsList() {
        Ids.enter("1.4.7", null);
        var manager = new legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager();
        var old = shown(manager, true);
        var newer = shown(manager, false);
        assertNotEquals(System.identityHashCode(old), System.identityHashCode(newer));
        assertSame(old, shown(manager, true));
        assertSame(newer, shown(manager, false));
        assertTrue(manager.mcc$isGames(old) && manager.mcc$isGames(newer) && manager.mcc$isGames(manager.getRecipeList()));
        assertTrue(!manager.mcc$isGames(new java.util.ArrayList<>(old)) && !manager.mcc$isGames(null));
    }

    /** The list a mod keeps has what is registered later, and what it takes out is out for everybody; in a world it has every stack. */
    @Test
    void aShortenedOreListIsLive() {
        Ids.enter("1.4.7", null);
        String name = "laterNumbersLive";
        legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.registerOre(name, legacyconnector.v1_7_10.net.minecraft.init.Blocks.quartz_ore);
        var whole = legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOres(name);
        boolean[] hiding = {true};
        var some = legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$ofTheTime(whole, "test", () -> hiding[0], stack -> Ids.lacks("1.4.7", stack));
        assertSame(some, legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$ofTheTime(whole, "test", () -> true, stack -> false));
        assertEquals(0, some.size());
        legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.registerOre(name, legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_ore);
        legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.registerOre(name, legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore);
        assertEquals(java.util.List.of(whole.get(1), whole.get(2)), java.util.List.copyOf(some));
        assertEquals(name, legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.oreNameOf(some));
        hiding[0] = false;
        assertEquals(3, some.size());
        assertEquals(name, legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.mcc$wholeName(some));
        hiding[0] = true;
        assertEquals(2, some.size());
        org.junit.jupiter.api.Assertions.assertThrows(UnsupportedOperationException.class, () -> some.remove(0), "no older mod is loaded here: Forge's view refuses it");
    }
}
