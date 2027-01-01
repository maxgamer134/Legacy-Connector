package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootEntry;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootEntryItem;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootPool;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableManager;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.RandomValueRange;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions.LootCondition;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.functions.LootFunction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2 looked for a loot table in the world's own folder first, where mods put tables while the server starts (LootTweaker, for the tables of its scripts). */
class WorldLoot1122Test {
    @TempDir
    Path saves;
    private LevelStorageSource.LevelStorageAccess access;
    private MinecraftServer server;
    private Object before;

    private static java.lang.reflect.Field current() throws ReflectiveOperationException {
        var f = ServerLifecycleHooks.class.getDeclaredField("currentServer");
        f.setAccessible(true);
        return f;
    }

    @BeforeEach
    void open() throws Exception {
        GameForTests.boot();
        access = LevelStorageSource.createDefault(saves).createAccess("a");
        server = BlocksLevel.of(Map.of()).withServer().withDrops(Blocks.DIRT, net.minecraft.world.item.Items.DIRT).getServer();
        Allocated.set(server, MinecraftServer.class, "storageSource", access);
        before = current().get(null);
        current().set(null, server);
        WorldLoot1122.register();
        WorldLoot1122.forget();
    }

    @AfterEach
    void close() throws Exception {
        current().set(null, before);
        WorldLoot1122.forget();
        var active = WorldLoot1122.class.getDeclaredField("active");
        active.setAccessible(true);
        active.set(null, false);
        access.close();
    }

    private static ResourceKey<LootTable> key(String id) {
        return ResourceKey.create(Registries.LOOT_TABLE, net.minecraft.resources.ResourceLocation.parse(id));
    }

    private Path file(String name) {
        return saves.resolve("a").resolve("data/loot_tables").resolve(name + ".json");
    }

    private void write(String name, String json) throws Exception {
        Files.createDirectories(file(name).getParent());
        Files.writeString(file(name), json);
    }

    private LootTable table(String id) {
        return WorldLoot1122.table(server.reloadableRegistries(), key(id));
    }

    /** As LootTweaker's dumper: the table made in code goes through the manager's own Gson into the file. */
    @Test
    void aTableAModWroteWhileTheServerStarts() throws Exception {
        var entry = new LootEntryItem(Items.STICK, 1, 0, new LootFunction[0], new LootCondition[0], "stick");
        var made = new legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTable(new LootPool[] {
                new LootPool(new LootEntry[] {entry}, new LootCondition[0], new RandomValueRange(1), new RandomValueRange(0), "scripted")});
        write("scripts/chest", LootTableManager.GSON_INSTANCE.toJson(made));
        var read = table("scripts:chest");
        assertNotNull(read);
        assertNotNull(read.getPool("scripted"), "the pool of the script");
        assertEquals(key("scripts:chest").location(), read.getLootTableId());
        assertSame(read, table("scripts:chest"), "read once");
        assertSame(read, WorldLoot1122.table(key("scripts:chest")), "the same for a table inside another");
    }

    private static final String POOL = "{\"pools\":[{\"name\":\"ours\",\"rolls\":1,\"entries\":[{\"type\":\"item\",\"name\":\"minecraft:stick\",\"weight\":1}]}]}";

    @Test
    void itComesBeforeTheGamesAndHasTheOldName() throws Exception {
        write("minecraft/entities/zombie_pigman", POOL);
        assertNotNull(table("minecraft:entities/zombified_piglin").getPool("ours"));
        assertNull(table("minecraft:entities/zombie"), "no file: the game's");
        write("minecraft/entities/zombie", POOL);
        assertNull(table("minecraft:entities/zombie"), "what was asked before stays until the tables are loaded again");
        new LootTableManager(null).reloadLootTables();
        assertNotNull(table("minecraft:entities/zombie").getPool("ours"));
        assertEquals("minecraft:entities/zombie_pigman", LootTableList.mcc$registeredName(new ResourceLocation("minecraft", "entities/zombified_piglin")).toString());
    }

    @Test
    void aBrokenFileIsAnEmptyTable() throws Exception {
        write("scripts/broken", "{\"pools\":[{\"rolls\":\"many\"}]}");
        var read = table("scripts:broken");
        assertNotNull(read, "not the jar's table");
        assertNull(read.getPool("ours"));
    }

    @Test
    void anotherLoadOfTheDataIsNotAsked() throws Exception {
        write("scripts/chest", POOL);
        var loading = new net.minecraft.server.ReloadableServerRegistries.Holder(net.minecraft.core.RegistryAccess.EMPTY);
        assertNull(WorldLoot1122.table(loading, key("scripts:chest")));
        assertNotNull(table("scripts:chest"));
    }
}
