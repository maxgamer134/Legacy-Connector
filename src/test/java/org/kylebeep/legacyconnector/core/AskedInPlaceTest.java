package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnumEnchantmentType;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** What the piston, the enchanting table and the reader of player files ask old mods; the injections that call these are not applied in unit tests. */
class AskedInPlaceTest {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @AfterEach
    void leave() {
        EnchantmentWorld.leave();
    }

    // ------------------------------------------------------------------ piston

    public static class Door1122 extends legacyconnector.v1_12_2.net.minecraft.block.Block {
        public Door1122() {
            super(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
        }

        @Override
        public float getBlockHardness(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.World world,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return pos.getY() == 70 ? -1.0F : 2.0F;
        }
    }

    public static class Door1710 extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        public Door1710() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
        }

        @Override
        public float getBlockHardness(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z) {
            return y == 70 ? -1.0F : 2.0F;
        }
    }

    @Test
    void theHardnessOfThePlace() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        var newer = new Door1122();
        newer.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("askedinplace", "door"));
        var a = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock(newer, BlockBehaviour.Properties.of());
        newer.mcc$modern = a;
        var older = new Door1710();
        older.mcc$modern = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(older).block();
        assertEquals(-1.0F, org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.pistonHardness(a.defaultBlockState(), level, AT, 5.0F));
        assertEquals(2.0F, org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.pistonHardness(a.defaultBlockState(), level, AT.above(), 5.0F));
        var state = older.mcc$modern.defaultBlockState();
        assertEquals(-1.0F, org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.pistonHardness(state, level, AT, 5.0F));
        assertEquals(2.0F, org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.pistonHardness(state, level, AT.above(), 5.0F));
        assertEquals(5.0F, org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.pistonHardness(Blocks.STONE.defaultBlockState(), level, AT, 5.0F));
    }

    // ------------------------------------------------------------------ enchanting table

    private static int highest = 3;

    private static boolean treasure;

    private static final class Newer extends legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment {
        @Override
        public boolean isTreasureEnchantment() {
            return treasure;
        }

        Newer() {
            super(Rarity.COMMON, EnumEnchantmentType.WEAPON, new EntityEquipmentSlot[] {EntityEquipmentSlot.MAINHAND});
        }

        @Override
        public int getMaxLevel() {
            return highest;
        }

        @Override
        public int getMinEnchantability(int level) {
            return level * 10;
        }

        @Override
        public int getMaxEnchantability(int level) {
            return level * 10 + 15;
        }
    }

    private static final class Older extends legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment {
        Older() {
            super(219, 1, legacyconnector.v1_7_10.net.minecraft.enchantment.EnumEnchantmentType.weapon);
            setName("askedInPlace");
        }

        @Override
        public int getMaxLevel() {
            return highest;
        }

        @Override
        public int getMinEnchantability(int level) {
            return level * 10;
        }

        @Override
        public int getMaxEnchantability(int level) {
            return level * 10 + 15;
        }
    }

    private static LegacyModRecord mod(String version, String id) {
        var meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("name", id);
        meta.addProperty("version", "1");
        return new LegacyModRecord(version, id, "example.Main", null, null, meta);
    }

    private static List<String> names(List<EnchantmentInstance> found) {
        return found.stream().map(e -> e.enchantment.unwrapKey().orElseThrow().location() + " " + e.level).toList();
    }

    @Test
    void theTableAsksForTheLevelsOfNow() throws ReflectiveOperationException {
        var newer = new Newer();
        newer.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("askedinplace", "newer"));
        org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ENCHANTMENTS.register(newer);
        String olderId = org.kylebeep.legacyconnector.v1_7_10.bridge.Enchantments1710.modernId(new Older()).toString();
        var world = new EnchantmentWorld("minecraft:sharpness", "askedinplace:newer", olderId).join();
        List<Holder<Enchantment>> offered = List.of(world.holder("askedinplace:newer"), world.holder("minecraft:sharpness"), world.holder(olderId));
        var frozen = new ArrayList<EnchantmentInstance>();
        for (var e : offered) frozen.add(new EnchantmentInstance(e, 1));
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        with(List.of(mod("1.12.2", "asked_newer"), mod("1.7.10", "asked_older")), () -> {
            highest = 3;
            assertEquals(List.of("minecraft:sharpness 1", "askedinplace:newer 3", olderId + " 3"), names(LiveEnchantments.asked(frozen, 40, sword, offered)));
            highest = 2;
            assertEquals(List.of("minecraft:sharpness 1", "askedinplace:newer 2", olderId + " 2"), names(LiveEnchantments.asked(frozen, 30, sword, offered)));
            assertEquals(List.of("minecraft:sharpness 1"), names(LiveEnchantments.asked(frozen, 40, sword, offered)), "more power than its highest level takes");
            assertEquals(List.of("minecraft:sharpness 1"), names(LiveEnchantments.asked(frozen, 30, new ItemStack(Items.BOW), offered)), "no weapon");
            assertEquals(3, LiveEnchantments.asked(frozen, 30, new ItemStack(Items.BOOK), offered).size(), "a book takes them all");
        });
        var games = List.of(new EnchantmentInstance(world.holder("minecraft:sharpness"), 4));
        assertTrue(games == LiveEnchantments.asked(games, 40, sword, List.of(world.holder("minecraft:sharpness"))), "the game's list as it is");
    }

    @Test
    void theTableAsksWhatIsATreasureNow() {
        var newer = new Newer();
        newer.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("askedinplace", "treasure"));
        org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ENCHANTMENTS.register(newer);
        var world = new EnchantmentWorld("minecraft:sharpness", "askedinplace:treasure").join();
        var registry = ((net.minecraft.core.RegistryAccess) org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registries())
                .registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        Holder<Enchantment> games = world.holder("minecraft:sharpness"), mods = world.holder("askedinplace:treasure");
        treasure = false;
        org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.contribute(new java.util.HashMap<>());
        assertEquals(List.of(games, mods), org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.atTable(List.of(games, mods), registry));
        assertEquals(List.of(games), org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.atTable(List.of(games), registry), "a data pack took it out");
        treasure = true;
        assertEquals(List.of(games), org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.atTable(List.of(games, mods), registry));
        org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.contribute(new java.util.HashMap<>());
        assertEquals(List.of(games), org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.atTable(List.of(games), registry));
        treasure = false;
        assertEquals(List.of(games, mods), org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.atTable(List.of(games), registry), "no treasure any more");
    }

    /** The list of mods for the length of one check. */
    @SuppressWarnings("unchecked")
    private static void with(List<LegacyModRecord> mods, Runnable check) throws ReflectiveOperationException {
        var all = (List<LegacyModRecord>) field("MODS").get(null);
        var byId = (Map<String, LegacyModRecord>) field("BY_LEGACY_ID").get(null);
        var allBefore = new ArrayList<>(all);
        var byIdBefore = new java.util.HashMap<>(byId);
        try {
            mods.forEach(LegacyMods::add);
            check.run();
        } finally {
            all.clear();
            all.addAll(allBefore);
            byId.clear();
            byId.putAll(byIdBefore);
            field("families").set(null, null);
        }
    }

    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException {
        var field = LegacyMods.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    // ------------------------------------------------------------------ a new player

    public static final class Files1122 {
        final List<String> heard = new ArrayList<>();

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void load(legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.PlayerEvent.LoadFromFile event) {
            heard.add(event.getPlayerUUID() + " " + event.getPlayerDirectory().getName());
        }
    }

    public static final class Files1710 {
        final List<String> heard = new ArrayList<>();

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void load(legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.PlayerEvent.LoadFromFile event) {
            heard.add(event.playerUUID + " " + event.playerDirectory.getName());
        }
    }

    @Test
    void aPlayerWithoutAFileIsAnnounced() throws ReflectiveOperationException {
        var player = AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().withWorldData());
        var newer = new Files1122();
        var older = new Files1710();
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(newer);
        legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(older);
        try {
            org.kylebeep.legacyconnector.v1_12_2.entity.ForgeEvents1122.loadFromFile(player, new File("playerdata"), "an-id");
            org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.loadFromFile(player, new File("playerdata"), "an-id");
        } finally {
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(newer);
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(older);
        }
        assertEquals(List.of("an-id playerdata"), newer.heard);
        assertEquals(List.of("an-id playerdata"), older.heard);
    }

    /** Mods of 1.13.2 to 1.20.1: a player with a file and one without, once each, and what stands on the disk is asked for in the player's folder. */
    @Test
    void aForgePlayerWithAndWithoutAFileIsAnnouncedOnce(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws ReflectiveOperationException {
        var player = AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().withWorldData());
        var heard = new ArrayList<String>();
        java.util.function.Consumer<legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.PlayerEvent$LoadFromFile> old =
                e -> heard.add((e.getEntity() == player) + " " + folder.toFile().equals(e.getPlayerDirectory()) + " " + e.getPlayerFile("mod").getName());
        var toOld = org.kylebeep.legacyconnector.v1_20_1.PlayerFileEvents1201.class.getDeclaredMethod("onLoad", net.neoforged.neoforge.event.entity.player.PlayerEvent.LoadFromFile.class);
        toOld.setAccessible(true);
        java.util.function.Consumer<net.neoforged.neoforge.event.entity.player.PlayerEvent.LoadFromFile> host = e -> {
            try {
                toOld.invoke(null, e);
            } catch (ReflectiveOperationException ex) {
                throw new AssertionError(ex);
            }
        };
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.start();
        bus.addListener(net.neoforged.bus.api.EventPriority.NORMAL, false, legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.PlayerEvent$LoadFromFile.class, old);
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGH, false, net.neoforged.neoforge.event.entity.player.PlayerEvent.LoadFromFile.class, host);
        try {
            net.neoforged.neoforge.event.EventHooks.firePlayerLoadingEvent(player, folder.toFile(), "an-id");
            assertEquals(List.of("true true an-id.mod"), heard);
            org.kylebeep.legacyconnector.v1_20_1.PlayerFileEvents1201.loadFromFile(player, folder.toFile(), "other");
            assertEquals(List.of("true true an-id.mod", "true true other.mod"), heard);
        } finally {
            bus.unregister(old);
            bus.unregister(host);
        }
    }

    // ------------------------------------------------------------------ a spawner written later

    @Test
    void aSpawnerThatHadToWaitHoldsAPigToo() throws ReflectiveOperationException {
        var region = GenRegionForTests.empty().withTiles();
        var place = org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.class.getDeclaredMethod("placeInRegion", net.minecraft.world.level.WorldGenLevel.class,
                BlockPos.class, net.minecraft.world.level.block.state.BlockState.class, boolean.class, boolean.class);
        place.setAccessible(true);
        assertNull(region.getChunk(AT).getBlockEntity(AT));
        place.invoke(null, region, AT, Blocks.SPAWNER.defaultBlockState(), false, false);
        assertEquals("minecraft:pig", ((SpawnerBlockEntity) region.getChunk(AT).getBlockEntity(AT)).getSpawner().nextSpawnData.entityToSpawn().getString("id"));
    }
}
