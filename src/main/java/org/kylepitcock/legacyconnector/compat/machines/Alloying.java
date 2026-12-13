package org.kylepitcock.legacyconnector.compat.machines;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylepitcock.legacyconnector.core.LegacyConfig;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.ImcHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cross-machine alloying, the counterpart of {@link Crushing}: every alloy maker of the pack (an induction smelter, a smeltery, a heated
 * mixer) learns the alloys the others make. Adapters ({@link Machine}) live in each mod's compat package and use the mod's own API.
 * After every legacy mod's postInit the hub gathers the machines' alloys (one per output item; the first registered machine wins) and
 * gives each machine the alloys it does not make yet, with its own mod's ingot as output ({@link OwnItems}). Modern machines fed from data
 * packs read {@link #all()}.
 * Switch: {@code bridges.alloying.enabled}.
 */
public final class Alloying {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Alloying");

    /** One alloy: the inputs (each with its count) and the output (with its count). */
    public record Alloy(List<ItemStack> inputs, ItemStack output, String source) {}

    public interface Machine {
        String name();

        boolean available();

        List<Alloy> recipes();

        /** Whether the machine already makes this alloy's output (or takes these inputs). */
        boolean accepts(Alloy alloy);

        /** Adds the alloy through the mod's API; false when the machine cannot make it (too many inputs, no fluid for an item). */
        boolean add(Alloy alloy);

        /** Whether the machine learns other machines' alloys (true by default; alloys are not ore processing). */
        default boolean learns() {
            return true;
        }
    }

    private static final List<Machine> MACHINES = new CopyOnWriteArrayList<>();
    private static volatile List<Alloy> all = List.of();
    private static boolean hooked;

    private Alloying() {}

    public static synchronized void register(Machine machine) {
        MACHINES.add(machine);
        if (!hooked) {
            hooked = true;
            ImcHooks.afterLoad(Alloying::share);
        }
    }

    public static List<Alloy> all() {
        return all;
    }

    public static synchronized void share() {
        if (!LegacyConfig.bridgeEnabled("alloying")) return;
        List<Machine> machines = new ArrayList<>();
        for (Machine m : MACHINES) {
            try {
                if (m.available()) machines.add(m);
            } catch (RuntimeException | LinkageError e) {
                // not installed
            }
        }
        Map<String, Alloy> byOutput = new LinkedHashMap<>();
        Map<Machine, String> homes = new java.util.IdentityHashMap<>();
        for (Machine m : machines) {
            try {
                List<Alloy> own = m.recipes();
                List<ItemStack> outputs = new ArrayList<>();
                for (Alloy a : own) if (valid(a)) outputs.add(a.output());
                homes.put(m, OwnItems.home(outputs));
                for (Alloy a : own) if (valid(a)) byOutput.putIfAbsent(key(a), a);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Could not read the alloys of {}", m.name(), e);
            }
        }
        all = List.copyOf(byOutput.values());
        if (machines.size() < 2) return;
        List<String> report = new ArrayList<>();
        for (Machine m : machines) {
            if (!m.learns()) {
                report.add(m.name() + " (own alloys)");
                continue;
            }
            int added = 0;
            String home = homes.get(m);
            for (Alloy a : all) {
                try {
                    // the machine's own mod's ingot comes out, not the first registered mod's
                    Alloy fitted = new Alloy(a.inputs(), OwnItems.fit(a.output(), home), a.source());
                    if (!m.accepts(a) && !m.accepts(fitted) && m.add(fitted)) added++;
                } catch (RuntimeException | LinkageError e) {
                    LOG.debug("{} refused {}", m.name(), a, e);
                }
            }
            report.add(m.name() + " +" + added);
        }
        LOG.info("Alloys shared between machines: {} alloys; added {}", all.size(), report);
    }

    private static boolean valid(Alloy a) {
        if (a == null || a.output() == null || a.output().getItem() == null || a.inputs().size() < 2) return false;
        for (ItemStack s : a.inputs()) if (s == null || s.getItem() == null) return false;
        return true;
    }

    /** Output item and the set of input items: one entry per alloy, whatever the ratio. */
    private static String key(Alloy a) {
        TreeSet<String> in = new TreeSet<>();
        for (ItemStack s : a.inputs()) in.add(id(s));
        return id(a.output()) + "<" + in;
    }

    static String id(ItemStack s) {
        return System.identityHashCode(s.getItem()) + ":" + s.getItemDamage();
    }

    /** Stack size through the shim accessor (the field is virtual). */
    public static int count(ItemStack s) {
        return ItemStack.mcc$get$stackSize(s);
    }

    public static ItemStack withCount(ItemStack s, int count) {
        ItemStack c = s.copy();
        ItemStack.mcc$set$stackSize(c, count);
        return c;
    }
}
