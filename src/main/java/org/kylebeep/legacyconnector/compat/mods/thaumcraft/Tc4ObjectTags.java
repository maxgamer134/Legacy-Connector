package org.kylebeep.legacyconnector.compat.mods.thaumcraft;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Compat label: Thaumcraft 4 (1.7.10), its table of item aspects ({@code ThaumcraftApi.objectTags}, key: item and damage). Two things, each time the
 * tags are bound (a world opens, a server is joined, {@code /reload}):
 *
 * <p>Entries without an item are taken out. An add-on that registers aspects for a stack of a block before it registers the block (Magic Cookies'
 * blood splatter) has a stack without an item, in 1.7.10 as here, and {@code ScanManager.generateItemHash} calls every key's item: the first scan of
 * a thing the table does not list ended the game. No lookup can find such an entry, so nothing is lost with it.
 *
 * <p>Thaumcraft gives aspects to ore dictionary names ({@code oreCopper}, {@code ingotCopper}, {@code nuggetIron}, {@code plankWood},
 * {@code treeSapling}, ...) once, while mods load; the modern items that carry these names get them with the tags, later. Its own registration
 * ({@code ConfigAspects.registerItemAspects}) therefore runs again, and only what it adds for items 1.7.10 did not have is kept: every entry that was
 * there, changed or removed by an add-on included, stays as it was. {@code registerComplexObjectTag} writes into the list the table holds, so the
 * second run works on copies. The aspects of entities are not registered again: they do not come from ore names, and that list only grows, its last
 * entry of a name winning over the one an add-on set.
 */
public final class Tc4ObjectTags {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/compat");

    private Tc4ObjectTags() {}

    public static void install() {
        // after the layer's own listeners: the ore dictionary answers with the new tags by then
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (TagsUpdatedEvent e) -> tagsBound());
    }

    private static synchronized void tagsBound() {
        for (var mod : LegacyMods.all()) {
            if (!"thaumcraft".equalsIgnoreCase(mod.legacyId) || !"1.7.10".equals(mod.version) || mod.mainClass == null) continue;
            try {
                ClassLoader loader = mod.mainClass.getClassLoader();
                Class<?> api = Class.forName("thaumcraft.api.ThaumcraftApi", true, loader);
                var own = Class.forName("thaumcraft.common.config.ConfigAspects", true, loader).getDeclaredMethod("registerItemAspects");
                own.setAccessible(true);
                Map<Object, Object> tags = table(api, "objectTags");
                Map<Object, Object> grouped = table(api, "groupedObjectTags");
                int dead = dropItemless(tags) + dropItemless(grouped);
                if (dead > 0) LOG.info("Thaumcraft: {} aspect entries without an item removed (a mod registered them before its block)", dead);
                dropEmpty(tags, Tc4ObjectTags::modernOnly, Tc4ObjectTags::isEmpty);
                int added = addFor(List.of(tags, grouped), Tc4ObjectTags::modernOnly, Tc4ObjectTags::copyOf, () -> {
                    List<Field> raised = metalsFound(Class.forName("thaumcraft.common.config.Config", true, loader),
                            metal -> !OreDictionary.getOres("ingot" + metal).isEmpty());
                    try {
                        own.invoke(null);
                    } finally {
                        for (Field f : raised) f.setBoolean(null, false);
                    }
                });
                if (added > 0) LOG.info("Thaumcraft: {} modern items have the aspects of their ore dictionary names", added);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOG.warn("Thaumcraft's aspects could not be extended to modern items", e);
            }
        }
    }

    /**
     * Thaumcraft registers copper, tin, silver and lead only when it saw their ingots while mods loaded ({@code Config.initModCompatibility}); the
     * game's own copper is known with the tags. Raises the flags of the metals there are by now and returns them, to be lowered after the
     * registration: what else asks them was decided at load.
     */
    static List<Field> metalsFound(Class<?> config, Predicate<String> hasIngot) throws IllegalAccessException {
        List<Field> raised = new ArrayList<>();
        for (String metal : List.of("Copper", "Tin", "Silver", "Lead")) {
            try {
                Field f = config.getField("found" + metal + "Ingot");
                if (f.getBoolean(null) || !hasIngot.test(metal)) continue;
                f.setBoolean(null, true);
                raised.add(f);
            } catch (NoSuchFieldException e) {
                // a version that does not ask: nothing to raise
            }
        }
        return raised;
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> table(Class<?> api, String name) throws ReflectiveOperationException {
        Field f = api.getDeclaredField(name);
        f.setAccessible(true);
        return (Map<Object, Object>) f.get(null);
    }

    /** An item 1.7.10 did not have: vanilla's newer ones and those of modern mods. */
    private static boolean modernOnly(Object item) {
        return item instanceof Item i && i.mcc$vanilla != null && i.mcc$vanilla.legacyId() < 0;
    }

    private static Object itemOf(Object key) {
        return key instanceof List<?> l && !l.isEmpty() ? l.get(0) : null;
    }

    /** Takes out the entries whose key names no item; returns how many. */
    static int dropItemless(Map<Object, Object> table) {
        int before = table.size();
        table.keySet().removeIf(k -> k instanceof List<?> && itemOf(k) == null);
        return before - table.size();
    }

    /**
     * Takes out the empty answers Thaumcraft remembered for modern items ({@code generateTags} stores what it derived from the recipes, nothing
     * included): asked before the tags were bound, a thing made of copper was remembered as having none.
     */
    static void dropEmpty(Map<Object, Object> table, Predicate<Object> modern, Predicate<Object> empty) {
        table.entrySet().removeIf(e -> modern.test(itemOf(e.getKey())) && empty.test(e.getValue()));
    }

    private static boolean isEmpty(Object aspects) {
        try {
            return aspects != null && ((Integer) Declared.publicMethod(aspects.getClass(), "size").invoke(aspects)) == 0;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** A copy of an aspect list ({@code AspectList.copy()}); any other value (the damage groups) is handed back as it is. */
    private static Object copyOf(Object value) {
        if (value == null || value instanceof int[]) return value;
        try {
            return Declared.publicMethod(value.getClass(), "copy").invoke(value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    interface Registration {
        void run() throws ReflectiveOperationException;
    }

    /**
     * Runs a registration that writes into the tables and keeps, of what it wrote, only new keys of items {@code wanted} accepts; every other key is
     * as before, whatever the registration did or threw. It sees copies of the values, so a value it changes in place is as before too. Returns the
     * number of keys added to the first table.
     */
    static int addFor(Collection<Map<Object, Object>> tables, Predicate<Object> wanted, UnaryOperator<Object> copy, Registration registration)
            throws ReflectiveOperationException {
        Map<Map<Object, Object>, Map<Object, Object>> saved = new java.util.IdentityHashMap<>();
        for (Map<Object, Object> t : tables) saved.put(t, new HashMap<>(t));
        int added = -1;
        try {
            for (Map<Object, Object> t : tables) t.replaceAll((k, v) -> copy.apply(v));
            registration.run();
        } finally {
            for (Map<Object, Object> t : tables) {
                Map<Object, Object> before = saved.get(t);
                Set<Object> now = new HashSet<>(t.keySet());
                int kept = 0;
                for (Object key : now) {
                    if (before.containsKey(key)) continue;
                    if (wanted.test(itemOf(key))) kept++;
                    else t.remove(key);
                }
                t.putAll(before);
                if (added < 0) added = kept;
            }
        }
        return added;
    }
}
