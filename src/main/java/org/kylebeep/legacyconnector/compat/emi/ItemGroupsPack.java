package org.kylebeep.legacyconnector.compat.emi;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.emi.emi.api.stack.EmiStack;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.kylebeep.legacyconnector.api.LegacyItemGroups;
import org.kylebeep.legacyconnector.api.internal.ItemGroupFinder;
import org.kylebeep.legacyconnector.compat.nei.ItemGroups;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The groups of a pack's NEI file and of old mods for the EMI add-on that folds groups of EMI's list (Reliable EMI, formerly EMI++), as the files it reads from resource packs: a
 * player turns each off, and a pack replaces it, like any other. The files are made when the add-on asks, for EMI's list is complete then.
 * The layer finds no groups of its own; an addon can ({@link LegacyItemGroups}).
 */
public final class ItemGroupsPack extends AbstractPackResources {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/EMI");
    private static final String FOLDER = "stack_groups", NAMESPACE = "legacyconnector";
    /** A pack's own groups come before those of the add-on, what an addon of the layer finds after them. */
    private static final int CHOSEN = 1000, FOUND = -1000;

    private final java.util.function.Supplier<Map<String, JsonObject>> files;
    /** Finding the groups lists the group files of every pack, this one's too: it has none then. */
    private final ThreadLocal<Boolean> asked = ThreadLocal.withInitial(() -> false);

    ItemGroupsPack(PackLocationInfo location, java.util.function.Supplier<Map<String, JsonObject>> files) {
        super(location);
        this.files = files;
    }

