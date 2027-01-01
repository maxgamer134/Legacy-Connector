package legacyconnector.v1_7_10.codechicken.nei;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import legacyconnector.v1_7_10.codechicken.nei.api.ItemFilter;
import legacyconnector.v1_7_10.codechicken.nei.util.ItemStackFilterParser;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The later NEI's groups in its item list: those of a pack's {@code config/NEI/collapsibleitems.cfg}, then those mods registered. A recipe viewer that
 * can group its list shows them ({@code compat.emi.ItemGroupsPack}); whether a group is open is the viewer's.
 */
public class CollapsibleItems {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/NEI");
    protected static final List<GroupItem> groups = new CopyOnWriteArrayList<>();
    protected static final List<Supplier<GroupItem>> apiGroups = new CopyOnWriteArrayList<>();

    private CollapsibleItems() {}

    public static class GroupItem {
        public String guid;
        public ItemFilter filter;
        public boolean expanded;
        public String displayName;
        public String unlocalizedName = "";

        protected GroupItem() {}

        public void setFilter(String text) {
            setFilter(ItemStackFilterParser.parse(text.trim()), text);
        }

        public void setFilter(ItemFilter filter, String key) {
            this.filter = filter;
            guid = filter == null ? "" : UUID.nameUUIDFromBytes(key.getBytes()).toString();
        }

        /** The name the group was given; null when it has none. */
        public String getDisplayName() {
            if (unlocalizedName == null || unlocalizedName.isEmpty()) return displayName;
            String name = StatCollector.translateToLocal(unlocalizedName);
            return name == null || name.equals(unlocalizedName) ? displayName : name;
        }

        private boolean told;

        /** A filter that fails for a stack does not take it, and the other groups stay. */
        public boolean matches(ItemStack stack) {
            try {
                return filter != null && filter.matches(stack);
            } catch (RuntimeException | LinkageError e) {
                if (!told) LOG.error("An item group's filter failed ({})", getDisplayName(), e);
                told = true;
                return false;
            }
        }
    }

    /** What a mod gets back for the group it registered. */
    public static class ApiGroup {
        private String unlocalizedName;

        public ApiGroup setName(String unlocalizedName) {
            this.unlocalizedName = unlocalizedName;
            return this;
        }
    }

    public static ApiGroup registerGroup(String filter) {
        ApiGroup api = new ApiGroup();
        apiGroups.add(() -> {
            GroupItem group = new GroupItem();
            group.setFilter(filter);
            group.unlocalizedName = api.unlocalizedName;
            return group;
        });
        return api;
    }

    public static ApiGroup registerGroup(Iterable<ItemStack> items) {
        ApiGroup api = new ApiGroup();
        ItemStackSet set = new ItemStackSet();
        List<String> names = new ArrayList<>();
        for (ItemStack stack : items) {
            if (stack == null) continue;
            set.add(stack.copy());
            names.add(String.valueOf(stack));
        }
        String key = names.stream().sorted().collect(Collectors.joining(","));
        if (!names.isEmpty()) apiGroups.add(() -> {
            GroupItem group = new GroupItem();
            group.setFilter(set, key);
            group.unlocalizedName = api.unlocalizedName;
            return group;
        });
        return api;
    }

    /** Whether the pack brings a file of groups: then its author chose what is grouped. */
    public static boolean mcc$hasFile() {
        return Files.isRegularFile(file());
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("NEI/collapsibleitems.cfg");
    }

    public static void load() {
        List<GroupItem> read = new ArrayList<>();
        Path file = file();
        if (Files.isRegularFile(file)) {
            try {
                parseFile(new String(Files.readAllBytes(file), StandardCharsets.UTF_8).lines().toList(), read);
            } catch (IOException e) {
                LOG.error("Could not read the item groups of {}", file.getFileName(), e);
            }
        }
        for (Supplier<GroupItem> api : apiGroups) {
            try {
                addGroup(api.get(), read);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("A mod's item group could not be made", e);
            }
        }
        groups.clear();
        groups.addAll(read);
    }

    /** A line is a group; one that starts with {@code ;} says in JSON how the next is named and whether it is open; {@code #} starts a comment.
     * A line without a usable filter leaves the name to the group after it, as in NEI. */
    private static void parseFile(List<String> lines, List<GroupItem> into) {
        GroupItem next = new GroupItem();
        for (String line : lines) {
            if (line.contains("#")) line = line.substring(0, line.indexOf('#'));
            line = line.trim();
            if (line.isEmpty()) continue;
            try {
                if (line.startsWith(";")) {
                    JsonObject settings = JsonParser.parseString(line.substring(1)).getAsJsonObject();
                    if (settings.get("unlocalizedName") != null) next.unlocalizedName = settings.get("unlocalizedName").getAsString();
                    if (settings.get("expanded") != null) next.expanded = settings.get("expanded").getAsBoolean();
                    continue;
                }
                next.setFilter(line);
                if (next.filter == null) continue;
                addGroup(next, into);
                next = new GroupItem();
            } catch (RuntimeException e) {
                LOG.error("Item group not understood: {} ({})", line, e.toString());
            }
        }
    }

    private static void addGroup(GroupItem group, List<GroupItem> into) {
        if (group != null && group.guid != null && !group.guid.isEmpty() && group.filter != null) into.add(group);
    }

    public static boolean isEmpty() {
        return groups.isEmpty();
    }

    public static ItemFilter getItemFilter() {
        return new ItemList.AnyMultiItemFilter(groups.stream().map(g -> (ItemFilter) g::matches).collect(Collectors.toCollection(ArrayList::new)));
    }

    public static void clearCache() {}

    public static void putItem(ItemStack stack) {}

    /** The first group the stack is in, or -1. */
    public static int getGroupIndex(ItemStack stack) {
        if (stack == null) return -1;
        for (int i = 0; i < groups.size(); i++) if (groups.get(i).matches(stack)) return i;
        return -1;
    }

    public static String getDisplayName(int index) {
        return index >= 0 && index < groups.size() ? groups.get(index).getDisplayName() : null;
    }

    public static boolean isExpanded(int index) {
        return index < 0 || index >= groups.size() || groups.get(index).expanded;
    }

    public static void setExpanded(int index, boolean expanded) {
        if (index >= 0 && index < groups.size()) groups.get(index).expanded = expanded;
    }

    public static void toggleGroups(Boolean expanded) {
        boolean open = expanded != null ? expanded : groups.stream().noneMatch(g -> g.expanded);
        for (GroupItem group : groups) group.expanded = open;
    }

    public static void saveStates() {}

    public static List<GroupItem> mcc$groups() {
        return List.copyOf(groups);
    }
}
