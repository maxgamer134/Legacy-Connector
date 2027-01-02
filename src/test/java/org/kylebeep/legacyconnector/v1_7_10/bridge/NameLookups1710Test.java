package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.IdentityHashMap;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.registry.AbsentNames;
import org.kylebeep.legacyconnector.core.registry.SharedIdentityMap;

/** Looking a block or item up by its name, also a name nothing has, does not wait for another thread that does the same. */
@Timeout(120)
class NameLookups1710Test {
    private static boolean itemsClosed, blocksClosed;

    /** Closed, as in a running game; another test may have left them open. */
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        itemsClosed = close(BuiltInRegistries.ITEM, true);
        blocksClosed = close(BuiltInRegistries.BLOCK, true);
        assertNotNull(Blocks.stone);
        assertNotNull(Items.apple);
        assertTrue(AbsentNames.closed(), "the test game's registries are closed");
    }

    @AfterAll
    static void asBefore() {
        close(BuiltInRegistries.ITEM, itemsClosed);
        close(BuiltInRegistries.BLOCK, blocksClosed);
    }

    private static boolean close(Registry<?> registry, boolean closed) {
        var mapped = (MappedRegistry<?>) registry;
        boolean before = mapped.frozen;
        mapped.frozen = closed;
        return before;
    }

    /** The answer while another thread holds both bridges' locks; fails when it has to wait for them. */
    private static <T> T whileLocked(Supplier<T> question) throws Exception {
        var held = new CountDownLatch(1);
        var done = new CountDownLatch(1);
        Thread holder = new Thread(() -> {
            synchronized (ItemBridge.class) {
                synchronized (BlockBridge.class) {
                    held.countDown();
                    try {
                        done.await();
                    } catch (InterruptedException e) {
                        // the test ends
                    }
                }
            }
        });
        holder.setDaemon(true);
        holder.start();
        held.await();
        try {
            return CompletableFuture.supplyAsync(question, r -> {
                Thread t = new Thread(r);
                t.setDaemon(true);
                t.start();
            }).get(5, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new AssertionError("waited for the lock");
        } finally {
            done.countDown();
            holder.join();
        }
    }

    @Test
    void aKnownNameIsAnsweredWithoutTheLock() throws Exception {
        assertSame(Items.apple, whileLocked(() -> Item.itemRegistry.getObject("apple")));
        assertSame(Blocks.stone, whileLocked(() -> Block.blockRegistry.getObject("minecraft:stone")));
        assertEquals("minecraft:stone", whileLocked(() -> Block.blockRegistry.getNameForObject(Blocks.stone)));
        assertEquals("minecraft:apple", whileLocked(() -> ItemBridge.nameOf(Items.apple)));
    }

    @Test
    void aBlocksItemAndASettledLiquidAreToo() throws Exception {
        Item stone = Item.getItemFromBlock(Blocks.stone);
        assertNotNull(stone);
        assertSame(stone, whileLocked(() -> Item.getItemFromBlock(Blocks.stone)));
        assertSame(Blocks.stone, whileLocked(() -> ItemBridge.blockOf(stone)));
        assertSame(Blocks.water, whileLocked(() -> BlockBridge.rawLegacyBlock(net.minecraft.world.level.block.Blocks.WATER.defaultBlockState())));
    }

    @Test
    void anItemWithoutABlockIsAir() throws Exception {
        assertSame(Blocks.air, Block.getBlockFromItem(Items.apple));
        assertSame(Blocks.air, whileLocked(() -> Block.getBlockFromItem(Items.apple)));
        assertSame(Blocks.air, whileLocked(() -> Block.getBlockFromItem(null)));
    }

    @Test
    void anOreGeneratorMadeAgainDoesNotWait() throws Exception {
        Supplier<Object> vein = () -> new legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable(Blocks.gravel, 8, Blocks.netherrack);
        vein.get();
        assertNotNull(whileLocked(vein));
    }

    @Test
    void aNameNothingHasIsLookedForOnce() throws Exception {
        assertNull(Item.itemRegistry.getObject("item.lcNothing"));
        assertSame(Blocks.air, Block.blockRegistry.getObject("tile.lcNothing"), "air stands for a block nobody has");
        assertFalse(Block.blockRegistry.containsKey("tile.lcNothing"));
        assertNull(whileLocked(() -> Item.itemRegistry.getObject("item.lcNothing")));
        assertSame(Blocks.air, whileLocked(() -> Block.blockRegistry.getObject("tile.lcNothing")));
    }

    /** A recipe setup asks for the same names over and over while mods register: looked for once there too, until a name is taken. */
    @Test
    void aNameNothingHasIsRememberedWhileModsRegister() throws Exception {
        close(BuiltInRegistries.ITEM, false);
        close(BuiltInRegistries.BLOCK, false);
        try {
            assertNull(Item.itemRegistry.getObject("lctest:open"));
            assertSame(Blocks.air, Block.blockRegistry.getObject("lctest:open"));
            assertNull(whileLocked(() -> Item.itemRegistry.getObject("lctest:open")));
            assertFalse(whileLocked(() -> Block.blockRegistry.containsKey("lctest:open")));
            BlockBridge.aliasName("lctest:open", Blocks.stone);
            assertSame(Blocks.stone, Block.blockRegistry.getObject("lctest:open"));
            assertSame(Item.getItemFromBlock(Blocks.stone), Item.itemRegistry.getObject("lctest:open"));
        } finally {
            close(BuiltInRegistries.ITEM, true);
            close(BuiltInRegistries.BLOCK, true);
        }
    }

    @Test
    void aNameTakenLaterIsFound() {
        assertNull(Item.itemRegistry.getObject("lctest:lateItem"));
        assertSame(Blocks.air, Block.blockRegistry.getObject("lctest:lateBlock"));
        assertNull(Item.itemRegistry.getObject("lctest:lateBlock"));
        Item item = ItemBridge.wrapModern("lctest:lateItem", net.minecraft.world.item.Items.BEEHIVE);
        assertSame(item, Item.itemRegistry.getObject("lctest:lateItem"));
        assertSame(item, Item.itemRegistry.getObject("LCTEST:LATEITEM"), "in any case, as before");
        BlockBridge.aliasName("lctest:lateBlock", Blocks.stone);
        assertSame(Blocks.stone, Block.blockRegistry.getObject("lctest:lateBlock"));
        assertSame(Item.getItemFromBlock(Blocks.stone), Item.itemRegistry.getObject("lctest:lateBlock"), "the item of a block of that name");
    }

    /** Threads that have been told that a name is nothing's hear of it as soon as it is taken. */
    @Test
    void aNameTakenLaterIsFoundByEveryThreadAtOnce() throws Exception {
        for (int round = 0; round < 200; round++) {
            String name = "lctest:round" + round;
            var told = new CountDownLatch(4);
            var taken = new CountDownLatch(1);
            var wrong = new java.util.concurrent.ConcurrentLinkedQueue<String>();
            Thread[] asking = new Thread[4];
            for (int i = 0; i < asking.length; i++) {
                asking[i] = new Thread(() -> {
                    if (Block.blockRegistry.getObject(name) != Blocks.air || Item.itemRegistry.getObject(name) != null) wrong.add(name + " too early");
                    told.countDown();
                    try {
                        taken.await();
                    } catch (InterruptedException e) {
                        return;
                    }
                    if (Block.blockRegistry.getObject(name) != Blocks.stone) wrong.add(name + " as a block");
                    if (Item.itemRegistry.getObject(name) != Item.getItemFromBlock(Blocks.stone)) wrong.add(name + " as an item");
                });
                asking[i].start();
            }
            told.await();
            BlockBridge.aliasName(name, Blocks.stone);
            taken.countDown();
            for (Thread t : asking) t.join();
            assertTrue(wrong.isEmpty(), () -> String.valueOf(wrong));
        }
    }

    /** A name that leads to something else from now on, as when a mod's block takes the place of another. */
    @Test
    void aNameThatMovesLeadsToTheNewOne() throws Exception {
        assertSame(Blocks.air, Block.blockRegistry.getObject("lctest:moved"));
        BlockBridge.aliasName("lctest:moved", Blocks.stone);
        assertSame(Blocks.stone, whileLocked(() -> Block.blockRegistry.getObject("lctest:moved")));
        BlockBridge.aliasName("lctest:moved", Blocks.dirt);
        assertSame(Blocks.dirt, whileLocked(() -> Block.blockRegistry.getObject("lctest:moved")));
        assertEquals("minecraft:dirt", Block.blockRegistry.getNameForObject(Blocks.dirt), "its own name stays");
    }

    @Test
    void whatIsRememberedHasALimit() throws Exception {
        var changes = new java.util.concurrent.atomic.AtomicInteger();
        var absent = new AbsentNames<String>(changes::get);
        int most = 0;
        for (int i = 0; i < AbsentNames.MOST * 3; i++) {
            absent.add("lctest:n" + i, absent.asking());
            most = Math.max(most, absent.count());
            assertTrue(absent.has("lctest:n" + i));
        }
        assertEquals(AbsentNames.MOST, most);
        String text = "x".repeat(AbsentNames.LONGEST + 1);
        absent.add(text, absent.asking());
        org.junit.jupiter.api.Assertions.assertFalse(absent.has(text), "a long text is not kept");
        Object asked = absent.asking();
        changes.incrementAndGet(); // a name was taken while this one was looked for
        absent.add("lctest:between", asked);
        org.junit.jupiter.api.Assertions.assertFalse(absent.has("lctest:between"));
        org.junit.jupiter.api.Assertions.assertFalse(absent.has("lctest:n1"), "nor does anything from before stay");
    }

    @Test
    void theSharedMapAnswersAsTheMapItIs() {
        var shared = new SharedIdentityMap<Object, Integer>();
        var plain = new IdentityHashMap<Object, Integer>();
        var random = new Random(7);
        Object[] keys = new Object[3000];
        for (int i = 0; i < keys.length; i++) keys[i] = i % 3 == 0 ? new String("same") : new Object(); // equal keys that are not the same
        for (int step = 0; step < 40000; step++) {
            Object key = keys[random.nextInt(keys.length)];
            int what = random.nextInt(100);
            if (what < 60) assertEquals(plain.put(key, step), shared.put(key, step));
            else if (what < 62) assertEquals(plain.remove(key), shared.remove(key));
            else if (what < 64) assertEquals(plain.putIfAbsent(key, step), shared.putIfAbsent(key, step));
            assertEquals(plain.get(key), shared.published(key));
            assertEquals(plain.get(key), shared.get(key));
        }
        for (Object key : keys) assertEquals(plain.get(key), shared.published(key));
        shared.clear();
        for (Object key : keys) assertNull(shared.published(key));
        assertNull(shared.published(null));
    }

    /** One thread adds and replaces, others read: a key once seen stays, and never with a value it was not given. */
    @Test
    void readersSeeOnlyWhatWasPut() throws Exception {
        var shared = new SharedIdentityMap<Object, int[]>();
        Object[] keys = new Object[20000];
        for (int i = 0; i < keys.length; i++) keys[i] = new Object();
        var last = new java.util.concurrent.atomic.AtomicInteger();
        var wrong = new java.util.concurrent.ConcurrentLinkedQueue<String>();
        Thread[] readers = new Thread[3];
        for (int r = 0; r < readers.length; r++) {
            var random = new Random(r);
            readers[r] = new Thread(() -> {
                for (int upTo; (upTo = last.get()) < keys.length; ) {
                    if (upTo == 0) continue;
                    int i = random.nextInt(upTo);
                    int[] v = shared.published(keys[i]);
                    if (v == null || v[0] != i) wrong.add(i + " of " + upTo + ": " + (v == null ? "nothing" : v[0]));
                }
            });
            readers[r].start();
        }
        for (int i = 0; i < keys.length; i++) {
            shared.put(keys[i], new int[] {i});
            if (i > 0) shared.put(keys[i / 2], new int[] {i / 2});
            last.set(i + 1);
        }
        for (Thread t : readers) t.join();
        assertTrue(wrong.isEmpty(), () -> String.valueOf(wrong.peek()));
    }
}
