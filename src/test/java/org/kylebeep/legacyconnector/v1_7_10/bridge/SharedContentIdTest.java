package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_6_4.net.minecraft.util.IdRegistry;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoadController;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;

/**
 * A 1.6.4 jar with one {@code @Mod} and two ModLoader mods beside it. The layer loaded only the {@code @Mod} before, so a world has the blocks and items of
 * all three under the {@code @Mod}'s id; they keep those ids, legacy names (the world's number table goes by them) and find themselves by their own id too.
 */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class SharedContentIdTest {
    private static final IdRegistry.Resolver NO_OBJECTS = new IdRegistry.Resolver() {
        public Object block(String n) { return null; }
        public Object item(String n) { return null; }
        public Object biome(String f) { return null; }
        public Object potion(String f) { return null; }
        public Object enchantment(String f) { return null; }
    };

    static class Rock extends Block {
        Rock(String name) {
            super(Material.rock);
            setBlockName(name);
        }
    }

    private final LegacyModRecord main = record("mod_sharedmain", null), blocks = record("mod_SharedBlocks", "mod_sharedmain"), phat = record("mod_SharedPhat", "mod_sharedmain");

    private static LegacyModRecord record(String id, String beside) {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", beside != null ? beside : id.toLowerCase(java.util.Locale.ROOT));
        if (beside != null) meta.addProperty("contentId", beside);
        meta.addProperty("version", "1.0");
        return new LegacyModRecord("1.6.4", id, "legacyconnector_extra.shared.root." + id, null, null, meta);
    }

    @BeforeAll
    static void boot() throws Exception {
        EnchantmentRules1710Test.bootstrap();
        for (var r : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM)) ((MappedRegistry<?>) r).unfreeze();
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(String name) throws Exception {
        var f = LegacyMods.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(null);
    }

    private List<LegacyModRecord> mods() {
        return List.of(main, blocks, phat);
    }

    @BeforeEach
    void add() throws Exception {
        Ids.useForTest(IdRegistry.vanilla(NO_OBJECTS).logTo(s -> {}), new Block[IdRegistry.Kind.BLOCK.size], new Item[IdRegistry.Kind.ITEM.size]);
        for (var m : mods()) {
            SharedContentIdTest.<List<LegacyModRecord>>field("MODS").add(m);
            SharedContentIdTest.<Map<String, LegacyModRecord>>field("BY_LEGACY_ID").put(m.legacyId.toLowerCase(java.util.Locale.ROOT), m);
        }
    }

    @AfterEach
    void remove() throws Exception {
        LoadController.mcc$setActive(null);
        Ids.forgetForTest();
        for (var m : mods()) {
            SharedContentIdTest.<List<LegacyModRecord>>field("MODS").remove(m);
            SharedContentIdTest.<Map<String, LegacyModRecord>>field("BY_LEGACY_ID").remove(m.legacyId.toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static Identifier idOf(Block block) {
        return BuiltInRegistries.BLOCK.getKey((net.minecraft.world.level.block.Block) block.mcc$modern);
    }

    @Test
    void contentKeepsTheIdOfTheJarsMod() {
        LoadController.mcc$setActive(new LegacyModContainer1710(blocks));
        Block ore = new Rock("runeOre");
        BlockBridge.register(ore, null, "runeOre", null, new Object[0]);
        Item sword = new Item().setUnlocalizedName("mod_SharedBlocks:Korasisword");
        ItemBridge.register(sword, "mod_SharedBlocks:Korasisword", null);
        LoadController.mcc$setActive(null);

        assertEquals("mod_sharedmain:runeore", idOf(ore).toString().toLowerCase(java.util.Locale.ROOT));
        assertEquals("mod_sharedmain:runeOre", BlockBridge.nameOf(ore), "the name the world's number table has");
        assertEquals("mod_sharedmain:mod_SharedBlocks:Korasisword", ItemBridge.nameOf(sword));
        assertTrue(sword.mcc$variants.values().stream().allMatch(i -> BuiltInRegistries.ITEM.getKey((net.minecraft.world.item.Item) i).getNamespace().equals("mod_sharedmain")));
        assertSame(ore, BlockBridge.byName("mod_SharedBlocks:runeOre"), "GameRegistry.findBlock with the mod's own id");
        assertSame(ore, BlockBridge.byName("mod_sharedmain:runeOre"));
        assertSame(sword, ItemBridge.byName("mod_SharedBlocks:mod_SharedBlocks:Korasisword"));
    }

    /** Constructed in a mod's phase and never registered: what the reporter's world got from the static initialisers. */
    @Test
    void theSweepNamesThemTheSame() {
        LoadController.mcc$setActive(new LegacyModContainer1710(main));
        Block before = new Rock("sweptByMain");
        Ids.claimBlock(before, 950);
        LoadController.mcc$setActive(new LegacyModContainer1710(phat));
        Block now = new Rock("sweptByPhat");
        Ids.claimBlock(now, 951);
        LoadController.mcc$setActive(null);
        BlockBridge.registerImplicit();
        assertEquals("mod_sharedmain", idOf(before).getNamespace());
        assertEquals("mod_sharedmain", idOf(now).getNamespace());
        assertEquals("mod_sharedmain:sweptByPhat", BlockBridge.nameOf(now));
    }

    @Test
    void twoModsWithABlockOfTheSameName() {
        LoadController.mcc$setActive(new LegacyModContainer1710(blocks));
        Block first = new Rock("sameName");
        BlockBridge.register(first, null, "sameName", null, new Object[0]);
        LoadController.mcc$setActive(new LegacyModContainer1710(phat));
        Block second = new Rock("sameName");
        BlockBridge.register(second, null, "sameName", null, new Object[0]);
        assertNotEquals(idOf(first), idOf(second));
        assertNotSame(first.mcc$modern, second.mcc$modern);
    }

    @Test
    void anyOtherModKeepsItsOwnId() {
        var alone = new LegacyModRecord("1.7.10", "Alone", "alone.Main", null, null, new com.google.gson.JsonParser().parse("{\"modernId\":\"alone\"}").getAsJsonObject());
        assertEquals("Alone", alone.contentId);
        assertEquals("NoSuchMod", LegacyMods.contentId("NoSuchMod"));
        assertNull(LegacyMods.contentName("NoSuchMod:x"));
    }
}
