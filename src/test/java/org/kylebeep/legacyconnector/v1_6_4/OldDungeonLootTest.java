package org.kylebeep.legacyconnector.v1_6_4;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_6_4.net.minecraft.src.forge.MinecraftForge;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.WeightedRandomChestContent;
import legacyconnector.v1_7_10.net.minecraftforge.common.ChestGenHooks;
import legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.EmptyLootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.v1_6_4.bridge.OldDungeons;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ChestLootBridge1710;

/**
 * What mods of 1.0 to 1.6.4 put into the dungeons' chests. Eight draws came from one list of the game's and the mods' items, and the game's weighed 8.61
 * together up to 1.2.5, 851 in 1.3.2, 961 in 1.4.7 and 1.5.2 and 120 from 1.6 on (read from each Forge).
 */
@org.junit.jupiter.api.extension.ExtendWith(NumberTablesReset.class)
class OldDungeonLootTest {
    private static final String DUNGEON = ChestGenHooks.DUNGEON_CHEST;
    private List<WeightedRandomChestContent> kept;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @SuppressWarnings("unchecked")
    private static List<WeightedRandomChestContent> live() throws Exception {
        var f = ChestGenHooks.class.getDeclaredField("contents");
        f.setAccessible(true);
        return (List<WeightedRandomChestContent>) f.get(ChestGenHooks.getInfo(DUNGEON));
    }

    @BeforeEach
    void keep() throws Exception {
        kept = new ArrayList<>(live());
    }

    @AfterEach
    void restore() throws Exception {
        live().clear();
        live().addAll(kept);
        var gone = ChestGenHooks.class.getDeclaredField("mcc$oldGone");
        gone.setAccessible(true);
        ((java.util.Set<?>) gone.get(ChestGenHooks.getInfo(DUNGEON))).clear();
        ChestGenHooks.getInfo(DUNGEON).setMin(8);
        ChestGenHooks.getInfo(DUNGEON).setMax(8);
    }

    private static ItemStack star() {
        return new ItemStack(Items.nether_star);
    }

    /** The stacks of an item a chest held in the old game: the share of the draws, less those a later draw put another stack on. */
    private static double oldGame(double weight, double game, int draws) {
        return 27 * (1 - Math.pow(1 - 1 / 27.0, draws)) * weight / (game + weight);
    }

