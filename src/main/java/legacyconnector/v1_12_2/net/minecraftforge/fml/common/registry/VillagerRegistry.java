package legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;

/**
 * Forge's villager registry. Professions are registry entries (the {@code VillagerProfession} registry event), each with careers whose
 * trades mods add per level; the vanilla professions and careers are there for mods to add trades to, and those trades reach the modern
 * villagers of the matching profession (see {@code VillagerTrades1122}). Village creation handlers are recorded for the village bridge.
 */
public class VillagerRegistry {
    private static final VillagerRegistry INSTANCE = new VillagerRegistry();
    private final List<IVillageCreationHandler> villageCreationHandlers = new ArrayList<>();
    private static boolean mcc$vanillaDone;

    static {
        try {
            mcc$registerVanilla();
        } catch (RuntimeException | LinkageError e) {
            // registered on first use instead
        }
    }

    /** Builds a village component of a mod: how often it is placed, its class, and how one is made at a place. */
    public interface IVillageCreationHandler {
        legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.PieceWeight getVillagePieceWeight(Random random, int size);

        Class<?> getComponentClass();

        legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.Village buildComponent(
                legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.PieceWeight villagePiece,
                legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.Start startPiece,
                List<legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureComponent> pieces, Random random, int p1, int p2, int p3,
                legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, int p5);
    }

    /** 1.12's vanilla professions by name (set when the vanilla registrations are made). */
    public static VillagerProfession FARMER;
    public static VillagerProfession LIBRARIAN;
    public static VillagerProfession PRIEST;
    public static VillagerProfession SMITH;
    public static VillagerProfession BUTCHER;
    public static VillagerProfession NITWIT;

    /**
     * Forge's hook of the village generator: asks each registered creation handler for its piece weight and adds the ones that may
     * spawn to the list. The layer's own village assembly (extra pieces of the vanilla village) asks the handlers the same way.
     */
    public static void addExtraVillageComponents(List<legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.PieceWeight> existing,
            Random random, int size) {
        for (IVillageCreationHandler handler : INSTANCE.mcc$villageCreationHandlers()) {
            var weight = handler.getVillagePieceWeight(random, size);
            if (weight != null) existing.add(weight);
        }
    }

    /** The building of a mod's creation handler for its piece weight, or null when the handler has none for that place. */
    public static legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.Village getVillageComponent(legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.PieceWeight villagePiece, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureVillagePieces.Start startPiece, List<legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureComponent> pieces, Random random, int x, int y, int z,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing, int type) {
        for (IVillageCreationHandler handler : INSTANCE.mcc$villageCreationHandlers()) {
            if (handler.getComponentClass() == villagePiece.villagePieceClass) return handler.buildComponent(villagePiece, startPiece, pieces, random, x, y, z, facing, type);
        }
        return null;
    }

    /** Gives a zombie villager a random profession among the registered ones. */
    public static void setRandomProfession(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager entity, Random rand) {
        List<VillagerProfession> all = mcc$professions();
        if (entity != null && !all.isEmpty()) entity.setForgeProfession(all.get(rand.nextInt(all.size())));
    }

    /** 1.9 and 1.10: a zombie becomes the zombie of a random villager. */
    public static void setRandomProfession(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie entity, Random rand) {
        if (entity instanceof legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager villager) {
            setRandomProfession(villager, rand);
            return;
        }
        List<VillagerProfession> all = mcc$professions();
        if (entity != null && !all.isEmpty()) entity.setVillagerType(all.get(rand.nextInt(all.size())));
    }

    /** {@code VillagerRegistry.instance().register(profession)} (1.9 to 1.11): adds a profession to the registry. */
    @SuppressWarnings("unchecked")
    public void register(VillagerProfession profession) {
        if (profession != null) ForgeRegistries.VILLAGER_PROFESSIONS.register(profession);
    }

    /** {@code VillagerRegistry.instance().getRegistry()} (1.9 to 1.11): the profession registry. */
    @SuppressWarnings("unchecked")
    public legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry<VillagerProfession> getRegistry() {
        mcc$registerVanilla();
        return (legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistry<VillagerProfession>) ForgeRegistries.VILLAGER_PROFESSIONS;
    }

    public static VillagerRegistry instance() {
        return INSTANCE;
    }

