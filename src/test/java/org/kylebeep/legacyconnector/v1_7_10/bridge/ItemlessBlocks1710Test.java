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
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.compat.nei.TechnicalItems;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_7_10.LegacyModContainer1710;

/**
 * Up to 1.6.4 a block had an item only when its mod registered it: {@code Block.<clinit>} filled {@code Item.itemsList} for vanilla's blocks, before any mod's
 * block was made (read in the 1.2.5, 1.4.7, 1.5.2 and 1.6.4 clients). A planted crop that is only constructed (RedPower 2's flax) was in no list, whatever its
 * class says about a creative tab. And "tile.null.name" is the key of every block without a name: the text of one is not the name of the others.
 */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ItemlessBlocks1710Test {
    private static final IdRegistry.Resolver NO_OBJECTS = new IdRegistry.Resolver() {
        public Object block(String n) { return null; }
        public Object item(String n) { return null; }
        public Object biome(String f) { return null; }
        public Object potion(String f) { return null; }
        public Object enchantment(String f) { return null; }
    };

    static class Rock extends Block {
        Rock() {
            super(Material.rock);
        }
    }

    /** An item that names each of its kinds and has no name of its own, as its block has none (RedPower 2's machines). */
    public static class NamesItsKinds extends ItemBlock {
        public NamesItsKinds(Block block) {
            super(block);
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            return "tile.fixturefurnace";
        }
    }

    private LegacyModRecord mod;

    @BeforeAll
    static void boot() throws Exception {
        EnchantmentRules1710Test.bootstrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        for (var r : List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM)) ((MappedRegistry<?>) r).unfreeze();
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(String name) throws Exception {
        var f = LegacyMods.class.getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(null);
    }

    private void mod(String version, String id) throws Exception {
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("version", "1.0");
        mod = new LegacyModRecord(version, id, "legacyconnector_extra.itemless." + id, null, null, meta);
        ItemlessBlocks1710Test.<List<LegacyModRecord>>field("MODS").add(mod);
        ItemlessBlocks1710Test.<Map<String, LegacyModRecord>>field("BY_LEGACY_ID").put(id, mod);
        LoadController.mcc$setActive(new LegacyModContainer1710(mod));
    }

    @BeforeEach
    void numbers() {
        Ids.useForTest(IdRegistry.vanilla(NO_OBJECTS).logTo(s -> {}), new Block[IdRegistry.Kind.BLOCK.size], new Item[IdRegistry.Kind.ITEM.size]);
    }

    @AfterEach
    void remove() throws Exception {
        LoadController.mcc$setActive(null);
        Ids.forgetForTest();
        ItemlessBlocks1710Test.<List<LegacyModRecord>>field("MODS").remove(mod);
        ItemlessBlocks1710Test.<Map<String, LegacyModRecord>>field("BY_LEGACY_ID").remove(mod.legacyId);
    }

    private static net.minecraft.world.level.block.Block modern(Block block) {
        return (net.minecraft.world.level.block.Block) block.mcc$modern;
    }

    private static boolean hasItem(List<net.minecraft.world.item.ItemStack> stacks, Block block) {
        return stacks.stream().anyMatch(s -> s.getItem() == itemOf(block));
    }

    /** The item registered under the block's name ({@code asItem} answers only after the game's registry callbacks). */
    private static net.minecraft.world.item.Item itemOf(Block block) {
        return BuiltInRegistries.ITEM.get(BuiltInRegistries.BLOCK.getKey(modern(block)));
    }

    private static CreativeTabs tab(String label) {
        return new CreativeTabs(label) {
            @Override
            public legacyconnector.v1_7_10.net.minecraft.item.Item getTabIconItem() {
                return null;
            }
        };
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.4.7", "1.5.2", "1.6.4"})
    void aBlockThatWasOnlyConstructedIsInNoList(String version) throws Exception {
        mod(version, "itemless" + version.replace(".", ""));
        CreativeTabs tab = tab("itemless" + version);
        Block crop = new Rock().setCreativeTab(tab), part = new Rock().setBlockName("namedPart").setCreativeTab(tab), sold = new Rock().setBlockName("sold").setCreativeTab(tab);
        Ids.claimBlock(crop, 950);
        Ids.claimBlock(part, 951);
        BlockBridge.register(sold, ItemBlock.class, "sold", null, new Object[0]);
        LoadController.mcc$setActive(null);
        BlockBridge.registerImplicit();

        assertNotSame(net.minecraft.world.item.Items.AIR, itemOf(crop), "today's game still gets an item for it");
        var listed = CreativeTabBridge.contents(tab);
        assertTrue(hasItem(listed, sold), "what the mod registered is listed");
        assertFalse(hasItem(listed, crop));
        assertFalse(hasItem(listed, part), "its name changes nothing");
        var hidden = TechnicalItems.unnamed();
        assertTrue(hasItem(hidden, crop), "JEI and EMI leave it out");
        assertTrue(hasItem(hidden, part));
        assertFalse(hasItem(hidden, sold));
    }

    /**
     * The other side of the rule. RedPower 2 passes its frame to {@code ModLoader.registerBlock(block)} and its machines to
     * {@code registerBlock(block, itemClass)}, the machines without a name of their own; other mods wrote their item into {@code Item.itemsList}.
     */
    @ParameterizedTest
    @ValueSource(strings = {"1.4.7", "1.5.2", "1.6.4"})
    void whatAModRegisteredOrGaveAnItemStaysListed(String version) throws Exception {
        mod(version, "itemhad" + version.replace(".", ""));
        CreativeTabs tab = tab("itemhad" + version);
        Block frame = new Rock().setBlockName("rpframe").setCreativeTab(tab), machine = new Rock().setCreativeTab(tab), written = new Rock().setBlockName("written").setCreativeTab(tab);
        Ids.claimBlock(frame, 953);
        Ids.claimBlock(machine, 954);
        Ids.claimBlock(written, 955);
        legacyconnector.v1_6_4.net.minecraft.src.ModLoader.registerBlock(frame);
        legacyconnector.v1_6_4.net.minecraft.src.ModLoader.registerBlock(machine, NamesItsKinds.class);
        Item own = new ItemBlock(written);
        Ids.itemsList()[955] = own;
        LoadController.mcc$setActive(null);
        BlockBridge.registerImplicit();

        var listed = CreativeTabBridge.contents(tab);
        var hidden = TechnicalItems.unnamed();
        for (Block block : List.of(frame, machine, written)) {
            Item item = Item.getItemFromBlock(block);
            assertNotNull(item, block.getUnlocalizedName());
            assertFalse(BlockBridge.hadNoItem(item), block.getUnlocalizedName());
            assertTrue(hasItem(listed, block), block.getUnlocalizedName());
            assertFalse(hasItem(hidden, block), block.getUnlocalizedName());
        }
        assertSame(own, Item.getItemFromBlock(written), "the item the mod wrote is the block's item");
    }

    private static Language language(Map<String, String> keys) {
        return new Language() {
            @Override public String getOrDefault(String key, String fallback) { return keys.getOrDefault(key, fallback); }
            @Override public boolean has(String key) { return keys.containsKey(key); }
            @Override public boolean isDefaultRightToLeft() { return false; }
            @Override public FormattedCharSequence getVisualOrder(FormattedText text) { return FormattedCharSequence.EMPTY; }
        };
    }

    @Test
    void theNameOfOneUnnamedBlockIsNotTheNameOfTheOthers() throws Exception {
        mod("1.4.7", "itemlessnames");
        Block furnace = new Rock(), crop = new Rock();
        Ids.claimBlock(crop, 952);
        BlockBridge.register(furnace, NamesItsKinds.class, "appliance", null, new Object[0]);
        LoadController.mcc$setActive(null);
        BlockBridge.registerImplicit();

        Language lang = language(Map.of("tile.fixturefurnace.name", "Fixture Furnace"));
        assertEquals("Fixture Furnace", LegacyLang.lookup(lang, modern(furnace).getDescriptionId()), "asked first");
        assertEquals("Block952", LegacyLang.lookup(lang, modern(crop).getDescriptionId()));
        assertNull(LegacyLang.lookup(lang, "tile.null.name"), "a mod that asks for the shared key finds nothing, as in the old game");
    }

    @Test
    void thePlaceholderTakesNoText() {
        Language lang = language(Map.of("tile.fixturefurnace.name", "Fixture Furnace"));
        JsonObject meta = new JsonObject();
        meta.addProperty("modernId", "itemlessnone");
        mod = new LegacyModRecord("1.4.7", "itemlessnone", "legacyconnector_extra.itemless.none", null, null, meta);
        for (String shared : List.of("tile.null.name", "item.null.name")) {
            LegacyLang.alias(shared, () -> List.of("tile.fixturefurnace.name"));
            LegacyLang.fallbackText(shared, "Null");
            LegacyLang.computed(shared, () -> "Computed");
            assertNull(LegacyLang.lookup(lang, shared), shared);
        }
    }
}
