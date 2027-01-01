package org.kylebeep.legacyconnector.api.internal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.api.LegacyItemGroups.Finder;
import org.kylebeep.legacyconnector.api.LegacyItemGroups.Group;
import org.kylebeep.legacyconnector.api.LegacyItemGroups.Grouped;
import org.kylebeep.legacyconnector.api.LegacyItemGroups.Listed;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Asks an addon for groups of EMI's list ({@link org.kylebeep.legacyconnector.api.LegacyItemGroups}) and keeps what can be shown. */
public final class ItemGroupFinder {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/AddonApi");
    private static volatile Finder finder;

    private ItemGroupFinder() {}

    public static synchronized void findWith(Finder by) {
        Objects.requireNonNull(by);
        if (finder != null) throw new IllegalStateException("The item groups are found already, by " + finder.getClass().getName());
        finder = by;
    }

    /** Whether there is anybody to ask: what an addon is told is not put together without one. */
    public static boolean asked() {
        return finder != null;
    }

    /** The addon's groups, without items that are in a group of the pack, in another of these or not in the list. */
    public static List<Group> find(List<Listed> items, boolean fileOfPack) {
        Finder by = finder;
        if (by == null) return List.of();
        List<Group> found;
        try {
            found = by.find(List.copyOf(items), fileOfPack);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The item groups of {} are left out", by.getClass().getName(), e);
            return List.of();
        }
        Set<ResourceLocation> free = new HashSet<>();
        for (Listed item : items) if (item.grouped() != Grouped.BY_PACK) free.add(item.id());
        List<Group> out = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        for (Group group : found == null ? List.<Group>of() : found) {
            if (group.key().isEmpty() || !ResourceLocation.isValidPath(group.key()) || !keys.add(group.key())) {
                LOG.warn("An item group of {} is left out, its key is no path or there twice: {}", by.getClass().getName(), group.key());
                continue;
            }
            List<ResourceLocation> ids = group.items().stream().filter(free::remove).toList();
            if (!ids.isEmpty()) out.add(new Group(group.key(), group.name(), ids));
        }
        return out;
    }

    /** For tests. */
    static synchronized void forget() {
        finder = null;
    }
}