    public synchronized void registerVillageCreationHandler(IVillageCreationHandler handler) {
        if (handler == null || villageCreationHandlers.contains(handler)) return;
        villageCreationHandlers.add(handler);
        org.kylebeep.legacyconnector.v1_12_2.bridge.LegacyVillages1122.register();
    }

    public synchronized List<IVillageCreationHandler> mcc$villageCreationHandlers() {
        return new ArrayList<>(villageCreationHandlers);
    }

    // ------------------------------------------------------------------ 1.8: professions by number

    /** The professions 1.8 mods registered by number, beside the registry entries (whose ids are the registry's). */
    private static final java.util.Map<Integer, VillagerProfession> NUMBERED = new java.util.concurrent.ConcurrentHashMap<>();

    /** 1.8: a profession that is only a number (its skin comes with {@link #registerVillagerSkin}). */
    public void registerVillagerId(int id) {
        if (id >= 0 && id < 6 || NUMBERED.containsKey(id)) return;
        String old = legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId() + ":villager_" + id;
        var named = org.kylebeep.legacyconnector.core.entity.OldVillagerNames.id(id);
        String key = named == null || net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION.containsKey(named) ? old : named.toString();
        if (!key.equals(old)) org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122.alias(old, key);
        var profession = new VillagerProfession(key, "minecraft:textures/entity/villager/villager.png",
                "minecraft:textures/entity/zombie_villager/zombie_villager.png");
        ResourceLocation early = SKINS.remove(id);
        if (early != null) profession.mcc$setSkin(early);
        NUMBERED.put(id, profession);
        register(profession);
    }

    /** 1.8, client: the skin of a numbered profession. */
    public void registerVillagerSkin(int villagerId, ResourceLocation villagerSkin) {
        VillagerProfession profession = NUMBERED.get(villagerId);
        if (profession != null && villagerSkin != null) profession.mcc$setSkin(villagerSkin);
        else if (villagerSkin != null) SKINS.put(villagerId, villagerSkin);
    }

    /** Skins given for ids no mod registered (vanilla's, or before the id). */
    private static final java.util.Map<Integer, ResourceLocation> SKINS = new java.util.concurrent.ConcurrentHashMap<>();

    /** 1.8, client: the skin of a profession, or the default one. */
    public static ResourceLocation getVillagerSkin(int villagerType, ResourceLocation defaultSkin) {
        VillagerProfession profession = NUMBERED.get(villagerType);
        if (profession != null) return profession.getSkin();
        ResourceLocation skin = SKINS.get(villagerType);
        return skin != null ? skin : defaultSkin;
    }

    /** 1.8: the numbers mods registered. */
    public static java.util.Collection<Integer> getRegisteredVillagers() {
        return java.util.Collections.unmodifiableCollection(new java.util.TreeSet<>(NUMBERED.keySet()));
    }

    // ------------------------------------------------------------------ professions and careers

    /** The trade lists of the vanilla careers: mods read them (and add theirs), modern villagers keep their own native trades. */
    // in a holder: the class's static block registers the vanilla careers before the fields declared after it are set
    private static final class VanillaTradeSet {
        static final java.util.Set<EntityVillager.ITradeList> TRADES = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    }

    /** Whether a career's trade list is one of 1.12's vanilla trades (the modern vanilla villagers trade natively, so it is not added to them). */
    public static boolean mcc$vanillaTrade(EntityVillager.ITradeList trade) {
        synchronized (VanillaTradeSet.TRADES) {
            return VanillaTradeSet.TRADES.contains(trade);
        }
    }

    /** 1.12.2's trades of a vanilla career (EntityVillager.DEFAULT_TRADE_LIST_MAP, which Forge gave the vanilla careers), by level from 1. */
    private static void mcc$vanillaTrades(VillagerCareer career) {
        EntityVillager.ITradeList[][] levels;
        try {
            levels = VanillaTrades.of(career.getName());
        } catch (RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Villagers").warn("The vanilla trades of career {} could not be built: {}", career.getName(), e.toString());
            return;
        }
        for (int level = 0; level < levels.length; level++) {
            synchronized (VanillaTradeSet.TRADES) {
                java.util.Collections.addAll(VanillaTradeSet.TRADES, levels[level]);
            }
            career.addTrade(level + 1, levels[level]);
        }
    }

