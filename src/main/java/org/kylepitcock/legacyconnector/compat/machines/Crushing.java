package org.kylepitcock.legacyconnector.compat.machines;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import org.kylepitcock.legacyconnector.core.LegacyConfig;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.ImcHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cross-machine crushing: every crusher of the pack (a 1.7.10 pulverizer or grinder, a modern crushing wheel) learns what the others
 * crush. Machine adapters ({@link Machine}, one per mod under its own compat package) say what their machine crushes and how to add a
 * recipe to it, through the mod's own API. Once every legacy mod has loaded, the hub gathers every machine's recipes, adds the two
 * rules every crusher mod follows for each metal that has an ore and a dust in the ore dictionary (ore -> 2 dust, ingot -> dust), and
 * gives each machine the recipes for inputs it does not take yet, with its own mod's items as outputs ({@link OwnItems}). Modern machines
 * fed from data packs read {@link #all()}.
 * Switch: {@code bridges.crushing.enabled}.
 */
public final class Crushing {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Crushing");

    /** One crushing: input, main output, optional second output with its chance in percent (0-100). */
    public record Recipe(ItemStack input, ItemStack output, ItemStack secondary, int chance, String source) {}

    /** A crushing machine of one mod. */
    public interface Machine {
        String name();

        /** Whether the machine's mod is loaded. */
        boolean available();

        /** What it crushes now. */
        List<Recipe> recipes();

        /** Whether it already takes this input. */
        boolean accepts(ItemStack input);

        /** Adds a recipe through the mod's API; false when the mod refused it. */
        boolean add(Recipe recipe);

        /**
         * Whether the machine learns other machines' recipes (true by default). Ore processing is never shared ({@link OwnItems#isOre}):
         * every machine processes ores by its own mod's rules; it learns the rest (ingot -> dust, bones, crops, ...).
         */
        default boolean learns() {
            return true;
        }
    }

    private static final List<Machine> MACHINES = new CopyOnWriteArrayList<>();
    private static volatile List<Recipe> all = List.of();
    private static boolean hooked;

    private Crushing() {}

    public static synchronized void register(Machine machine) {
        MACHINES.add(machine);
        if (!hooked) {
            hooked = true;
            ImcHooks.afterLoad(Crushing::share);
        }
    }

    /** Every crushing recipe of the pack (legacy machines' and the ore dictionary rules), once the legacy mods have loaded. */
    public static List<Recipe> all() {
        return all;
    }

    /** Gives each available legacy machine the recipes for inputs it does not take yet. */
    public static synchronized void share() {
        if (!LegacyConfig.bridgeEnabled("crushing")) return;
        List<Machine> machines = new ArrayList<>();
        for (Machine m : MACHINES) {
            try {
                if (m.available()) machines.add(m);
            } catch (RuntimeException | LinkageError e) {
                // not installed
            }
        }
        // one recipe per input (by item and metadata): the first machine that has one wins, the ore dictionary rules come last
        Map<String, Recipe> byInput = new LinkedHashMap<>();
        Map<Machine, String> homes = new java.util.IdentityHashMap<>();
        for (Machine m : machines) {
            try {
                List<Recipe> own = m.recipes();
                List<ItemStack> outputs = new ArrayList<>();
                for (Recipe r : own) if (valid(r)) outputs.add(r.output());
                homes.put(m, OwnItems.home(outputs));
                for (Recipe r : own) if (valid(r)) byInput.putIfAbsent(key(r.input()), r);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Could not read the recipes of {}", m.name(), e);
            }
        }
        for (Recipe r : oreDictionaryRules()) byInput.putIfAbsent(key(r.input()), r);
        all = List.copyOf(byInput.values());
        if (machines.isEmpty()) return;
        List<String> report = new ArrayList<>();
        for (Machine m : machines) {
            if (!m.learns()) {
                report.add(m.name() + " (own rules)");
                continue;
            }
            int added = 0;
            String home = homes.get(m);
            for (Recipe r : all) {
                if (OwnItems.isOre(r.input())) continue; // ore processing stays each mod's own
                try {
                    // the machine's own mod's items come out (its dust, not the first registered mod's)
                    if (!m.accepts(r.input()) && m.add(new Recipe(r.input(), OwnItems.fit(r.output(), home), OwnItems.fit(r.secondary(), home), r.chance(), r.source()))) added++;
                } catch (RuntimeException | LinkageError e) {
                    LOG.debug("{} refused {}", m.name(), r, e);
                }
            }
            report.add(m.name() + " +" + added);
        }
        LOG.info("Crushing shared between machines: {} recipes; added {}", all.size(), report);
    }

    /** Ore -> 2 dust and ingot -> dust (gem -> dust) for every material the ore dictionary has an ore or ingot and a dust of. */
    private static List<Recipe> oreDictionaryRules() {
        List<Recipe> out = new ArrayList<>();
        String[] names;
        try {
            names = OreDictionary.getOreNames();
        } catch (RuntimeException | LinkageError e) {
            return out;
        }
        for (String name : names) {
            if (!name.startsWith("dust") || name.length() <= 4 || !Character.isUpperCase(name.charAt(4))) continue;
            String material = name.substring(4);
            ItemStack dust = first(name);
            if (dust == null) continue;
            for (ItemStack ore : OreDictionary.getOres("ore" + material)) out.add(rule(ore, dust, 2));
            for (ItemStack ingot : OreDictionary.getOres("ingot" + material)) out.add(rule(ingot, dust, 1));
            for (ItemStack gem : OreDictionary.getOres("gem" + material)) out.add(rule(gem, dust, 1));
        }
        return out;
    }

    private static Recipe rule(ItemStack input, ItemStack dust, int count) {
        ItemStack in = input.getItemDamage() == OreDictionary.WILDCARD_VALUE ? new ItemStack(input.getItem(), 1, 0) : input.copy();
        ItemStack.mcc$set$stackSize(in, 1);
        ItemStack out = dust.copy();
        ItemStack.mcc$set$stackSize(out, count);
        return new Recipe(in, out, null, 0, "ore dictionary");
    }

    private static ItemStack first(String ore) {
        for (ItemStack s : OreDictionary.getOres(ore)) {
            if (s != null && s.getItem() != null) return s.getItemDamage() == OreDictionary.WILDCARD_VALUE ? new ItemStack(s.getItem(), 1, 0) : s;
        }
        return null;
    }

    private static boolean valid(Recipe r) {
        return r != null && r.input() != null && r.input().getItem() != null && r.output() != null && r.output().getItem() != null;
    }

    private static String key(ItemStack s) {
        return System.identityHashCode(s.getItem()) + ":" + s.getItemDamage();
    }
}
