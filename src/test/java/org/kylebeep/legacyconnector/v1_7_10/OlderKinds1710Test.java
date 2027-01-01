package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockSand;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.NumberTablesReset;

/** What a block or item of a mod for 1.6.4 and older inherits: what the class had then, not the kinds 1.7 added. A 1.7.10 mod's beside it keeps 1.7.10's. */
@ExtendWith(NumberTablesReset.class)
class OlderKinds1710Test {
    private static final List<String> OLD = List.of("1.6.4", "1.5.2", "1.4.7");

    @BeforeAll
    static void openRegistries() {
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        if (net.minecraft.core.registries.BuiltInRegistries.ITEM instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    /** The class as a mod of {@code version} has it, in a class loader of its own; null: as a 1.7.10 mod. */
    private static Class<?> type(String version, String name) throws Exception {
        var loader = new ClassLoader(OlderKinds1710Test.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String n, boolean resolve) throws ClassNotFoundException {
                if (!n.startsWith("testmod1710.OlderKinds1710")) return super.loadClass(n, resolve);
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
        if (version != null) Ids.leave(Ids.enter(version, loader));
        return loader.loadClass("testmod1710.OlderKinds1710$" + name);
    }

    private static Object make(String version, String name) throws Exception {
        return type(version, name).getConstructor().newInstance();
    }

    private static int kinds(Object block) {
        List<Object> list = new ArrayList<>();
        ((Block) block).getSubBlocks(new Item(), null, list);
        for (int i = 0; i < list.size(); i++) assertNotNull(list.get(i));
        return list.size();
    }

    /** The names the block registers, and what it then shows for a metadata value. */
    private static List<String> registers(Object block) {
        List<String> names = new ArrayList<>();
        ((Block) block).registerBlockIcons(register(names));
        return names;
    }

    private static IIconRegister register(List<String> names) {
        return name -> {
            names.add(name);
            return (IIcon) java.lang.reflect.Proxy.newProxyInstance(OlderKinds1710Test.class.getClassLoader(), new Class<?>[] {IIcon.class},
                    (self, method, args) -> method.getName().equals("getIconName") ? name : method.getName().equals("hashCode") ? (Object) System.identityHashCode(self)
                            : method.getName().equals("equals") ? (Object) (self == args[0]) : null);
        };
    }

    private static String shows(Object block, int meta) {
        return ((Block) block).getIcon(2, meta).getIconName();
    }

    @Test
    void oneSandOneFlowerOneDirt() throws Exception {
        for (String version : OLD) {
            for (String name : List.of("Sand", "Flower", "Dirt")) {
                Block block = (Block) make(version, name);
                assertEquals(0, block.damageDropped(1), version + " " + name);
                assertEquals(1, kinds(block), version + " " + name);
            }
        }
        for (String name : List.of("Sand", "Flower", "Dirt")) {
            Block block = (Block) make("1.6.4", name);
            block.setBlockTextureName("own:thing");
            assertEquals(List.of("own:thing"), registers(block), name);
            for (int meta = 0; meta < 3; meta++) assertEquals("own:thing", shows(block, meta), name + " " + meta);
        }
    }

    @Test
    void a1710ModKeepsTheKindsOf17() throws Exception {
        make("1.6.4", "Sand");
        Block sand = (Block) make(null, "Sand");
        assertEquals(1, sand.damageDropped(1));
        assertEquals(2, kinds(sand));
        assertEquals(List.of("sand", "red_sand"), registers(sand));
        assertEquals("red_sand", shows(sand, 1));
        Block flower = (Block) make(null, "Flower");
        assertEquals(1, flower.damageDropped(1));
        assertEquals(List.of("flower_dandelion"), registers(flower));
        assertEquals(2, kinds(make(null, "Dirt")));
        assertEquals(6, kinds(make(null, "Wood")));
        assertEquals(6, kinds(make(null, "WoodSlab")));
        assertEquals(6, kinds(make(null, "Sapling")));
        assertEquals(5, ((Block) make(null, "Sapling")).damageDropped(5));
        assertEquals(6, kinds(make(null, "Silverfish")));
        assertEquals(1, kinds(make(null, "Log")));
        Block log = (Block) make(null, "Log");
        assertSame(Item.getItemFromBlock(log), log.getItemDropped(0, new Random(), 0));
    }

    @Test
    void theWoodsOfTheTime() throws Exception {
        for (String version : OLD) {
            for (String name : List.of("Wood", "WoodSlab", "Sapling", "Log")) assertEquals(4, kinds(make(version, name)), version + " " + name);
            assertEquals(3, kinds(make(version, "Silverfish")), version);
            assertEquals(1, ((Block) make(version, "Sapling")).damageDropped(8 | 5), version);
            assertSame(Item.getItemFromBlock(Blocks.log), ((Block) make(version, "Log")).getItemDropped(0, new Random(), 0), version);
        }
        assertEquals(4, registers(make("1.6.4", "Wood")).size());
    }

    @Test
    void eachOldSaplingHasItsOwnIcons() throws Exception {
        Block one = (Block) make("1.6.4", "Sapling"), two = (Block) make("1.6.4", "Sapling");
        one.setBlockTextureName("own:one");
        two.setBlockTextureName("own:two");
        assertEquals(4, registers(one).size());
        registers(two);
        assertEquals("own:one_spruce", shows(one, 1));
        assertEquals("own:two_spruce", shows(two, 1));
    }

    @Test
    void anOldLogHasFourWoodsToShow() throws Exception {
        Block log = (Block) make("1.6.4", "Log");
        log.setBlockTextureName("own:trunk");
        assertEquals(List.of("own:trunk_oak", "own:trunk_oak_top", "own:trunk_spruce", "own:trunk_spruce_top", "own:trunk_birch", "own:trunk_birch_top",
                "own:trunk_jungle", "own:trunk_jungle_top"), registers(log));
        assertEquals("own:trunk_birch", log.getIcon(2, 2).getIconName());
        assertEquals("own:trunk_birch_top", log.getIcon(1, 2).getIconName());
        Block older = (Block) make("1.5.2", "Log");
        older.setBlockTextureName("own:trunk");
        assertEquals(List.of("log_oak", "log_oak_top", "log_spruce", "log_birch", "log_jungle"), registers(older));
        assertEquals("log_birch", older.getIcon(2, 2).getIconName());
        assertEquals("log_oak_top", older.getIcon(1, 2).getIconName());
        Block now = (Block) make(null, "Log");
        now.setBlockTextureName("own:trunk");
        assertEquals(List.of("own:trunk"), registers(now), "1.7.10 leaves them to the mod");
    }

    @Test
    void manyThreadsGetOneAnswer() throws Exception {
        Block sand = (Block) make("1.6.4", "Sand");
        AtomicReference<String> wrong = new AtomicReference<>();
        Thread[] threads = new Thread[8];
        for (int t = 0; t < threads.length; t++) {
            threads[t] = new Thread(() -> {
                for (int i = 0; i < 1000; i++) if (sand.damageDropped(1) != 0) wrong.set("1");
            });
            threads[t].start();
        }
        for (Thread t : threads) t.join();
        assertNull(wrong.get());
    }

    @Test
    void anObjectOfTheLayersOwnClassFollowsItsMaker() throws Exception {
        make("1.6.4", "Sand"); // a mod with numbers is there
        BlockSand plain = new BlockSand();
        assertEquals(1, plain.damageDropped(1), "nobody's: as in 1.7.10");
    }

    @Test
    void anOldHoeIsAPlainItem() throws Exception {
        for (String version : OLD) {
            Item hoe = (Item) make(version, "Hoe");
            ItemStack stack = new ItemStack(hoe);
            assertEquals(1.0F, hoe.getStrVsBlock(stack, Blocks.hay_block), version);
            assertEquals(1.0F, hoe.getDigSpeed(stack, Blocks.hay_block, 0), version);
            assertEquals(false, hoe.canHarvestBlock(Blocks.hay_block, stack), version);
            assertEquals(false, hoe.onBlockDestroyed(stack, null, Blocks.hay_block, 0, 0, 0, null), version);
        }
    }

    @Test
    void a147HelmetStaysInTheHand() throws Exception {
        for (String version : new String[] {"1.4.7", "1.5.2", "1.6.4", null}) {
            Wearer player = org.kylebeep.legacyconnector.Allocated.of(Wearer.class);
            ItemStack stack = new ItemStack((Item) make(version, "Helmet"));
            assertSame(stack, stack.getItem().onItemRightClick(stack, null, player));
            boolean stays = "1.4.7".equals(version);
            assertEquals(stays ? 1 : 0, ItemStack.mcc$get$stackSize(stack), version + ": left in the hand");
            assertEquals(stays, player.worn == null, version + ": on the head");
        }
    }

    /** A player with nothing on its head. */
    static class Wearer extends legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP {
        ItemStack worn;

        Wearer() {
            super((net.minecraft.server.level.ServerPlayer) null);
        }

        @Override
        public ItemStack getCurrentArmor(int slot) {
            return worn;
        }

        @Override
        public void setCurrentItemOrArmor(int slot, ItemStack stack) {
            worn = stack;
        }
    }

    @Test
    void a147ChildHasTheBoxOfTheGrownOne() throws Exception {
        for (String version : new String[] {"1.4.7", "1.5.2", "1.6.4", null}) {
            Object goat = org.kylebeep.legacyconnector.Allocated.of(type(version, "Goat"));
            goat.getClass().getMethod("grow", boolean.class).invoke(goat, true);
            assertEquals("1.4.7".equals(version) ? 2.0F : 1.0F, Entity.mcc$get$width((Entity) goat), String.valueOf(version));
        }
    }
}