    /** 1.12.2's vanilla trade table (checked against the game's EntityVillager.DEFAULT_TRADE_LIST_MAP). */
    private static final class VanillaTrades {
        private static EntityVillager.PriceInfo p(int min, int max) {
            return new EntityVillager.PriceInfo(min, max);
        }

        private static EntityVillager.ITradeList buy(legacyconnector.v1_12_2.net.minecraft.item.Item item, int min, int max) {
            return new EntityVillager.EmeraldForItems(item, p(min, max));
        }

        private static EntityVillager.ITradeList sell(legacyconnector.v1_12_2.net.minecraft.item.Item item, int min, int max) {
            return new EntityVillager.ListItemForEmeralds(item, p(min, max));
        }

        private static EntityVillager.ITradeList enchanted(legacyconnector.v1_12_2.net.minecraft.item.Item item, int min, int max) {
            return new EntityVillager.ListEnchantedItemForEmeralds(item, p(min, max));
        }

        private static legacyconnector.v1_12_2.net.minecraft.item.Item block(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
            return legacyconnector.v1_12_2.net.minecraft.item.Item.getItemFromBlock(block);
        }

        private static EntityVillager.ITradeList[] t(EntityVillager.ITradeList... trades) {
            return trades;
        }

        static EntityVillager.ITradeList[][] of(String career) {
            switch (career) {
                case "farmer":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.WHEAT, 18, 22), buy(Items.POTATO, 15, 19), buy(Items.CARROT, 15, 19), sell(Items.BREAD, -4, -2)),
                            t(buy(block(Blocks.PUMPKIN), 8, 13), sell(Items.PUMPKIN_PIE, -3, -2)),
                            t(buy(block(Blocks.MELON_BLOCK), 7, 12), sell(Items.APPLE, -7, -5)),
                            t(sell(Items.COOKIE, -10, -6), sell(Items.CAKE, 1, 1))};
                case "fisherman":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.STRING, 15, 20), buy(Items.COAL, 16, 24),
                                    new EntityVillager.ItemAndEmeraldToItem(Items.FISH, p(6, 6), Items.COOKED_FISH, p(6, 6))),
                            t(enchanted(Items.FISHING_ROD, 7, 8))};
                case "shepherd": {
                    EntityVillager.ITradeList[] wool = new EntityVillager.ITradeList[16];
                    for (int colour = 0; colour < 16; colour++) {
                        wool[colour] = new EntityVillager.ListItemForEmeralds(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(block(Blocks.WOOL), 1, colour), p(1, 2));
                    }
                    return new EntityVillager.ITradeList[][] {t(buy(block(Blocks.WOOL), 16, 22), sell(Items.SHEARS, 3, 4)), wool};
                }
                case "fletcher":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.STRING, 15, 20), sell(Items.ARROW, -12, -8)),
                            t(sell(Items.BOW, 2, 3), new EntityVillager.ItemAndEmeraldToItem(block(Blocks.GRAVEL), p(10, 10), Items.FLINT, p(6, 10)))};
                case "librarian":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.PAPER, 24, 36), new EntityVillager.ListEnchantedBookForEmeralds()),
                            t(buy(Items.BOOK, 8, 10), sell(Items.COMPASS, 10, 12), sell(block(Blocks.BOOKSHELF), 3, 4)),
                            t(buy(Items.WRITTEN_BOOK, 2, 2), sell(Items.CLOCK, 10, 12), sell(block(Blocks.GLASS), -5, -3)),
                            t(new EntityVillager.ListEnchantedBookForEmeralds()),
                            t(new EntityVillager.ListEnchantedBookForEmeralds()),
                            t(sell(Items.NAME_TAG, 20, 22))};
                case "cartographer":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.PAPER, 24, 36)),
                            t(buy(Items.COMPASS, 1, 1)),
                            t(sell(Items.MAP, 7, 11)),
                            t(new EntityVillager.TreasureMapForEmeralds(p(12, 20), "Monument", legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration.Type.MONUMENT),
                                    new EntityVillager.TreasureMapForEmeralds(p(16, 28), "Mansion", legacyconnector.v1_12_2.net.minecraft.world.storage.MapDecoration.Type.MANSION))};
                case "cleric":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.ROTTEN_FLESH, 36, 40), buy(Items.GOLD_INGOT, 8, 10)),
                            t(sell(Items.REDSTONE, -4, -1), new EntityVillager.ListItemForEmeralds(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(Items.DYE, 1,
                                    legacyconnector.v1_12_2.net.minecraft.item.EnumDyeColor.BLUE.getDyeDamage()), p(-2, -1))),
                            t(sell(Items.ENDER_PEARL, 4, 7), sell(block(Blocks.GLOWSTONE), -3, -1)),
                            t(sell(Items.EXPERIENCE_BOTTLE, 3, 11))};
                case "armor":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.COAL, 16, 24), sell(Items.IRON_HELMET, 4, 6)),
                            t(buy(Items.IRON_INGOT, 7, 9), sell(Items.IRON_CHESTPLATE, 10, 14)),
                            t(buy(Items.DIAMOND, 3, 4), enchanted(Items.DIAMOND_CHESTPLATE, 16, 19)),
                            t(sell(Items.CHAINMAIL_BOOTS, 5, 7), sell(Items.CHAINMAIL_LEGGINGS, 9, 11), sell(Items.CHAINMAIL_HELMET, 5, 7),
                                    sell(Items.CHAINMAIL_CHESTPLATE, 11, 15))};
                case "weapon":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.COAL, 16, 24), sell(Items.IRON_AXE, 6, 8)),
                            t(buy(Items.IRON_INGOT, 7, 9), enchanted(Items.IRON_SWORD, 9, 10)),
                            t(buy(Items.DIAMOND, 3, 4), enchanted(Items.DIAMOND_SWORD, 12, 15), enchanted(Items.DIAMOND_AXE, 9, 12))};
                case "tool":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.COAL, 16, 24), enchanted(Items.IRON_SHOVEL, 5, 7)),
                            t(buy(Items.IRON_INGOT, 7, 9), enchanted(Items.IRON_PICKAXE, 9, 11)),
                            t(buy(Items.DIAMOND, 3, 4), enchanted(Items.DIAMOND_PICKAXE, 12, 15))};
                case "butcher":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.PORKCHOP, 14, 18), buy(Items.CHICKEN, 14, 18)),
                            t(buy(Items.COAL, 16, 24), sell(Items.COOKED_PORKCHOP, -7, -5), sell(Items.COOKED_CHICKEN, -8, -6))};
                case "leather":
                    return new EntityVillager.ITradeList[][] {
                            t(buy(Items.LEATHER, 9, 12), sell(Items.LEATHER_LEGGINGS, 2, 4)),
                            t(enchanted(Items.LEATHER_CHESTPLATE, 7, 12)),
                            t(sell(Items.SADDLE, 8, 10))};
                default:
                    return new EntityVillager.ITradeList[0][]; // the nitwit trades nothing
            }
        }
    }

    /** Adds the vanilla professions and careers (1.12's, in its id order) so mods find them by name. */
    @SuppressWarnings("unchecked")
    public static synchronized void mcc$registerVanilla() {
        if (mcc$vanillaDone) return;
        mcc$vanillaDone = true;
        String[][] professions = {
                {"farmer", "farmer", "fisherman", "shepherd", "fletcher"},
                {"librarian", "librarian", "cartographer"},
                {"priest", "cleric"},
                {"smith", "armor", "weapon", "tool"},
                {"butcher", "butcher", "leather"},
                {"nitwit", "nitwit"}};
        for (String[] p : professions) {
            VillagerProfession prof = new VillagerProfession("minecraft:" + p[0], "minecraft:textures/entity/villager/" + p[0] + ".png",
                    "minecraft:textures/entity/zombie_villager/zombie_" + p[0] + ".png");
            for (int i = 1; i < p.length; i++) mcc$vanillaTrades(new VillagerCareer(prof, p[i]));
            Registries1122.VILLAGER_PROFESSIONS.registerVanilla(prof);
            switch (p[0]) {
                case "farmer" -> FARMER = prof;
                case "librarian" -> LIBRARIAN = prof;
                case "priest" -> PRIEST = prof;
                case "smith" -> SMITH = prof;
                case "butcher" -> BUTCHER = prof;
                default -> NITWIT = prof;
            }
        }
    }

    @SuppressWarnings("unchecked")
    public static List<VillagerProfession> mcc$professions() {
        mcc$registerVanilla();
        return (List<VillagerProfession>) (List<?>) Registries1122.VILLAGER_PROFESSIONS.getValues();
    }

    public static VillagerProfession getById(int id) {
        mcc$registerVanilla();
        VillagerProfession numbered = NUMBERED.get(id);
        if (numbered != null) return numbered;
        Object p = Registries1122.VILLAGER_PROFESSIONS.getValue(id);
        if (p instanceof VillagerProfession v) return v;
        // 1.12's vanilla ids 0-5
        List<VillagerProfession> all = mcc$professions();
        return id >= 0 && id < all.size() ? all.get(id) : null;
    }

    @SuppressWarnings("unchecked")
    public static int getId(VillagerProfession profession) {
        mcc$registerVanilla();
        int vanilla = mcc$professions().indexOf(profession);
        if (vanilla >= 0 && vanilla < 6) return vanilla;
        for (var e : NUMBERED.entrySet()) if (e.getValue() == profession) return e.getKey();
        return profession == null ? -1 : Registries1122.VILLAGER_PROFESSIONS.getID(profession);
    }

    /** Gives a villager a random profession among the registered ones. */
    public static void setRandomProfession(EntityVillager entity, Random rand) {
        List<VillagerProfession> all = mcc$professions();
        if (entity != null && !all.isEmpty()) entity.setProfession(all.get(rand.nextInt(all.size())));
    }

    /** A villager profession: skins and careers. */
    public static class VillagerProfession extends legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl<VillagerProfession> {
        private final ResourceLocation name;
        private ResourceLocation texture;
        private final ResourceLocation zombie;
        private final List<VillagerCareer> careers = new ArrayList<>();

        public VillagerProfession(String name, String texture, String zombie) {
            this.name = new ResourceLocation(name);
            this.texture = new ResourceLocation(texture);
            this.zombie = new ResourceLocation(zombie);
            setRegistryName(this.name);
        }

        void register(VillagerCareer career) {
            career.id = careers.size();
            careers.add(career);
        }

        public ResourceLocation getSkin() {
            return texture;
        }

        void mcc$setSkin(ResourceLocation skin) {
            texture = skin;
        }

        public ResourceLocation getZombieSkin() {
            return zombie;
        }

        public VillagerCareer getCareer(int id) {
            for (VillagerCareer c : careers) if (c.id == id) return c;
            return careers.isEmpty() ? null : careers.get(0);
        }

        public int getRandomCareer(Random rand) {
            return careers.isEmpty() ? 0 : rand.nextInt(careers.size());
        }

        public List<VillagerCareer> mcc$careers() {
            return careers;
        }

        /** The modern profession: the matching vanilla one (1.12 id order) or the one registered for a mod's; null when that failed. */
        public net.minecraft.world.entity.npc.villager.VillagerProfession mcc$modern() {
            int id = mcc$professions().indexOf(this);
            return id >= 0 && id < 6 ? EntityVillager.mcc$modernProfession(id) : org.kylebeep.legacyconnector.v1_12_2.entity.Professions1122.modern(this);
        }
    }

    /** A career of a profession: its trades, by level from 1. */
    public static class VillagerCareer {
        private final VillagerProfession profession;
        private final String name;
        int id;
        private final List<List<EntityVillager.ITradeList>> trades = new ArrayList<>();

        public VillagerCareer(VillagerProfession parent, String name) {
            this.profession = parent;
            this.name = name;
            parent.register(this);
        }

        public String getName() {
            return name;
        }

        public int getId() {
            return id;
        }

        public VillagerProfession getProfession() {
            return profession;
        }

        public VillagerCareer addTrade(int level, EntityVillager.ITradeList... tradeList) {
            if (level <= 0) throw new IllegalArgumentException("Levels start at 1");
            synchronized (trades) {
                while (trades.size() < level) trades.add(new ArrayList<>());
                for (EntityVillager.ITradeList t : tradeList) if (t != null) trades.get(level - 1).add(t);
            }
            return this;
        }

        /** The trades unlocked at a level (index from 0), or null past the last. */
        public List<EntityVillager.ITradeList> getTrades(int level) {
            synchronized (trades) {
                return level >= 0 && level < trades.size() ? java.util.Collections.unmodifiableList(new ArrayList<>(trades.get(level))) : null;
            }
        }

        public int mcc$levels() {
            synchronized (trades) {
                return trades.size();
            }
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof VillagerCareer c && c.profession == profession && c.name.equals(name);
        }

        @Override
        public int hashCode() {
            return name.hashCode() * 31 + System.identityHashCode(profession);
        }
    }
}
