package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.registry.AbsentNames;

/** Looking a block or item up by its name, also a name nothing has, does not wait for another thread that does the same. */
@Timeout(120)
class NameLookups1122Test {
    private static boolean itemsClosed, blocksClosed;

    /** Closed, as in a running game; another test may have left them open. */
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        itemsClosed = close(BuiltInRegistries.ITEM, true);
        blocksClosed = close(BuiltInRegistries.BLOCK, true);
        assertNotNull(Blocks.STONE);
        assertNotNull(Items.APPLE);
        assertTrue(AbsentNames.closed(), "the test game's registries are closed");
    }

    private static ResourceLocation name(String path) {
        return new ResourceLocation("lctest1122", path);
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

    /** The answer while another thread holds the locks of both registries and of what makes their entries; fails when it has to wait for them. */
    private static <T> T whileLocked(Supplier<T> question) throws Exception {
        var held = new CountDownLatch(1);
        var done = new CountDownLatch(1);
        Thread holder = new Thread(() -> {
            synchronized (ItemBridge1122.class) {
                synchronized (Vanilla1122.class) {
                    synchronized (Registries1122.BLOCKS) {
                        synchronized (Registries1122.ITEMS) {
                            // the legacy views of the two too: listing their names holds one while it waits for its registry
                            synchronized (Block.REGISTRY) {
                                synchronized (Item.REGISTRY) {
                                    held.countDown();
                                    try {
                                        done.await();
                                    } catch (InterruptedException e) {
                                        // the test ends
                                    }
                                }
                            }
                        }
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
        var stone = new ResourceLocation("minecraft", "stone");
        var apple = new ResourceLocation("minecraft", "apple");
        assertSame(Blocks.STONE, Block.REGISTRY.getObject(stone));
        assertSame(Items.APPLE, Item.REGISTRY.getObject(apple));
        assertSame(Blocks.STONE, whileLocked(() -> Block.REGISTRY.getObject(stone)));
        assertSame(Items.APPLE, whileLocked(() -> Item.REGISTRY.getObject(apple)));
        assertEquals(stone, whileLocked(() -> Block.REGISTRY.getNameForObject(Blocks.STONE)));
        assertEquals(apple, whileLocked(() -> Item.REGISTRY.getNameForObject(Items.APPLE)));
    }

    @Test
    void aNameNothingHasIsLookedForOnce() throws Exception {
        assertNull(Item.REGISTRY.getObject(name("nothing")));
        assertSame(Blocks.AIR, Block.REGISTRY.getObject(name("nothing")));
        assertNull(whileLocked(() -> Item.REGISTRY.getObject(name("nothing"))));
        assertSame(Blocks.AIR, whileLocked(() -> Block.REGISTRY.getObject(name("nothing"))), "the default of the block registry");
        assertNull(whileLocked(() -> Item.getByNameOrId("lctest1122:nothing")));
    }

    /** Threads that have been told that a name is nothing's hear of it as soon as it is taken, and as soon as it is nothing's again. */
    @Test
    void aNameTakenLaterIsFoundByEveryThreadAtOnce() throws Exception {
        for (int round = 0; round < 200; round++) {
            var key = name("round" + round);
            Block block = new Block(Material.ROCK);
            block.setRegistryName(key);
            Item item = new Item();
            item.setRegistryName(key);
            var told = new CountDownLatch(4);
            var taken = new CountDownLatch(1);
            var wrong = new ConcurrentLinkedQueue<String>();
            Thread[] asking = new Thread[4];
            for (int i = 0; i < asking.length; i++) {
                asking[i] = new Thread(() -> {
                    if (Block.REGISTRY.getObject(key) != Blocks.AIR || Item.REGISTRY.getObject(key) != null) wrong.add(key + " too early");
                    told.countDown();
                    try {
                        taken.await();
                    } catch (InterruptedException e) {
                        return;
                    }
                    if (Block.REGISTRY.getObject(key) != block) wrong.add(key + " as a block");
                    if (Item.REGISTRY.getObject(key) != item) wrong.add(key + " as an item");
                });
                asking[i].start();
            }
            told.await();
            Registries1122.BLOCKS.registerVanilla(block);
            Registries1122.ITEMS.registerVanilla(item);
            taken.countDown();
            for (Thread t : asking) t.join();
            assertTrue(wrong.isEmpty(), () -> String.valueOf(wrong));
            Registries1122.BLOCKS.remove(key);
            Registries1122.ITEMS.remove(key);
            assertSame(Blocks.AIR, Block.REGISTRY.getObject(key));
            assertNull(Item.REGISTRY.getObject(key));
        }
    }

    @Test
    void anEntryThatJoinsOrLeavesIsSeenAtOnce() {
        var key = name("later");
        assertNull(Registries1122.ITEMS.find(key));
        Item item = new Item();
        item.setRegistryName(key);
        Registries1122.ITEMS.registerVanilla(item);
        assertSame(item, Registries1122.ITEMS.find(key));
        assertSame(item, Item.REGISTRY.getObject(key));
        assertEquals(key, Item.REGISTRY.getNameForObject(item));
        Registries1122.ITEMS.remove(key);
        assertNull(Registries1122.ITEMS.find(key));
        assertNull(Item.REGISTRY.getObject(key));
    }

    /** Forge's own aliases of a registry: a renamed entry is found by its old name, also when that was asked for before. */
    @Test
    void anAliasIsFoundAtOnce() {
        var old = name("old_apple");
        assertNull(Item.REGISTRY.getObject(old));
        Registries1122.ITEMS.mcc$alias(old, new ResourceLocation("minecraft", "apple"));
        assertSame(Items.APPLE, Item.REGISTRY.getObject(old));
        Registries1122.ITEMS.mcc$unalias(old);
        assertNull(Item.REGISTRY.getObject(old));
    }

    /** The game's aliases may come while a world loads, after the registries are closed; an item of a bridged mod is found through them. */
    @Test
    void anAliasOfTheGameIsFoundAtOnce() {
        var key = new ResourceLocation("lcbridged1122", "guide");
        assertNull(Item.REGISTRY.getObject(key));
        Registries1122.bridgeModernItems("lcbridged1122");
        assertNull(Item.REGISTRY.getObject(key));
        BuiltInRegistries.ITEM.addAlias(net.minecraft.resources.ResourceLocation.parse("lcbridged1122:guide"),
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("apple"));
        assertNotNull(Item.REGISTRY.getObject(key));
    }
}
