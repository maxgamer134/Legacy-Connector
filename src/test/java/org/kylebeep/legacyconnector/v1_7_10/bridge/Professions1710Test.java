package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.VillagerRegistry;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.entity.LegacyProfessions;
import org.kylebeep.legacyconnector.core.pack.GeneratedTranslations;

/** Professions by number of 1.7.10 (and older) mods: the modern profession, its trade handlers, its skin; also of an id whose skin never came. */
class Professions1710Test {
    private static final int WIZARD = 190, PLAIN = 191, LATE = 192, MERCHANT = 193;
    private static ItemStack stock;
    private static final List<Integer> asked = new ArrayList<>();

    @BeforeAll
    static void register() throws Exception {
        EnchantmentRules1710Test.bootstrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindTradeRule();
        ((MappedRegistry<?>) BuiltInRegistries.VILLAGER_PROFESSION).unfreeze();
        VillagerRegistry registry = VillagerRegistry.instance();
        registry.registerVillagerSkin(WIZARD, new ResourceLocation("magic", "textures/models/villager_wizard.png"));
        registry.registerVillagerId(WIZARD);
        registry.registerVillagerId(PLAIN);
        registry.registerVillagerId(MERCHANT);
        registry.registerVillageTradeHandler(MERCHANT, (villager, list, random) -> {
            list.add(new MerchantRecipe(new ItemStack(Items.emerald, 1), new ItemStack(Items.bread, 1)));
            list.add(new MerchantRecipe(new ItemStack(Items.emerald, 5), stock.copy())); // set up when a world is loaded
        });
        registry.registerVillagerId(LATE);
        registry.registerVillagerSkin(LATE, new ResourceLocation("magic", "textures/models/moon_golem.png"));
        registry.registerVillageTradeHandler(WIZARD, (villager, list, random) -> {
            asked.add(WIZARD);
            list.add(new MerchantRecipe(new ItemStack(Items.emerald, 3), new ItemStack(Items.book, 1), new ItemStack(Items.diamond, 2)));
        });
    }

    private static Map<String, Supplier<byte[]>> files() throws Exception {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        var contribute = LegacyProfessions.class.getDeclaredMethod("contribute", PackType.class, Map.class);
        contribute.setAccessible(true);
        contribute.invoke(null, PackType.CLIENT_RESOURCES, out);
        return out;
    }

    @Test
    void aNumberIsAProfessionInTheMinecraftNamespace() {
        VillagerProfession wizard = VillagerBridge.professionOf(WIZARD);
        assertEquals("minecraft:villager_190", BuiltInRegistries.VILLAGER_PROFESSION.getKey(wizard).toString());
        assertEquals(WIZARD, VillagerBridge.idOf(wizard));
        assertTrue(LegacyProfessions.contains(wizard));
        assertTrue(VillagerRegistry.getRegisteredVillagers().containsAll(List.of(0, 1, 2, 3, 4, WIZARD, PLAIN, LATE, MERCHANT)));
        assertFalse(LegacyProfessions.contains(VillagerProfession.FARMER));
    }

    @Test
    void theHandlersAreThoseOfTheirOwnProfessionOnly() {
        asked.clear();
        var list = new MerchantRecipeList();
        VillagerBridge.applyHandlers(WIZARD, null, list, new java.util.Random(1));
        assertEquals(1, asked.size());
        var offer = (MerchantRecipe) list.get(0);
        assertEquals(3, ItemStack.mcc$toModern(offer.getItemToBuy()).getCount());
        assertEquals(net.minecraft.world.item.Items.DIAMOND, ItemStack.mcc$toModern(offer.getItemToSell()).getItem());
        for (int other : new int[] {PLAIN, LATE, 0}) VillagerBridge.applyHandlers(other, null, list, new java.util.Random(1));
        assertEquals(1, list.size());
    }

