package org.kylebeep.legacyconnector.v1_12_2.dimension;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.WorldNotes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The numbers 1.12.2 mods know modern dimensions by. Mods save them (a planet list, a teleporter's target), so a dimension keeps its number: the world
 * remembers it ({@code WorldNotes}), also while the dimension's mod is missing, and {@code dimensions.modernNumbers} fixes it for every world. The
 * setting wins over the memory, a dimension a 1.12.2 mod registers itself wins over both. Not thread safe: {@code DimensionManager} guards it.
 */
public final class ModernNumbers1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    private static final Comparator<ResourceLocation> ORDER = Comparator.comparing(ResourceLocation::toString);

    private final Supplier<String> setting;
    /** Whether a 1.12.2 mod registered the number. */
    private final IntPredicate held;
    /** Whether a dimension of a 1.12.2 mod had the number in this world: its mod may register it again later, when the server has started. */
    private final IntPredicate used;
    private final Map<ResourceLocation, Integer> numbers = new HashMap<>();
    private Map<ResourceLocation, Integer> listed;
    private boolean remembered;

    public ModernNumbers1122(Supplier<String> setting, IntPredicate held, IntPredicate used) {
        this.setting = setting;
        this.held = held;
        this.used = used;
    }

    /** {@code modid:dimension=number} entries, comma separated; an entry that cannot be used is logged and left out. */
    static Map<ResourceLocation, Integer> parse(String text) {
        Map<ResourceLocation, Integer> out = new LinkedHashMap<>();
        for (String entry : text.split(",")) {
            if (entry.isBlank()) continue;
            int at = entry.indexOf('=');
            ResourceLocation key = at < 0 ? null : ResourceLocation.tryParse(entry.substring(0, at).trim());
            Integer number = null;
            try {
                number = Integer.valueOf(entry.substring(at + 1).trim());
            } catch (NumberFormatException e) {
                // said below
            }
            if (key == null || number == null || vanilla(number) || "minecraft".equals(key.getNamespace()) || out.containsKey(key) || out.containsValue(number)) {
                LOG.warn("dimensions.modernNumbers: '{}' is left out (modid:dimension=number, each dimension and number once, not -1, 0 or 1)", entry.trim());
            } else {
                out.put(key, number);
            }
        }
        return out;
    }

    private static boolean vanilla(int number) {
        return number >= -1 && number <= 1;
    }

    /** The setting is read when the first number is asked for, and applied anew in each world. */
    private void applySetting() {
        if (listed != null) return;
        listed = parse(setting.get());
        listed.forEach((key, number) -> {
            if (held.test(number)) LOG.warn("dimensions.modernNumbers: {} cannot be {}, a 1.12.2 mod registered that dimension; it gets another number", key, number);
            else numbers.put(key, number);
        });
    }

    /** The number a dimension has already, or null. */
    public Integer known(ResourceLocation key) {
        applySetting();
        return numbers.get(key);
    }

    /** The dimension's number; a free one if it has none. */
    public int number(ResourceLocation key) {
        Integer known = known(key);
        if (known != null) return known;
        int id = free(Set.of());
        numbers.put(key, id);
        WorldNotes.gaveNumber("1.12.2");
        return id;
    }

    /** Numbers the levels that have none, in key order. {@code own}: levels of 1.12.2 mods, known by their own number. */
    public void number(Collection<ResourceLocation> levels, Predicate<ResourceLocation> own) {
        applySetting();
        List<ResourceLocation> missing = new ArrayList<>();
        for (ResourceLocation key : levels) if (!numbers.containsKey(key)) missing.add(key);
        if (missing.isEmpty()) return;
        missing.sort(ORDER);
        Set<Integer> passed = new HashSet<>();
        for (ResourceLocation key : missing) {
            int id = free(passed);
            if (!own.test(key)) {
                numbers.put(key, id);
                WorldNotes.gaveNumber("1.12.2");
            } else if (!remembered) passed.add(id); // versions without a memory counted these too; the order they counted in cannot be rebuilt
        }
    }

    private int free(Set<Integer> passed) {
        int id = 2;
        while (held.test(id) || used.test(id) || reserved(id) || passed.contains(id)) id++;
        return id;
    }

    /** Whether the number is some modern dimension's, one whose mod is missing now included. */
    public boolean reserved(int number) {
        applySetting();
        return numbers.containsValue(number);
    }

    /** Whether the number is that of one of these levels. */
    public boolean isOf(int number, Collection<ResourceLocation> levels, Predicate<ResourceLocation> own) {
        applySetting();
        for (var e : numbers.entrySet()) if (e.getValue() == number) return levels.contains(e.getKey()) && !own.test(e.getKey());
        return false;
    }

    /** A 1.12.2 mod registered a dimension under this number: a modern one that had it gets another the next time it is asked for. */
    public void registered(int number) {
        numbers.entrySet().removeIf(e -> {
            if (e.getValue() != number) return false;
            LOG.warn("Dimension {} had the number {}, which a 1.12.2 mod registered for a dimension of its own; it gets another number", e.getKey(), number);
            return true;
        });
    }

    /** The numbers saved with the world that opens (empty: a new world, or one of a version without this memory). */
    public void remember(Map<String, Integer> saved) {
        if (saved.isEmpty()) return;
        Map<ResourceLocation, Integer> before = new TreeMap<>(ORDER);
        before.putAll(numbers); // asked for before the world's own were known
        numbers.clear();
        listed = null;
        applySetting();
        remembered = true;
        new TreeMap<>(saved).forEach((name, number) -> {
            ResourceLocation key = ResourceLocation.tryParse(name);
            if (key == null || vanilla(number) || numbers.containsKey(key)) return;
            if (held.test(number) || numbers.containsValue(number)) LOG.warn("Dimension {} had the number {} in this world, which is taken now; it gets another number", key, number);
            else numbers.put(key, number);
        });
        before.forEach((key, number) -> {
            if (!numbers.containsKey(key) && !numbers.containsValue(number) && !held.test(number)) numbers.put(key, number);
        });
    }

    /** On a client: the numbers of the server it joins. They win over this game's setting. */
    public void fromServer(Map<String, Integer> sent) {
        numbers.clear();
        listed = Map.of();
        sent.forEach((name, number) -> {
            ResourceLocation key = ResourceLocation.tryParse(name);
            if (key != null && !vanilla(number)) numbers.put(key, number);
        });
    }

    /** What the world remembers. */
    public Map<String, Integer> toSave(Predicate<ResourceLocation> own) {
        Map<String, Integer> out = new TreeMap<>();
        numbers.forEach((key, number) -> {
            if (!own.test(key)) out.put(key.toString(), number);
        });
        return out;
    }

    /** The world is closed. */
    public void clear() {
        numbers.clear();
        listed = null;
        remembered = false;
    }
}
