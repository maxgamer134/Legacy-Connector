package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.RecipesBanners;
import legacyconnector.v1_12_2.net.minecraft.tileentity.BannerPattern;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityBanner;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.DyeColor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.EnumsForTests;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.PicturesForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/** A banner pattern that a mod adds to {@code BannerPattern} with Forge's EnumHelper: made in the crafting grid, kept by the item, shown by the block. */
public class AddedBannerPatterns1122Test {
    private static final String RECIPE = "data/legacyconnector/recipe/banner_add_pattern.json";
    private BannerPattern[] before;
    private BannerPattern shaped, ofItem;
    private RegistryAccess world;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
    }

    @BeforeEach
    void add() {
        before = BannerPattern.values();
        shaped = EnumHelper.addEnum(BannerPattern.class, "TEST_HOOKS", "test_hooks", "thk", "# #", "## ", " ##");
        ofItem = EnumHelper.addEnum(BannerPattern.class, "TEST_STICK", "test_stick", "tst", new ItemStack(Items.STICK));
        Map<String, Supplier<byte[]>> files = new LinkedHashMap<>();
        Pictures1122.data(files);
        world = PicturesForTests.world(files);
        MigrateContext.remember(world);
    }

    @AfterEach
    void takeOut() throws ReflectiveOperationException {
        EnumsForTests.putBack(BannerPattern.class, before);
        org.kylebeep.legacyconnector.core.WorldStateReset.serverStopped();
    }

    private static ItemStack banner() {
        return new ItemStack(Items.BANNER, 1, 15);
    }

    /** {@code rows}: B the banner, d red dye, s a stick. */
    private static InventoryCrafting grid(String rows) {
        var inv = new InventoryCrafting(null, 3, 3);
        for (int i = 0; i < 9; i++) {
            inv.mcc$fill(i, switch (rows.charAt(i)) {
                case 'B' -> banner();
                case 'd' -> new ItemStack(Items.DYE, 1, 1);
                case 's' -> new ItemStack(Items.STICK);
                default -> ItemStack.EMPTY;
            });
        }
        return inv;
    }

    @Test
    void everyPatternIsAnEntryOfTheGame() {
        var patterns = world.registryOrThrow(Registries.BANNER_PATTERN);
        for (BannerPattern pattern : BannerPattern.values()) {
            var holder = patterns.getHolder(pattern.mcc$id()).orElse(null);
            assertTrue(holder != null, pattern.name());
            assertSame(pattern, BannerPattern.mcc$of(holder));
            assertEquals(pattern == shaped || pattern == ofItem, pattern.mcc$added(), pattern.name());
        }
        assertEquals("item.banner.test_hooks", patterns.get(shaped.mcc$id()).translationKey());
    }

    private void makes(BannerPattern pattern, String rows) {
        var recipe = RecipesBanners.mcc$Added.RECIPE;
        var inv = grid(rows);
        assertTrue(recipe.matches(inv, null), rows);
        var modern = Stacks1122.toModern(recipe.getCraftingResult(inv));
        assertSame(net.minecraft.world.item.Items.WHITE_BANNER, modern.getItem());
        var layers = modern.get(DataComponents.BANNER_PATTERNS).layers();
        assertEquals(1, layers.size());
        assertEquals(pattern.mcc$id(), layers.get(0).pattern().unwrapKey().orElseThrow().location());
        assertEquals(DyeColor.RED, layers.get(0).color());

        var list = Stacks1122.fromModern(modern).getTagCompound().getCompoundTag("BlockEntityTag").getTagList("Patterns", 10);
        assertEquals(pattern.getHashname() + " 1", list.getCompoundTagAt(0).getString("Pattern") + " " + list.getCompoundTagAt(0).getInteger("Color"));

        var block = new net.minecraft.world.level.block.entity.BannerBlockEntity(net.minecraft.core.BlockPos.ZERO,
                net.minecraft.world.level.block.Blocks.WHITE_BANNER.defaultBlockState());
        block.fromItem(modern, DyeColor.WHITE);
        assertEquals("b15" + pattern.getHashname() + "1", new TileEntityBanner(block).getPatternResourceLocation());
    }

    @Test
    void theGridMakesThem() {
        makes(shaped, "dBddd  dd");
        makes(ofItem, "B d s    ");
        assertFalse(RecipesBanners.mcc$Added.RECIPE.matches(grid("B     ddd"), null), "the game's own are made in the loom");
        assertTrue(new RecipesBanners.RecipeAddPattern().matches(grid("B     ddd"), null));
        assertFalse(RecipesBanners.mcc$Added.RECIPE.matches(grid("d dd    d"), null), "no banner");
    }

    /** The shape a coremod uses to allow sixteen layers: the count as the limit of six sees it. */
    public static int tenLess(int layers) {
        return layers - 10;
    }

    /** The shaped pattern's grid with a banner that has layers already. */
    private static boolean takes(int layers) {
        var inv = grid("dBddd  dd");
        var list = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList();
        for (int i = 0; i < layers; i++) {
            var layer = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
            layer.setString("Pattern", "bs");
            layer.setInteger("Color", i);
            list.appendTag(layer);
        }
        var banner = banner();
        banner.getOrCreateSubCompound("BlockEntityTag").setTag("Patterns", list);
        inv.mcc$fill(1, banner);
        return RecipesBanners.mcc$Added.RECIPE.matches(inv, null);
    }

    @Test
    void theGridKeepsTheLimitACoremodSets() throws Exception {
        assertTrue(takes(5));
        assertFalse(takes(6), "six is the game's limit");
        EnchantmentLevelLoop1122Test.with(AddedBannerPatterns1122Test.class, CoremodSites1122.BANNER_LAYERS, "tenLess", "(I)I", new Class<?>[] {int.class}, () -> {
            assertTrue(takes(6));
            assertTrue(takes(15));
            assertFalse(takes(16), "sixteen is the coremod's");
        });
        assertFalse(takes(6));
    }

    @Test
    void theGameGetsTheRecipe() throws ReflectiveOperationException {
        Registries1122.RECIPES.getValue(new ResourceLocation("minecraft", "banneraddpattern"));
        Map<String, Supplier<byte[]>> files = new LinkedHashMap<>();
        GameRecipes1122.generate(files);
        String name = PicturesForTests.json(files, RECIPE).get("legacy").getAsString();
        var legacy = org.kylebeep.legacyconnector.v1_12_2.adapter.LegacyRecipes1122.class.getDeclaredMethod("legacy", String.class);
        legacy.setAccessible(true);
        assertSame(RecipesBanners.mcc$Added.RECIPE, legacy.invoke(null, name));
        EnumsForTests.putBack(BannerPattern.class, before);
        files.clear();
        GameRecipes1122.generate(files);
        assertFalse(files.containsKey(RECIPE), "nobody added a pattern");
    }

    @Test
    void theClientIsToldOfThem() {
        var pattern = world.registryOrThrow(Registries.BANNER_PATTERN).getHolder(shaped.mcc$id()).orElseThrow();
        var wire = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), world,
                net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE);
        net.minecraft.world.level.block.entity.BannerPattern.STREAM_CODEC.encode(wire, pattern);
        assertEquals(List.of(pattern.key()), List.of(net.minecraft.world.level.block.entity.BannerPattern.STREAM_CODEC.decode(wire).unwrapKey().orElseThrow()));
    }
}