    private static Object read(Class<?> in, String name, Object of) throws ReflectiveOperationException {
        var f = in.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    /** The stacks of mods' items a world's dungeon chest gets, by the numbers of the pools. */
    private static double perChest() throws Exception {
        double sum = 0;
        for (LootPool pool : ChestLootBridge1710.pools(DUNGEON, VanillaRegistries.createLookup())) {
            double items = 0, all = 0;
            for (Object e : (List<?>) read(LootPool.class, "entries", pool)) {
                int weight = (int) read(LootPoolSingletonContainer.class, "weight", e);
                all += weight;
                if (!(e instanceof EmptyLootItem)) items += weight;
            }
            sum += ((ConstantValue) read(LootPool.class, "rolls", pool)).value() * items / all;
        }
        return sum;
    }

    /** The caller as a class of a mod of that version. */
    @SuppressWarnings("unchecked")
    private static Object asMod(String version, Object... args) throws Exception {
        String name = "testmod152.DungeonCaller";
        var loader = new ClassLoader(OldDungeonLootTest.class.getClassLoader()) {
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
        Ids.markRelease(version, loader, null);
        Ids.leave(Ids.enter(version.equals("1.3.2") ? "1.4.7" : version, loader));
        return ((java.util.function.Function<Object[], Object>) loader.loadClass(name).getConstructor().newInstance()).apply(args);
    }

    @Test
    void aModOf125() throws Exception {
        for (float chance : new float[] {1, 0.5F, 0.1F, 0.01F}) {
            MinecraftForge.addDungeonLoot(star(), chance);
            assertEquals(oldGame(chance, 8.61, 8), perChest(), 0.001, "chance " + chance);
            assertEquals(chance, MinecraftForge.removeDungeonLoot(star()), 0.0001F, "what it was removed with");
            assertEquals(0, perChest(), "removed");
        }
    }

    @Test
    void theSameItemAgainAddsUp() throws Exception {
        assertEquals(1, MinecraftForge.addDungeonLoot(star(), 1, 1, 3));
        assertEquals(1.5F, MinecraftForge.addDungeonLoot(star(), 0.5F, 1, 3), 0.0001F);
        assertEquals(oldGame(1.5, 8.61, 8), perChest(), 0.001);
        assertEquals(1, MinecraftForge.addDungeonLoot(star(), 1, 1, 2), "another amount is another entry");
        assertEquals(1, MinecraftForge.removeDungeonLoot(star(), 1, 2), 0.0001F);
        assertEquals(oldGame(1.5, 8.61, 8), perChest(), 0.001);
        assertEquals(1.1F, MinecraftForge.addDungeonLoot(new ItemStack(Items.saddle), 0.1F, 1, 1), 0.0001F, "on top of the game's own");
    }

    /** Without counts one of the item comes, whatever the size of the stack given. */
    @Test
    void withoutCountsOneComes() throws Exception {
        MinecraftForge.addDungeonLoot(new ItemStack(Items.nether_star, 16), 1);
        asMod("1.4.7", "addDungeonLoot", new ItemStack(Items.nether_star, 16), 100);
        var added = ChestGenHooks.getInfo(DUNGEON).mcc$contents();
        assertEquals(2, added.size());
        for (var c : added) {
            assertEquals(1, c.theMinimumChanceToGenerateItem);
            assertEquals(1, c.theMaximumChanceToGenerateItem);
        }
    }

    @Test
    void aModOf147And152() throws Exception {
        for (String[] call : new String[][] {{"1.4.7", "addItem"}, {"1.5.2", "addItem"}, {"1.5.2", "infoAddItem"}}) {
            for (int weight : new int[] {100, 10, 1}) {
                asMod(call[0], call[1], DUNGEON, star(), weight);
                assertEquals(oldGame(weight, 961, 8), perChest(), 0.001, call[0] + " " + call[1] + " " + weight);
                ChestGenHooks.removeItem(DUNGEON, star());
            }
        }
        asMod("1.4.7", "addDungeonLoot", star(), 100);
        assertEquals(oldGame(100, 961, 8), perChest(), 0.001, "DungeonHooks");
        DungeonHooks.removeDungeonLoot(star());
        assertEquals(0, perChest());
        DungeonHooks.addDungeonLoot(star(), 100, 1, 1);
        assertEquals(oldGame(100, 961, 8), perChest(), 0.001, "DungeonHooks exist for 1.4.7 and older only");
    }

    /** Each version's own items weigh what its additions count beside. */
    @Test
    void theGamesListOfEachVersion() {
        Object[][] lists = {{"1.0", 8610, 12}, {"1.1", 8610, 12}, {"1.2.5", 8610, 12}, {"1.3.2", 851, 12}, {"1.4.7", 961, 13}, {"1.5.2", 961, 13}};
        for (Object[] l : lists) {
            int total = OldDungeons.total((String) l[0]), sum = 0;
            var items = OldDungeons.game(total);
            for (var i : items) sum += i.itemWeight;
            assertEquals(l[1], total, (String) l[0]);
            assertEquals(l[1], sum, l[0] + ": the items together");
            assertEquals(l[2], items.length, (String) l[0]);
        }
        assertEquals(120, OldDungeons.total("1.6.4"));
    }

    /** Hosted as 1.4.7, with its own list all the same, in its phases or out of them. */
    @Test
    void aModOf132() throws Exception {
        asMod("1.3.2", "addDungeonLoot", star(), 100);
        assertEquals(oldGame(100, 851, 8), perChest(), 0.001);
    }

    /** 1.7.10's list has none to tell it by. */
    @Test
    void cocoaBeansAreTakenOutToo() throws Exception {
        assertEquals(1, MinecraftForge.removeDungeonLoot(new ItemStack(Items.dye, 1, 3)), 0.0001F);
        assertEquals(0, MinecraftForge.removeDungeonLoot(new ItemStack(Items.dye, 1, 3)), 0.0001F);
        assertTrue(java.util.Arrays.stream((WeightedRandomChestContent[]) asMod("1.5.2", "getItems", DUNGEON)).noneMatch(i -> i.theItemId.getItem() == Items.dye));
    }

    /** Taken out and put back rarer: a tenth of the 100 bread had in 1.5.2, so a tenth of what it has in the modern table. */
    @Test
    void anItemPutBackRarerIsRarer() throws Exception {
        ChestGenHooks.removeItem(DUNGEON, new ItemStack(Items.bread));
        asMod("1.5.2", "addItem", DUNGEON, new ItemStack(Items.bread), 10);
        assertEquals(0, perChest());
        var changed = ChestGenHooks.getInfo(DUNGEON).mcc$changes().changed();
        assertEquals(1, changed.size());
        assertEquals(0.1, changed.get(0).share(), 1.0E-9);
        assertEquals(List.of(), changed.get(0).back());
    }

    /** One object added by mods of two versions counts for each by its own list. */
    @Test
    void oneObjectOfTwoVersions() throws Exception {
        var shared = new WeightedRandomChestContent(star(), 1, 1, 10);
        ChestGenHooks.getInfo(DUNGEON).mcc$add(shared, 961);
        ChestGenHooks.addItem(DUNGEON, shared);
        assertEquals(oldGame(10, 961, 8) + oldGame(10, 120, 8), perChest(), 0.001);
    }

    /** The other chests had a few items less: weights together as read from 1.4.7, 1.5.2, 1.6.4 and 1.7.10. */
    @Test
    void theOtherChests() throws Exception {
        Object[][] chests = {{ChestGenHooks.MINESHAFT_CORRIDOR, 76, 80, 80}, {ChestGenHooks.PYRAMID_DESERT_CHEST, 67, 73, 73}, {ChestGenHooks.PYRAMID_JUNGLE_CHEST, 67, 73, 73},
                {ChestGenHooks.PYRAMID_JUNGLE_DISPENSER, 30, 30, 30}, {ChestGenHooks.STRONGHOLD_CORRIDOR, 95, 99, 99}, {ChestGenHooks.STRONGHOLD_LIBRARY, 44, 44, 44},
                {ChestGenHooks.STRONGHOLD_CROSSING, 62, 62, 62}, {ChestGenHooks.VILLAGE_BLACKSMITH, 88, 94, 94}, {ChestGenHooks.BONUS_CHEST, 54, 54, 64}};
        String[] versions = {"1.5.2", "1.6.4"};
        for (Object[] chest : chests) {
            String category = (String) chest[0];
            var info = ChestGenHooks.getInfo(category);
            for (int v = 0; v < 2; v++) {
                asMod(versions[v], "addItem", category, star(), 7);
                var added = info.mcc$contents();
                assertEquals(1, added.size(), category);
                assertEquals(chest[v + 1], info.mcc$total(added.get(0)), category + " " + versions[v]);
                info.removeItem(star());
            }
            ChestGenHooks.addItem(category, new WeightedRandomChestContent(star(), 1, 1, 7));
            assertEquals(chest[3], info.mcc$total(info.mcc$contents().get(0)), category);
            info.removeItem(star());
        }
    }

    /** Two of one version share its list. */
    @Test
    void twoItemsOfOneVersion() throws Exception {
        asMod("1.5.2", "addItem", DUNGEON, star(), 100);
        asMod("1.4.7", "addItem", DUNGEON, new ItemStack(Items.emerald), 100);
        assertEquals(oldGame(200, 961, 8), perChest(), 0.001);
        assertEquals(1, ChestLootBridge1710.pools(DUNGEON, VanillaRegistries.createLookup()).size());
    }

    /** From 1.6 on the weights are 1.7.10's; another chest's list is read as it was written. */
    @Test
    void aModOf164AndOtherChests() throws Exception {
        asMod("1.6.4", "addItem", DUNGEON, star(), 10);
        assertEquals(oldGame(10, 120, 8), perChest(), 0.001);
        asMod("1.5.2", "addItem", DUNGEON, star(), 100);
        assertEquals(oldGame(10, 120, 8) + oldGame(100, 961, 8), perChest(), 0.001, "each by its own version's list");
        asMod("1.5.2", "addItem", ChestGenHooks.VILLAGE_BLACKSMITH, star(), 100);
        try {
            var items = ChestGenHooks.getItems(ChestGenHooks.VILLAGE_BLACKSMITH, new Random(1));
            assertEquals(100, items[items.length - 1].itemWeight);
        } finally {
            ChestGenHooks.removeItem(ChestGenHooks.VILLAGE_BLACKSMITH, star());
        }
    }

    @Test
    void theNumberOfDraws() throws Exception {
        MinecraftForge.addDungeonLoot(star(), 1);
        for (int tries : new int[] {3, 20}) {
            MinecraftForge.setDungeonLootTries(tries);
            assertEquals(tries, MinecraftForge.getDungeonLootTries());
            assertEquals(oldGame(1, 8.61, tries), perChest(), 0.001);
            DungeonHooks.setDungeonLootTries(tries + 1);
            assertEquals(tries + 1, DungeonHooks.getDungeonLootTries());
            assertEquals(oldGame(1, 8.61, tries + 1), perChest(), 0.001);
        }
    }

    /** A mod that draws from the list itself: the game's items of its version with its own among them. */
    @Test
    void aModDrawsFromTheListOfItsVersion() throws Exception {
        MinecraftForge.addDungeonLoot(star(), 1);
        assertEquals(1 / 9.61, share(MinecraftForge::getRandomDungeonLoot), 0.01);
        MinecraftForge.removeDungeonLoot(star());
        DungeonHooks.addDungeonLoot(star(), 100);
        assertEquals(100 / 1061.0, share(DungeonHooks::getRandomDungeonLoot), 0.01);
        var items = (WeightedRandomChestContent[]) asMod("1.5.2", "getItems", DUNGEON);
        int sum = 0;
        for (var i : items) sum += i.itemWeight;
        assertEquals(14, items.length);
        assertEquals(1061, sum);
        assertTrue(java.util.Arrays.stream(items).noneMatch(i -> i.theItemId.getItem() == Items.name_tag), "1.6 brought it");
        // a 1.7.10 mod reads 1.7.10's list, where the same item is as common beside the game's
        items = ChestGenHooks.getItems(DUNGEON, new Random(1));
        assertEquals(17, items.length);
        assertEquals(12, items[16].itemWeight);
    }

    @Test
    void anItemOfTheGameTakenOutStaysOut() throws Exception {
        assertEquals(1, MinecraftForge.removeDungeonLoot(new ItemStack(Items.saddle)), 0.0001F);
        assertTrue(java.util.Arrays.stream((WeightedRandomChestContent[]) asMod("1.5.2", "getItems", DUNGEON)).noneMatch(i -> i.theItemId.getItem() == Items.saddle));
        MinecraftForge.addDungeonLoot(new ItemStack(Items.saddle), 1);
        assertEquals(0, perChest(), "put back as it was: the modern table has it");
    }

    private static double share(java.util.function.Function<Random, ItemStack> draw) {
        var random = new Random(5);
        int stars = 0;
        for (int i = 0; i < 20_000; i++) if (draw.apply(random).getItem() == Items.nether_star) stars++;
        return stars / 20_000.0;
    }

    /** 1.2.5 and older counted Skeleton 1, Zombie 2, Spider 1; later ones 100, 200, 100. */
    @Test
    void theMobsOfADungeon() {
        try {
            assertEquals(0.5F, MinecraftForge.addDungeonMob("Blaze", 0.5F));
            assertEquals(0.75F, MinecraftForge.addDungeonMob("Blaze", 0.25F));
            var random = new Random(5);
            int blazes = 0;
            for (int i = 0; i < 20_000; i++) if (MinecraftForge.getRandomDungeonMob(random).equals("Blaze")) blazes++;
            assertEquals(0.75 / 4.75, blazes / 20_000.0, 0.01);
            assertThrows(IllegalArgumentException.class, () -> MinecraftForge.addDungeonMob("Blaze", 0));
        } finally {
            assertEquals(0.75F, MinecraftForge.removeDungeonMob("Blaze"));
        }
    }
}
