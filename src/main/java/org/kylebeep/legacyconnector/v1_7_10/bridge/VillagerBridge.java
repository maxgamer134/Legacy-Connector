package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.common.collect.ImmutableSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.VillagerRegistry;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import org.kylebeep.legacyconnector.core.entity.OldVillagerNames;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge's numeric villager professions as modern ones. Ids 0-4 are the vanilla farmer, librarian, priest, smith and
 * butcher; every id a mod registers becomes a profession of that mod ({@code witchery:apothecary}, see {@link OldVillagerNames}) with the
 * mod's skin as its clothes layer and its trade handlers' trades; some freshly spawned unemployed villagers take such a profession (the
 * modern villages have no hook for legacy village components).
 */
public final class VillagerBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Villagers");
    private static final Map<Integer, VillagerProfession> CUSTOM = new ConcurrentHashMap<>();
    private static final Map<Integer, ResourceLocation> KEYS = new ConcurrentHashMap<>();
    private static final Map<Integer, ResourceLocation> SKINS = new ConcurrentHashMap<>();
    private static final List<VillagerRegistry.IVillageCreationHandler> CREATION_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    private VillagerBridge() {}

    // ------------------------------------------------------------------ registration

    public static void registerId(int id) {
        if (id >= 0 && id <= 4) return;
        CUSTOM.computeIfAbsent(id, i -> {
            ResourceLocation key = key(i);
            KEYS.put(i, key);
            var poi = jobSite(i, key);
            VillagerProfession profession = new VillagerProfession(key.getPath(), holder -> poi != null && holder.is(poi), holder -> poi != null && holder.is(poi),
                    ImmutableSet.of(), ImmutableSet.of(), null);
            // 1.7.10 professions had no names: the trade screen showed "entity.minecraft.villager.legacyconnector.villager_243"
            org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.put("en_us", translationKey(key),
                    named(i) ? OldVillagerNames.title(key.getPath()) : SKINS.containsKey(i) ? nameFromSkin(SKINS.get(i)) : "Villager");
            try {
                VillagerProfession registered = LegacyRegistrar.register(BuiltInRegistries.VILLAGER_PROFESSION, key, profession);
                aliasOldKeys(i, key);
                org.kylebeep.legacyconnector.core.entity.LegacyProfessions.add(registered, key, () -> SKINS.get(i), null);
                return registered;
            } catch (RuntimeException e) {
                LOG.warn("Could not register villager profession {}: {}", i, e.toString());
                return null;
            }
        });
    }

    private static ResourceLocation key(int id) {
        ResourceLocation key = OldVillagerNames.id(id);
        if (key == null) return ResourceLocation.withDefaultNamespace("villager_" + id); // no mod's code asked
        return BuiltInRegistries.VILLAGER_PROFESSION.containsKey(key) ? key.withSuffix("_" + id) : key;
    }

    /** Whether the profession has a name of its own, not only its number. */
    private static boolean named(int id) {
        return !KEYS.get(id).getPath().equals("villager_" + id);
    }

    /**
     * The point of interest of a profession's job site when {@code villagers.jobSites} maps it to a block (1.7.10 professions declare none):
     * a POI type {@code <mod>:<profession>_job} of that block's states (NeoForge maps the states when the type is registered; a block that is another profession's job site is refused), which the profession accepts as its job site.
     */
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.entity.ai.village.poi.PoiType> jobSite(int id, ResourceLocation profession) {
        String block = org.kylebeep.legacyconnector.core.LegacyConfig.villagerJobSites().get(id);
        if (block == null) return null;
        var blockId = ResourceLocation.tryParse(block);
        var found = blockId == null ? Optional.<net.minecraft.world.level.block.Block>empty() : BuiltInRegistries.BLOCK.getOptional(blockId);
        if (found.isEmpty()) {
            LOG.warn("villagers.jobSites: block {} of profession {} does not exist", block, id);
            return null;
        }
        try {
            var key = profession.withSuffix("_job");
            var states = com.google.common.collect.ImmutableSet.copyOf(found.get().getStateDefinition().getPossibleStates());
            var type = LegacyRegistrar.register(BuiltInRegistries.POINT_OF_INTEREST_TYPE, key, new net.minecraft.world.entity.ai.village.poi.PoiType(states, 1, 1));
            return type == null ? null : net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.POINT_OF_INTEREST_TYPE, key);
        } catch (RuntimeException e) {
            LOG.warn("Could not register the job site of villager profession {}: {}", id, e.toString());
            return null;
        }
    }

    /** Villagers saved while the professions were {@code minecraft:villager_<id>} or {@code legacyconnector:villager_<id>} keep their job. */
    private static void aliasOldKeys(int id, ResourceLocation key) {
        for (String namespace : new String[] {"minecraft", "legacyconnector"}) {
            try {
                BuiltInRegistries.VILLAGER_PROFESSION.addAlias(ResourceLocation.fromNamespaceAndPath(namespace, "villager_" + id), key);
            } catch (RuntimeException e) {
                LOG.debug("No alias for the old key of villager profession {}: {}", id, e.toString());
            }
        }
    }

    public static void registerSkin(int id, ResourceLocation skin) {
        SKINS.put(id, skin);
        if (KEYS.containsKey(id) && !named(id)) org.kylebeep.legacyconnector.core.pack.GeneratedTranslations.put("en_us", translationKey(KEYS.get(id)), nameFromSkin(skin));
    }

    /** The game's key for the name of a villager of a profession (Villager.getTypeName). */
    private static String translationKey(ResourceLocation key) {
        return "entity.minecraft.villager." + (key.getNamespace().equals("minecraft") ? "" : key.getNamespace() + ".") + key.getPath();
    }

    /** A display name from the skin's file name ({@code villager_wizard.png} is "Wizard"); "Villager" when nothing is left. */
    static String nameFromSkin(ResourceLocation skin) {
        String file = skin.getPath();
        file = file.substring(file.lastIndexOf('/') + 1).replaceFirst("[.]png$", "");
        String[] words = file.replaceAll("([a-z])([A-Z])", "$1 $2").split("[_ .-]+");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            String lw = w.toLowerCase(java.util.Locale.ROOT);
            if (lw.isEmpty() || lw.equals("villager") || lw.equals("skin") || lw.equals("texture") || lw.equals(skin.getNamespace())) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(lw.charAt(0))).append(lw.substring(1));
        }
        return sb.length() == 0 ? "Villager" : sb.toString();
    }

    public static ResourceLocation skin(int id) {
        return SKINS.get(id);
    }

    /** The ids mods registered, without vanilla's five. */
    public static List<Integer> addedIds() {
        return new ArrayList<>(CUSTOM.keySet());
    }

    public static Collection<Integer> registeredIds() {
        List<Integer> ids = new ArrayList<>(List.of(0, 1, 2, 3, 4));
        ids.addAll(CUSTOM.keySet());
        return ids;
    }

    private static com.google.common.collect.Multimap<Integer, VillagerRegistry.IVillageTradeHandler> handlers() {
        return VillagerRegistry.instance().mcc$tradeHandlers();
    }

    public static void registerCreationHandler(VillagerRegistry.IVillageCreationHandler handler) {
        CREATION_HANDLERS.add(handler);
        LegacyVillages.register();
    }

    public static List<VillagerRegistry.IVillageCreationHandler> creationHandlers() {
        return CREATION_HANDLERS;
    }

    // ------------------------------------------------------------------ profession ids

    public static VillagerProfession professionOf(int id) {
        return switch (id) {
            case 0 -> VillagerProfession.FARMER;
            case 1 -> VillagerProfession.LIBRARIAN;
            case 2 -> VillagerProfession.CLERIC;
            case 3 -> VillagerProfession.ARMORER;
            case 4 -> VillagerProfession.BUTCHER;
            default -> CUSTOM.get(id);
        };
    }

    public static int idOf(VillagerProfession profession) {
        if (profession == VillagerProfession.FARMER) return 0;
        if (profession == VillagerProfession.LIBRARIAN) return 1;
        if (profession == VillagerProfession.CLERIC) return 2;
        if (profession == VillagerProfession.ARMORER || profession == VillagerProfession.WEAPONSMITH || profession == VillagerProfession.TOOLSMITH
                || profession == VillagerProfession.MASON || profession == VillagerProfession.LEATHERWORKER) {
            return 3;
        }
        if (profession == VillagerProfession.BUTCHER || profession == VillagerProfession.FISHERMAN || profession == VillagerProfession.SHEPHERD) return 4;
        for (var e : CUSTOM.entrySet()) if (e.getValue() == profession) return e.getKey();
        return 0;
    }

    /** A villager of a legacy profession standing at a position of a (generating) world, e.g. in a village component. */
    public static void spawn(legacyconnector.v1_7_10.net.minecraft.world.World world, int profession, double x, double y, double z) {
        var level = world.mcc$level();
        if (!(level instanceof net.minecraft.world.level.ServerLevelAccessor accessor)) return;
        Villager villager = net.minecraft.world.entity.EntityType.VILLAGER.create(accessor.getLevel());
        if (villager == null) return;
        villager.moveTo(x, y, z, 0.0F, 0.0F);
        villager.finalizeSpawn(accessor, org.kylebeep.legacyconnector.core.LocalDifficulty.at(accessor, villager.blockPosition()), net.minecraft.world.entity.MobSpawnType.STRUCTURE, null);
        var p = professionOf(profession);
        if (p != null) {
            villager.setVillagerData(villager.getVillagerData().setProfession(p));
            villager.setVillagerXp(1);
        }
        org.kylebeep.legacyconnector.core.worldgen.GenerationTraders.deferTrades(accessor, villager);
        accessor.addFreshEntityWithPassengers(villager);
    }

    // ------------------------------------------------------------------ trades

    public static void applyHandlers(int id, EntityVillager villager, MerchantRecipeList list, Random random) {
        for (var handler : handlers().get(id).toArray(new VillagerRegistry.IVillageTradeHandler[0])) {
            try {
                handler.manipulateTradesForVillager(villager, list, random);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Trade handler {} failed: {}", handler.getClass().getName(), e.toString());
            }
        }
    }

    /** The modern offers of a villager as 1.7.10 trade recipes. */
    public static MerchantRecipeList recipesOf(Villager villager) {
        MerchantRecipeList out = new MerchantRecipeList();
        for (MerchantOffer offer : villager.getOffers()) {
            ItemStack buy = ItemStack.mcc$wrap(offer.getBaseCostA());
            ItemStack second = offer.getCostB().isEmpty() ? null : ItemStack.mcc$wrap(offer.getCostB());
            MerchantRecipe r = new MerchantRecipe(buy, second, ItemStack.mcc$wrap(offer.getResult()));
            for (int i = 0; i < offer.getUses(); i++) r.incrementToolUses();
            out.add(r);
        }
        return out;
    }

    /** Whether handlers of mods have a say in this villager's trades. */
    public static boolean tradesOfMods(Villager villager) {
        if (handlers().isEmpty()) return false;
        VillagerProfession profession = villager.getVillagerData().getProfession();
        int id = idOf(profession);
        return profession != VillagerProfession.NONE && (id != 0 || profession == VillagerProfession.FARMER) && handlers().containsKey(id);
    }

    /**
     * A villager has just made its offers (its first, or those of a new level): as 1.7.10, every trade handler of its profession is asked for this
     * villager, in the loaded world. What a handler adds to the villager's {@code buyingList} is offered as it is; of the list it is given, recipes
     * are picked ({@link #picks}). NeoForge's per-profession pool cannot do this: it is filled before any world is loaded.
     */
    public static void offersMade(Villager villager) {
        if (handlers().isEmpty() || villager.level().isClientSide() || !tradesOfMods(villager)) return;
        VillagerProfession profession = villager.getVillagerData().getProfession();
        int id = idOf(profession);
        if (!(EntityBridge.wrap(villager) instanceof EntityVillager view)) return;
        int[] direct = new int[1];
        int vanilla = vanillaTrades(profession, villager.getVillagerData().getLevel());
        Random random = new Random(villager.getRandom().nextLong());
        MerchantRecipeList added = view.mcc$collectTrades(() -> {
            MerchantRecipeList given = new MerchantRecipeList();
            applyHandlers(id, view, given, random);
            MerchantRecipeList own = EntityVillager.mcc$get$buyingList(view);
            direct[0] = own == null ? 0 : own.size();
            List<MerchantRecipe> picked = picks(given, vanilla, random);
            if (picked.isEmpty()) return;
            if (own == null) EntityVillager.mcc$set$buyingList(view, own = new MerchantRecipeList());
            own.addAll(picked);
        });
        if (added == null) return;
        var offers = villager.getOffers();
        List<MerchantOffer> handlersOwn = OWN_OFFERS.get();
        int at = 0;
        for (Object o : added) {
            boolean own = at++ < direct[0];
            MerchantOffer offer = o instanceof MerchantRecipe r ? listing(r).getOffer(villager, villager.getRandom()) : null;
            if (offer == null || offers.stream().anyMatch(x -> sameTrade(x, offer))) continue;
            offers.add(offer);
            if (own && handlersOwn != null) handlersOwn.add(offer);
        }
    }

    /** While {@link #addTrades} runs: the offers a handler put into the villager's list itself, which count as no pick. */
    private static final ThreadLocal<List<MerchantOffer>> OWN_OFFERS = new ThreadLocal<>();

    /**
     * 1.7.10's {@code addDefaultEquipmentAndRecipies(count)}: at most {@code count} more trades. A modern level makes two at a time and repeats those the
     * villager has; Village Names asks for one until its villager has as many as before, and with two it went round and round (40 s in one tick).
     */
    public static void addTrades(Villager villager, int count) {
        List<MerchantOffer> before = villager.offers == null ? List.of() : List.copyOf(villager.offers);
        List<MerchantOffer> own = new ArrayList<>();
        List<MerchantOffer> outer = OWN_OFFERS.get();
        OWN_OFFERS.set(own);
        try {
            if (villager.offers == null) villager.getOffers(); // makes them
            else villager.updateTrades();
        } finally {
            if (outer == null) OWN_OFFERS.remove();
            else OWN_OFFERS.set(outer);
        }
        var offers = villager.getOffers();
        List<MerchantOffer> made = new ArrayList<>(offers);
        made.removeIf(o -> containsIdentity(before, o) || containsIdentity(own, o));
        java.util.Collections.shuffle(made);
        offers.clear();
        offers.addAll(before);
        offers.addAll(own);
        addChecked(offers, made, count);
    }

    private static boolean containsIdentity(List<MerchantOffer> list, MerchantOffer offer) {
        for (MerchantOffer o : list) if (o == offer) return true;
        return false;
    }

    /** The first {@code count} of {@code made} as {@code MerchantRecipeList.addToListWithCheck} added them: one trade per kind, the cheaper one stays. */
    static void addChecked(List<MerchantOffer> offers, List<MerchantOffer> made, int count) {
        next:
        for (int n = 0; n < count && n < made.size(); n++) {
            MerchantOffer offer = made.get(n);
            for (int i = 0; i < offers.size(); i++) {
                MerchantOffer old = offers.get(i);
                if (!sameItems(offer, old)) continue;
                if (offer.getBaseCostA().getCount() < old.getBaseCostA().getCount()
                        || !offer.getCostB().isEmpty() && offer.getCostB().getCount() < old.getCostB().getCount()) offers.set(i, offer);
                continue next;
            }
            offers.add(offer);
        }
    }

    private static boolean sameItems(MerchantOffer a, MerchantOffer b) {
        return a.getBaseCostA().is(b.getBaseCostA().getItem()) && a.getResult().is(b.getResult().getItem()) && a.getCostB().is(b.getCostB().getItem());
    }

    private static int vanillaTrades(VillagerProfession profession, int level) {
        var levels = VillagerTrades.TRADES.get(profession);
        var trades = levels == null ? null : levels.get(level);
        return trades == null ? 0 : trades.length;
    }

    /**
     * The recipes of the handlers' list this level of a villager offers. A mod's profession has only those: two, as a modern level makes two
     * offers. A vanilla one gets one with the chance the list's recipes had against vanilla's own (1.7.10 picked from all of them together).
     */
    static List<MerchantRecipe> picks(MerchantRecipeList given, int vanilla, Random random) {
        List<MerchantRecipe> left = new ArrayList<>();
        for (Object o : given) if (o instanceof MerchantRecipe r) left.add(r);
        int count = vanilla == 0 ? 2 : !left.isEmpty() && random.nextInt(left.size() + vanilla) < left.size() ? 1 : 0;
        List<MerchantRecipe> out = new ArrayList<>();
        while (out.size() < count && !left.isEmpty()) out.add(left.remove(random.nextInt(left.size())));
        return out;
    }

    private static boolean sameTrade(MerchantOffer a, MerchantOffer b) {
        return net.minecraft.world.item.ItemStack.matches(a.getResult(), b.getResult()) && net.minecraft.world.item.ItemStack.matches(a.getBaseCostA(), b.getBaseCostA())
                && net.minecraft.world.item.ItemStack.matches(a.getCostB(), b.getCostB());
    }

    /** A mod gave the villager another trade list. */
    public static void replaceOffers(Villager villager, MerchantRecipeList list) {
        var offers = villager.getOffers();
        offers.clear();
        if (list == null) return;
        for (Object o : list) {
            MerchantOffer offer = o instanceof MerchantRecipe r ? listing(r).getOffer(villager, villager.getRandom()) : null;
            if (offer != null) offers.add(offer);
        }
    }

    private static VillagerTrades.ItemListing listing(MerchantRecipe recipe) {
        return (trader, random) -> {
            var buy = ItemStack.mcc$toModern(recipe.getItemToBuy());
            var sell = ItemStack.mcc$toModern(recipe.getItemToSell());
            if (buy == null || sell == null || buy.isEmpty() || sell.isEmpty()) return null;
            Optional<ItemCost> second = Optional.empty();
            if (recipe.hasSecondItemToBuy()) {
                var s = ItemStack.mcc$toModern(recipe.getSecondItemToBuy());
                if (s != null && !s.isEmpty()) second = Optional.of(org.kylebeep.legacyconnector.core.OldTradeCosts.anyKind(s));
            }
            return new MerchantOffer(org.kylebeep.legacyconnector.core.OldTradeCosts.anyKind(buy), second, sell, 0, Math.max(1, recipe.getMaxTradeUses()), 5, 0.05F);
        };
    }
}
