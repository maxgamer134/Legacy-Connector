package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.com.mojang.realmsclient.util.Pair;
import legacyconnector.v1_7_10.cpw.mods.fml.common.DummyModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.FMLContainerHolder;
import legacyconnector.v1_7_10.cpw.mods.fml.common.InjectedModContainer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.ModMetadata;
import legacyconnector.v1_7_10.net.minecraft.client.gui.GuiSelectWorld;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.pathfinding.PathFinder;
import legacyconnector.v1_7_10.net.minecraft.util.LongHashMap;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.storage.SaveFormatComparator;
import legacyconnector.v1_7_10.net.minecraft.world.storage.SaveFormatOld;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Members of the game and of FML that 1.7.10 mods call and the layer answered with nothing. */
class CalledMembers1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** A mod's walk through the table: the chain of the key's place holds the entry. */
    private static Object walk(LongHashMap map, long key) {
        LongHashMap.Entry[] table = map.hashArray;
        LongHashMap.Entry e = table[LongHashMap.getHashIndex(LongHashMap.getHashedKey(key), table.length)];
        while (e != null && e.key != key) e = e.nextEntry;
        return e == null ? null : e.getValue();
    }

    @Test
    void theLongMapHasItsTable() {
        LongHashMap map = new LongHashMap();
        assertEquals(16, map.hashArray.length);
        Map<Long, Object> expected = new HashMap<>();
        Random random = new Random(7);
        for (int i = 0; i < 20000; i++) {
            long key = (long) (random.nextInt(60) - 30) << 32 | random.nextInt(60) - 30 & 0xFFFFFFFFL;
            if (random.nextInt(3) == 0) {
                assertEquals(expected.remove(key), map.remove(key));
            } else {
                map.add(key, i);
                expected.put(key, i);
            }
            assertEquals(expected.size(), map.getNumHashElements());
        }
        assertTrue(map.hashArray.length > 16);
        expected.forEach((key, value) -> {
            assertEquals(value, map.getValueByKey(key));
            assertEquals(value, walk(map, key));
            assertTrue(map.containsItem(key));
        });
        assertNull(map.getValueByKey(1L << 50));
        assertFalse(map.containsItem(1L << 50));
        map.add(5, null);
        assertTrue(map.containsItem(5), "a null value is kept");
    }

    /** 1.7.10 doubled the table with the 13th key. */
    @Test
    void theTableGrowsWhereItDid() {
        LongHashMap map = new LongHashMap();
        for (int i = 0; i < 12; i++) map.add(i, i);
        assertEquals(16, map.hashArray.length);
        map.add(12, 12);
        assertEquals(32, map.hashArray.length);
        assertEquals("5=5", map.getEntry(5).toString());
    }

    private static final class Core extends DummyModContainer {
        Core() {
            super(new ModMetadata());
            getMetadata().modId = "core";
            getMetadata().name = "Core";
            getMetadata().version = "3";
        }
    }

    @Test
    void anInjectedContainerWrapsTheCoremods() {
        Core core = new Core();
        var wrapped = new InjectedModContainer(core, new File("core.jar"));
        assertSame(core, wrapped.wrappedContainer);
        assertEquals("core", wrapped.getModId());
        assertEquals("Core", wrapped.getName());
        assertEquals("3", wrapped.getVersion());
        assertEquals(new File("core.jar"), wrapped.getSource());
        assertEquals(new File("minecraft.jar"), new InjectedModContainer(core, null).getSource());
        assertSame(core.getMetadata(), wrapped.getMetadata());
        assertTrue(wrapped.isImmutable());
        assertNull(wrapped.getWrappedWorldAccessContainer());
        assertEquals("Wrapped{" + core + "}", wrapped.toString());
    }

    @Test
    void theModPacksSayWhoseTheyAre() {
        assertTrue(FMLContainerHolder.class.isAssignableFrom(legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFileResourcePack.class));
        assertTrue(FMLContainerHolder.class.isAssignableFrom(legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFolderResourcePack.class));
    }

    @Test
    void aPairOfTheRealmsLibrary() {
        var pair = Pair.of("a", 2);
        assertEquals("a", pair.first());
        assertEquals(2, pair.second());
        assertEquals("a-2", pair.mkString("-"));
    }

    public static final class Respawned {
        final List<Object> told = new ArrayList<>();

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void respawned(legacyconnector.v1_7_10.cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
            told.add(event.player);
        }
    }

    @Test
    void aModTellsARespawn() throws ReflectiveOperationException {
        var fml = legacyconnector.v1_7_10.cpw.mods.fml.common.FMLCommonHandler.instance();
        var mod = new Respawned();
        fml.bus().register(mod);
        try {
            var player = Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.class);
            fml.firePlayerRespawnEvent(player);
            assertEquals(1, mod.told.size());
            assertSame(player, mod.told.get(0));
        } finally {
            fml.bus().unregister(mod);
        }
    }

    @Test
    void noCursorIsShownAtFirst() {
        assertNull(legacyconnector.v1_7_10.org.lwjgl.input.Mouse.getNativeCursor());
        assertNull(legacyconnector.v1_12_2.org.lwjgl.input.Mouse.getNativeCursor());
    }

    static final class AskedWorld extends World {
        String asked;

        AskedWorld() {
            super((net.minecraft.world.level.Level) null);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.pathfinding.PathEntity mcc$pathTo(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, double x, double y, double z,
                float distance, boolean passOpenDoors, boolean openDoors, boolean avoidWater, boolean swim) {
            asked = x + " " + y + " " + z + " " + distance + " " + passOpenDoors + openDoors + avoidWater + swim;
            return null;
        }
    }

    @Test
    void aPathToAPlaceInsideABlock() throws ReflectiveOperationException {
        var world = Allocated.of(AskedWorld.class);
        var finder = new PathFinder(world, true, false, true, false);
        finder.createEntityPathTo(Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie.class), 1.25D, 64.0D, -2.75D, 16.0F);
        assertEquals("1.25 64.0 -2.75 16.0 truefalsetruefalse", world.asked);
    }

    /** A slot of its own stack, for a window without a player. */
    private static Slot slot(ItemStack in, int limit) {
        return new Slot(null, 0, 0, 0) {
            @Override
            public ItemStack getStack() {
                return in;
            }

            @Override
            public int getSlotStackLimit() {
                return limit;
            }
        };
    }

    private static int remnant(int kind, int carried, Slot... slots) throws ReflectiveOperationException {
        var gui = new GuiContainer(null) {
            @Override
            public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}
        };
        gui.mcc$setDragSplitting(true, List.of(slots));
        Allocated.set(gui, GuiContainer.class, "dragSplittingLimit", kind);
        Method split = GuiContainer.class.getDeclaredMethod("mcc$split", ItemStack.class);
        split.setAccessible(true);
        split.invoke(gui, new ItemStack(Items.stick, carried));
        var f = GuiContainer.class.getDeclaredField("dragSplittingRemnant");
        f.setAccessible(true);
        return f.getInt(gui);
    }

    @Test
    void whatStaysOnTheCursorWhileDragging() throws ReflectiveOperationException {
        assertEquals(1, remnant(0, 10, slot(null, 64), slot(null, 64), slot(null, 64)));
        assertEquals(7, remnant(1, 10, slot(null, 64), slot(null, 64), slot(null, 64)));
        assertEquals(6, remnant(0, 10, slot(new ItemStack(Items.stick, 63), 64), slot(null, 3)), "one fits, and three in a slot for three");
    }

    private static void world(Path saves, String folder, String name, long played) throws java.io.IOException {
        var data = new net.minecraft.nbt.CompoundTag();
        data.putString("LevelName", name);
        data.putLong("LastPlayed", played);
        var root = new net.minecraft.nbt.CompoundTag();
        root.put("Data", data);
        Files.createDirectories(saves.resolve(folder));
        net.minecraft.nbt.NbtIo.writeCompressed(root, saves.resolve(folder).resolve("level.dat"));
    }

    @Test
    void theWorldListKnowsTheWorlds(@TempDir Path saves) throws Exception {
        world(saves, "old", "Old one", 100);
        world(saves, "new", "New one", 300);
        world(saves, "mid", "", 200);
        var gui = new GuiSelectWorld(null);
        Method read = GuiSelectWorld.class.getDeclaredMethod("mcc$read", legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveFormat.class);
        read.setAccessible(true);
        read.invoke(gui, new SaveFormatOld(saves.toFile()));
        List<?> worlds = GuiSelectWorld.mcc$get$field_146639_s(gui);
        assertEquals(List.of("new", "mid", "old"), worlds.stream().map(w -> ((SaveFormatComparator) w).getFileName()).toList());
        assertEquals(-1, GuiSelectWorld.mcc$get$field_146640_r(gui), "none is chosen");
        Method row = GuiSelectWorld.class.getDeclaredMethod("mcc$row", String.class);
        row.setAccessible(true);
        assertEquals(2, row.invoke(gui, "old"), "the world chosen in the modern screen");
        assertEquals(-1, row.invoke(gui, (Object) null));
        GuiSelectWorld.mcc$set$field_146640_r(gui, 1);
        assertEquals(1, GuiSelectWorld.mcc$get$field_146640_r(gui));
        Method name = GuiSelectWorld.class.getDeclaredMethod("func_146614_d", int.class);
        name.setAccessible(true);
        assertEquals("New one", name.invoke(gui, 0));
    }

    /** A librarian picks from this list; a mod's enchantment is on it only when the mod adds it. */
    @Test
    void anEnchantmentAddedToTheBookListIsListed() {
        var enchantment = legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.protection;
        var listed = legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.enchantmentsBookList;
        var before = java.util.Arrays.stream(listed).filter(e -> e != enchantment).toArray(legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment[]::new);
        try {
            legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.enchantmentsBookList = before;
            legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.addToBookList(enchantment);
            var after = legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.enchantmentsBookList;
            assertEquals(before.length + 1, after.length);
            assertSame(enchantment, after[before.length]);
        } finally {
            legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment.enchantmentsBookList = listed;
        }
    }
}