    /** RFTools' handler reads lists its mod fills when a world is loaded, so handlers are asked for each villager; two of a mod's own trades are picked. */
    @Test
    void aHandlerThatNeedsAWorldIsAskedForEachVillager() {
        stock = new ItemStack(Items.diamond, 1);
        var random = new java.util.Random(1);
        var sold = new java.util.HashSet<Object>();
        for (int i = 0; i < 40; i++) {
            var given = new MerchantRecipeList();
            VillagerBridge.applyHandlers(MERCHANT, null, given, random);
            assertEquals(2, given.size());
            assertEquals(2, VillagerBridge.picks(given, 0, random).size());
            for (var one : VillagerBridge.picks(given, 6, random)) sold.add(one.getItemToSell().getItem()); // among vanilla's six: at most one
        }
        assertEquals(java.util.Set.of(Items.bread, Items.diamond), sold);
        stock = null;
    }

    /** A villager without a world (never constructed). */
    static final class Loose extends net.minecraft.world.entity.npc.villager.Villager {
        net.minecraft.world.entity.npc.villager.VillagerData data;

        private Loose() {
            super(net.minecraft.world.entity.EntityType.VILLAGER, null);
        }

        @Override
        public net.minecraft.world.entity.npc.villager.VillagerData getVillagerData() {
            return data;
        }
    }

    /** Saving asks this before it makes offers: a villager with a mod's trades makes them when a player trades, as in 1.7.10. */
    @Test
    void onlyAVillagerWithAModsTradesWaitsForATrade() throws Exception {
        Loose villager = org.kylebeep.legacyconnector.Allocated.of(Loose.class);
        for (var e : Map.of(VillagerBridge.professionOf(WIZARD), true, VillagerBridge.professionOf(PLAIN), false, VillagerProfession.NONE, false, VillagerProfession.FARMER, false,
                VillagerProfession.CARTOGRAPHER, false).entrySet()) {
            villager.data = new net.minecraft.world.entity.npc.villager.VillagerData(net.minecraft.world.entity.npc.villager.VillagerType.PLAINS, e.getKey(), 1);
            assertEquals(e.getValue(), VillagerBridge.tradesOfMods(villager), e.getKey().name());
        }
    }

    @Test
    void theSkinIsFoundByNumberAlsoWhenItComesAfterTheId() {
        ResourceLocation fallback = new ResourceLocation("textures/entity/villager/villager.png");
        assertEquals("magic:textures/models/villager_wizard.png", VillagerRegistry.getVillagerSkin(WIZARD, fallback).toString());
        assertEquals("magic", VillagerRegistry.getVillagerSkin(LATE, fallback).getResourceDomain());
        assertSame(fallback, VillagerRegistry.getVillagerSkin(PLAIN, fallback));
        assertTrue(LegacyProfessions.wearsLegacySkin(VillagerBridge.professionOf(WIZARD)));
        assertTrue(LegacyProfessions.wearsLegacySkin(VillagerBridge.professionOf(LATE)));
        assertFalse(LegacyProfessions.wearsLegacySkin(VillagerBridge.professionOf(PLAIN)));
        assertEquals("Wizard", GeneratedTranslations.get("en_us", "entity.minecraft.villager.villager_190"));
        assertEquals("Moon Golem", GeneratedTranslations.get("en_us", "entity.minecraft.villager.villager_192"));
        assertEquals("Villager", GeneratedTranslations.get("en_us", "entity.minecraft.villager.villager_191"));
    }

    @Test
    void aProfessionWithoutATextureHasAnEmptyLayerNotAMissingOne() throws Exception {
        var files = files();
        String layer = "assets/minecraft/textures/entity/villager/profession/villager_";
        assertTrue(files.containsKey(layer + WIZARD + ".png.mcmeta"), "a whole skin hides the biome's hat");
        assertFalse(files.containsKey(layer + PLAIN + ".png.mcmeta"));
        for (String empty : List.of(layer + PLAIN, layer.replace("/villager/", "/zombie_villager/") + WIZARD)) {
            try (NativeImage image = NativeImage.read(files.get(empty + ".png").get())) {
                assertEquals(64, image.getWidth());
                assertEquals(64, image.getHeight());
                for (int i = 0; i < 64 * 64; i++) assertEquals(0, image.getPixelRGBA(i % 64, i / 64) >>> 24);
            }
        }
    }
}
