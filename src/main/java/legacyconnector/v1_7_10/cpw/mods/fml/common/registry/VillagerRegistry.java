package legacyconnector.v1_7_10.cpw.mods.fml.common.registry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraft.util.Tuple;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge;

/**
 * Forge's villager registry: mods register profession ids with skins and trade handlers (which become modern
 * villager professions and trades). Village creation handlers are recorded but the modern jigsaw villages do not
 * build legacy village components.
 */
public class VillagerRegistry {
    private static final VillagerRegistry INSTANCE = new VillagerRegistry();

    public interface IVillageCreationHandler {
        legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureVillagePieces.PieceWeight getVillagePieceWeight(Random random, int size);

        Class<?> getComponentClass();

        Object buildComponent(legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureVillagePieces.PieceWeight villagePiece,
                legacyconnector.v1_7_10.net.minecraft.world.gen.structure.StructureVillagePieces.Start startPiece, java.util.List pieces, Random random,
                int p1, int p2, int p3, int p4, int p5);
    }

    public interface IVillageTradeHandler {
        void manipulateTradesForVillager(EntityVillager villager, MerchantRecipeList recipeList, Random random);
    }

    /** Phantom: FML's list of the profession ids mods registered (not vanilla's five), read by reflection. */
    @Deprecated
    private java.util.List<Integer> newVillagerIds;

    public static java.util.List<Integer> mcc$get$newVillagerIds(VillagerRegistry self) {
        return VillagerBridge.addedIds();
    }

    /** By profession id; mods read it by reflection or through an accessor, so it is the list the layer works with. */
    private final com.google.common.collect.Multimap<Integer, IVillageTradeHandler> tradeHandlers =
            com.google.common.collect.Multimaps.synchronizedMultimap(com.google.common.collect.ArrayListMultimap.create());

    /** The trade handlers as the layer asks for them, those of one profession in the order they came. */
    public com.google.common.collect.Multimap<Integer, IVillageTradeHandler> mcc$tradeHandlers() {
        return tradeHandlers;
    }

    private VillagerRegistry() {}

    public static VillagerRegistry instance() {
        return INSTANCE;
    }

    public void registerVillagerId(int id) {
        VillagerBridge.registerId(id);
    }

    public void registerVillagerSkin(int id, ResourceLocation skin) {
        VillagerBridge.registerSkin(id, skin.mcc$modern());
    }

    /** 1.4.7: a profession with its skin texture path (the id is registered and the skin file assigned to it). */
    public void registerVillagerType(int id, String texture) {
        registerVillagerId(id);
        registerVillagerSkin(id, new ResourceLocation(texture.startsWith("/") ? texture.substring(1) : texture));
    }

    /** 1.4.7: the skin texture path of a profession, the default when it has none. */
    public static String getVillagerSkin(int id, String defaultSkin) {
        var skin = VillagerBridge.skin(id);
        return skin == null ? defaultSkin : skin.getNamespace() + ":" + skin.getPath();
    }

    public static ResourceLocation getVillagerSkin(int id, ResourceLocation defaultSkin) {
        var skin = VillagerBridge.skin(id);
        return skin == null ? defaultSkin : new ResourceLocation(skin.getNamespace(), skin.getPath());
    }

    /** Gives the villager a random profession: one of the five vanilla ones or one a mod registered, all equally likely. */
    public static void applyRandomTrade(EntityVillager villager, Random random) {
        java.util.List<Integer> extra = new java.util.ArrayList<>(getRegisteredVillagers());
        int trade = random.nextInt(5 + extra.size());
        villager.setProfession(trade < 5 ? trade : extra.get(trade - 5));
    }

    public static Collection<Integer> getRegisteredVillagers() {
        return VillagerBridge.registeredIds();
    }

    public void registerVillageCreationHandler(IVillageCreationHandler handler) {
        VillagerBridge.registerCreationHandler(handler);
    }

    public void registerVillageTradeHandler(int villagerId, IVillageTradeHandler handler) {
        tradeHandlers.put(villagerId, handler);
    }

    /** Adds a trade where the villager buys {@code min}-{@code max} of {@code item} for one emerald. */
    public static void addEmeraldBuyRecipe(EntityVillager villager, MerchantRecipeList list, Random random,
            legacyconnector.v1_7_10.net.minecraft.item.Item item, float chance, int min, int max) {
        if (min > 0 && max > 0) EntityVillager.villagersSellingList.put(item, new Tuple(min, max));
        EntityVillager.func_146091_a(list, item, random, chance);
    }

    /** Adds a trade where the villager sells {@code item} for {@code min}-{@code max} emeralds. */
    public static void addEmeraldSellRecipe(EntityVillager villager, MerchantRecipeList list, Random random,
            legacyconnector.v1_7_10.net.minecraft.item.Item item, float chance, int min, int max) {
        if (min > 0 && max > 0) EntityVillager.blacksmithSellingList.put(item, new Tuple(min, max));
        EntityVillager.func_146089_b(list, item, random, chance);
    }

    /** Forge: every creation handler's weight for a village being laid out (legacy code building its own piece list asks for this). */
    public static void addExtraVillageComponents(ArrayList components, Random random, int size) {
        for (IVillageCreationHandler handler : org.kylebeep.legacyconnector.v1_7_10.bridge.VillagerBridge.creationHandlers()) {
            components.add(handler.getVillagePieceWeight(random, size));
        }
    }

    public static void manageVillagerTrades(MerchantRecipeList list, EntityVillager villager, int villagerType, Random random) {
        VillagerBridge.applyHandlers(villagerType, villager, list, random);
    }
}