    public static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES || !ModList.get().isLoaded("emi")) return;
        if (!ModList.get().isLoaded("remi") && !ModList.get().isLoaded("emixx")) return;
        PackLocationInfo info = new PackLocationInfo("legacyconnector_item_groups", Component.literal("Legacy Connector: item groups"), PackSource.BUILT_IN,
                Optional.empty());
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo location) {
                return new ItemGroupsPack(location, ItemGroupsPack::files);
            }

            @Override
            public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                return new ItemGroupsPack(location, ItemGroupsPack::files);
            }
        };
        Pack pack = Pack.readMetaAndCreate(info, supplier, PackType.CLIENT_RESOURCES, new PackSelectionConfig(true, Pack.Position.BOTTOM, false));
        if (pack != null) event.addRepositorySource(consumer -> consumer.accept(pack));
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        if (!String.join("/", path).equals("pack.mcmeta")) return null;
        int format = net.minecraft.SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
        return bytes("{\"pack\":{\"description\":\"Item groups of legacy mods\",\"pack_format\":" + format + "}}");
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        return null;
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput out) {
        if (type != PackType.CLIENT_RESOURCES || !namespace.equals(NAMESPACE) || !path.equals(FOLDER) || asked.get()) return;
        asked.set(true);
        try {
            for (var file : files.get().entrySet()) {
                out.accept(ResourceLocation.fromNamespaceAndPath(NAMESPACE, FOLDER + "/" + file.getKey() + ".json"), bytes(file.getValue().toString()));
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.error("The items of legacy mods are not grouped", e);
        } finally {
            asked.remove();
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Set.of(NAMESPACE) : Set.of();
    }

    @Override
    public void close() {}

    private static IoSupplier<InputStream> bytes(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return () -> new ByteArrayInputStream(bytes);
    }

    private static Map<String, JsonObject> files() {
        Map<String, List<ItemStack>> listed = new LinkedHashMap<>();
        for (EmiStack s : EmiInside.known()) {
            ItemStack stack = s.getItemStack();
            if (!stack.isEmpty()) listed.computeIfAbsent(s.getId().toString(), k -> new ArrayList<>()).add(stack);
        }
        Map<String, JsonObject> out = new LinkedHashMap<>();
        Set<String> taken = new HashSet<>();
        boolean chosen = false;
        if (LegacyMods.hasFamily("1.7.10")) {
            int priority = CHOSEN;
            for (ItemGroups.Group g : Nei.groups(listed, taken)) out.put(g.key(), json(g, priority--));
            chosen = Nei.hasFile();
        }
        int packs = out.size();
        if (ItemGroupFinder.asked()) {
            int priority = FOUND;
            for (LegacyItemGroups.Group g : ItemGroupFinder.find(entries(listed, taken), chosen)) {
                out.putIfAbsent(g.key(), json(new ItemGroups.Group(g.key(), g.name(), g.items().stream().map(ResourceLocation::toString).toList()), priority--));
            }
        }
        LOG.info("Item groups for EMI: {} from NEI's file and old mods, {} from an addon", packs, out.size() - packs);
        return out;
    }

    private static JsonObject json(ItemGroups.Group group, int priority) {
        JsonObject json = new JsonObject();
        json.addProperty("type", "remi:group");
        json.addProperty("name", ItemGroups.title(group.name()));
        json.addProperty("priority", priority);
        JsonArray contents = new JsonArray();
        for (String id : group.ids()) {
            JsonObject item = new JsonObject();
            item.addProperty("type", "item");
            item.addProperty("id", id);
            contents.add(item);
        }
        json.add("contents", contents);
        return json;
    }

    private static List<LegacyItemGroups.Listed> entries(Map<String, List<ItemStack>> listed, Set<String> byPack) {
        Set<String> mods = new HashSet<>(), byTag = groupedByTag(listed);
        for (var mod : LegacyMods.all()) mods.add(mod.contentId);
        List<Function<ItemStack, Collection<String>>> dictionaries = new ArrayList<>();
        if (LegacyMods.hasFamily("1.7.10")) dictionaries.add(Nei::ores);
        if (LegacyMods.hasFamily("1.12.2")) dictionaries.add(Ores1122::of);
        List<LegacyItemGroups.Listed> out = new ArrayList<>(listed.size());
        listed.forEach((id, stacks) -> {
            ItemStack first = stacks.get(0);
            Set<String> ores = new LinkedHashSet<>();
            for (var dictionary : dictionaries) {
                try {
                    ores.addAll(dictionary.apply(first));
                } catch (RuntimeException | LinkageError e) {
                    LOG.debug("The ore names of {} could not be read: {}", id, e.toString());
                }
            }
            var grouped = byPack.contains(id) ? LegacyItemGroups.Grouped.BY_PACK : byTag.contains(id) ? LegacyItemGroups.Grouped.BY_TAG : LegacyItemGroups.Grouped.NOT;
            out.add(new LegacyItemGroups.Listed(ResourceLocation.parse(id), Collections.unmodifiableList(stacks), old(first, id.substring(0, id.indexOf(':')), mods),
                    Collections.unmodifiableSet(ores), grouped));
        });
        return out;
    }

    /** The old item a stack is of; the modern one for a mod whose items are modern ones; null for an item of no old mod. */
    private static Object old(ItemStack stack, String namespace, Set<String> mods) {
        if (stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder holder) return holder.legacyItem();
        if (stack.getItem() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item item) return item.legacy();
        return mods.contains(namespace) ? stack.getItem() : null;
    }

    /** What the add-on's own files group by a tag of the same name. */
    private static Set<String> groupedByTag(Map<String, List<ItemStack>> listed) {
        List<TagKey<net.minecraft.world.item.Item>> tags = new ArrayList<>();
        for (String namespace : List.of("c", "minecraft")) {
            for (ResourceLocation file : Minecraft.getInstance().getResourceManager()
                    .listResources(FOLDER, l -> l.getNamespace().equals(namespace) && l.getPath().endsWith(".json")).keySet()) {
                String name = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
                tags.add(TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.fromNamespaceAndPath(namespace, name)));
            }
        }
        Set<String> out = new HashSet<>();
        listed.forEach((id, stacks) -> {
            for (var tag : tags) if (stacks.get(0).is(tag)) out.add(id);
        });
        return out;
    }

    /** What needs the 1.7.10 classes. */
    private static final class Nei {
        static boolean hasFile() {
            return legacyconnector.v1_7_10.codechicken.nei.CollapsibleItems.mcc$hasFile();
        }

        static Collection<String> ores(ItemStack stack) {
            List<String> out = new ArrayList<>();
            var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
            for (int id : legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreIDs(legacy)) {
                out.add(legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.getOreName(id));
            }
            return out;
        }

        /** The groups of NEI's file and of mods; an item is in the first that takes all its stacks, for the add-on groups whole items. */
        static List<ItemGroups.Group> groups(Map<String, List<ItemStack>> listed, Set<String> taken) {
            legacyconnector.v1_7_10.codechicken.nei.CollapsibleItems.load();
            var groups = legacyconnector.v1_7_10.codechicken.nei.CollapsibleItems.mcc$groups();
            if (groups.isEmpty()) return List.of();
            Map<Integer, List<String>> members = new java.util.TreeMap<>();
            listed.forEach((id, stacks) -> {
                int in = -1;
                for (ItemStack stack : stacks) {
                    int of = legacyconnector.v1_7_10.codechicken.nei.CollapsibleItems.getGroupIndex(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack));
                    if (of < 0 || in >= 0 && of != in) return;
                    in = of;
                }
                members.computeIfAbsent(in, k -> new ArrayList<>()).add(id);
            });
            List<ItemGroups.Group> out = new ArrayList<>();
            members.forEach((index, ids) -> {
                List<String> names = new ArrayList<>();
                for (String id : ids) for (ItemStack s : listed.get(id)) names.add(s.getHoverName().getString());
                if (names.size() < 2) return;
                taken.addAll(ids);
                String given = groups.get(index).getDisplayName();
                out.add(new ItemGroups.Group("nei/" + groups.get(index).guid, given != null ? given : ItemGroups.nameOf(names), ids));
            });
            return out;
        }
    }

    /** What needs the 1.12.2 classes. */
    private static final class Ores1122 {
        static Collection<String> of(ItemStack stack) {
            List<String> out = new ArrayList<>();
            var legacy = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(stack);
            for (int id : legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOreIDs(legacy)) {
                out.add(legacyconnector.v1_12_2.net.minecraftforge.oredict.OreDictionary.getOreName(id));
            }
            return out;
        }
    }
}
