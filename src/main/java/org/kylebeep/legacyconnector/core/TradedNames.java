package org.kylebeep.legacyconnector.core;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.MissingContent.Kind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Names that stood for another block or item when a world was saved. The layer names the subtypes of old mods after what the mods call them, and where two have
 * one name the first gets it. Which one that is was not the same in every build and every game folder ({@link LearnedNames} keeps it beside the configs), so a
 * world moved to another folder can hold {@code mod:invar} for an axe head where {@code mod:invar} is a rod now. An alias cannot help: the name is taken.
 *
 * <p>{@code level.dat} says for every name what it stood for: the mod's own name and the subtype ({@link MissingContent}), which is what the old games went by.
 * {@link #find} compares that with today, {@link UnitWorlds} keeps the answer with the eras of the world and changes what was saved before.</p>
 */
final class TradedNames {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/MissingMappings");
    /** The kinds named after what a mod calls them; the others have the mod's own name. */
    private static final List<Kind> KINDS = List.of(Kind.BLOCK, Kind.ITEM);

    private TradedNames() {}

    /** A mod's own name and the subtype. */
    private record Own(String name, int meta) {
        static Own of(CompoundTag e) {
            return new Own(MissingContent.nameOf(e), e.getInt("M"));
        }
    }

    /** What one version's list says about one kind. */
    private static final class Names {
        final Map<ResourceLocation, Set<Own>> owns = new LinkedHashMap<>();
        final Map<Own, Set<ResourceLocation>> ids = new HashMap<>();
        private final boolean items;

        Names(CompoundTag kinds, Kind kind) {
            ListTag list = kinds.getList(kind.key, Tag.TAG_COMPOUND);
            Set<Integer> forms = MissingContent.formsIn(list);
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation id = forms.contains(i) ? null : ResourceLocation.tryParse(list.getCompound(i).getString("K"));
                if (id == null) continue;
                Own own = Own.of(list.getCompound(i));
                owns.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(own);
                ids.computeIfAbsent(own, k -> new LinkedHashSet<>()).add(id);
            }
            items = kind == Kind.ITEM;
        }

        /**
         * What the name stood for, or null when that cannot be told. Builds up to 0.6.3 gave two subtypes of one item that came out with one name the first's
         * modern item, and list both under it. An item's subtypes are listed in the order they were registered, so it was the first. Two items are not:
         * subtypes found late stand among their item's. Blocks with subtypes list the block first, whichever it holds.
         */
        Own own(ResourceLocation id) {
            Set<Own> all = owns.get(id);
            if (all == null) return null;
            Own first = all.iterator().next();
            return all.size() == 1 || items && all.stream().allMatch(o -> o.name.equals(first.name)) ? first : null;
        }
    }

    /** Whether a key of an era is a name's ({@code item mod:invar}); the others are namespaces, which have no space. */
    static boolean isName(String key) {
        return key.indexOf(' ') > 0;
    }

    private static String key(Kind kind, ResourceLocation id) {
        return kind.key + " " + id;
    }

    /** What a name stood for, as it is kept: version, subtype, 1 for the deepslate form of that, the mod's own name (which may have spaces). */
    private static String fact(String version, Own own, boolean form) {
        return version + " " + own.meta + " " + (form ? 1 : 0) + " " + own.name;
    }

    /**
     * The names of a world that are something else's today. {@code saved}: {@link MissingContent#KEY} of its {@code level.dat}; {@code today}: the same lists of
     * this start. A name whose own thing is gone as well stays as it is: that is also what a mod looks like that gave its thing another name of its own.
     */
    static Map<String, String> find(CompoundTag saved, CompoundTag today) {
        Map<String, String> out = new TreeMap<>();
        Set<String> untold = new LinkedHashSet<>();
        CompoundTag versions = saved.getCompound("names"), aliases = saved.getCompound("aliases");
        for (String version : versions.getAllKeys()) {
            if (!today.contains(version, Tag.TAG_COMPOUND)) continue;
            for (Kind kind : KINDS) {
                Names then = new Names(versions.getCompound(version), kind), now = new Names(today.getCompound(version), kind);
                then.owns.keySet().forEach(id -> {
                    Own own = then.own(id);
                    if (own != null) compare(version, kind, id, own, now, out, untold);
                });
                // a name that only led somewhere in that world and is taken by now: what was not read since still holds it
                ListTag led = aliases.getList(kind.key, Tag.TAG_COMPOUND);
                for (int i = 0; i < led.size(); i++) {
                    ResourceLocation from = ResourceLocation.tryParse(led.getCompound(i).getString("K")), to = ResourceLocation.tryParse(led.getCompound(i).getString("V"));
                    Own own = from == null || to == null || then.owns.containsKey(from) ? null : then.own(to);
                    if (own != null && kind.registry.containsKey(from)) compare(version, kind, from, own, now, out, untold);
                }
                forms(version, kind, versions.getCompound(version), then, now, out);
            }
        }
        if (!untold.isEmpty()) {
            LOG.warn("{} name(s) of this world are something else's today, and what they stood for is gone, or what has the name now is on no list. They are read as what has the name now: {}", untold.size(),
                    sample(untold));
        }
        return out;
    }

    /**
     * Builds up to 0.6.2 kept the names beside the configs only. A world of theirs that comes without that folder cannot say what its names stood for, and the
     * names alone do not tell: that is said, not guessed. Returns the build, or null when there is nothing to say.
     */
    static String unlisted(CompoundTag root, CompoundTag today, boolean learned) {
        if (learned || today.isEmpty() || root.contains(MissingContent.KEY)) return null;
        for (Tag t : root.getCompound("fml").getList("LoadingModList", Tag.TAG_COMPOUND)) {
            CompoundTag mod = (CompoundTag) t;
            if (mod.getString("ModId").equals("legacyconnector")) return mod.getString("ModVersion");
        }
        return null;
    }

    static void tellUnlisted(CompoundTag root, CompoundTag today) {
        String build = unlisted(root, today, LearnedNames.found());
        if (build != null) {
            LOG.warn("This world was saved by Legacy Connector {} and has no list of its old mods' names, and this game folder came without config/legacyconnector/"
                    + "learned-names.txt. Some blocks and items may be missing or be another kind of the same mod. Close the world without saving, take a copy of it "
                    + "and bring the folder config/legacyconnector of the old instance along", build);
        }
    }

    private static void compare(String version, Kind kind, ResourceLocation id, Own own, Names now, Map<String, String> out, Set<String> untold) {
        ResourceLocation found = found(kind, id);
        if (found == null) return; // nobody has it: MissingContent finds its thing
        Set<Own> there = now.owns.get(found);
        Set<ResourceLocation> ids = now.ids.get(own);
        if (there != null && there.contains(own) || ids != null && ids.contains(found)) return;
        if (ids == null) {
            if (there != null) untold.add(id + " (" + own.name + (own.meta == 0 ? "" : ":" + own.meta) + ")");
        } else if (there == null) {
            // the same name in another namespace: a mod that is there in two versions, which UnitWorlds settles for the whole namespace
            if (ids.stream().noneMatch(i -> i.getPath().equals(found.getPath()))) untold.add(id + " (" + own.name + (own.meta == 0 ? "" : ":" + own.meta) + ", now " + ids.iterator().next() + ")");
        } else {
            out.put(key(kind, id), fact(version, own, false));
        }
    }

    /** What has the name today, itself or by a former name known without a world; null for nothing. */
    private static ResourceLocation found(Kind kind, ResourceLocation id) {
        Registry<?> registry = kind.registry;
        if (registry.containsKey(id)) return id;
        if (MissingContent.ofAWorld(kind, id)) return null;
        ResourceLocation found = registry.resolve(id);
        return registry.containsKey(found) ? found : null;
    }

    /** The deepslate forms of ores are called after them ({@link TwinNames}) and change hands with them. */
    private static void forms(String version, Kind kind, CompoundTag kinds, Names then, Names now, Map<String, String> out) {
        Map<ResourceLocation, Own> forms = new LinkedHashMap<>();
        ListTag listed = kinds.getCompound(MissingContent.TWINS).getList(kind.key, Tag.TAG_COMPOUND);
        for (int i = 0; i < listed.size(); i++) {
            ResourceLocation form = ResourceLocation.tryParse(listed.getCompound(i).getString("K")), ore = ResourceLocation.tryParse(listed.getCompound(i).getString("B"));
            Set<Own> owns = form == null || ore == null ? null : then.owns.get(ore);
            if (owns != null && owns.size() == 1) forms.put(form, owns.iterator().next());
        }
        if (!kinds.contains(MissingContent.TWINS)) { // a build that kept no list of them
            then.owns.forEach((id, owns) -> {
                if (owns.size() != 1) return;
                Own own = owns.iterator().next();
                forms.putIfAbsent(id.withSuffix(TwinNames.SUFFIX), own);
                if (own.meta != 0) for (ResourceLocation stem : then.ids.getOrDefault(new Own(own.name, 0), Set.of())) forms.putIfAbsent(stem.withSuffix(TwinNames.SUFFIX + "_" + own.meta), own);
            });
        }
        forms.forEach((form, own) -> {
            ResourceLocation found = then.owns.containsKey(form) ? null : found(kind, form), ore = found == null ? null : TwinNames.oreOf(kind.registry, found);
            // no form is made of it any more (TwinNames.dropped): the name leads to what has the ore's name now
            if (found != null && ore == null) ore = TwinNames.oreOf(kind.registry, form);
            Set<ResourceLocation> ids = now.ids.get(own);
            if (ore != null && ids != null && !ids.contains(ore)) out.put(key(kind, form), fact(version, own, true));
        });
    }

    /** Today's names for the ones kept in an era: {@code item mod:invar} to {@code mod:axe_invar}. One that is right again, or whose thing is gone, is left out. */
    static Map<String, String> today(Map<String, String> era, CompoundTag today) {
        Map<String, String> out = new HashMap<>();
        Map<String, Names> lists = new HashMap<>();
        era.forEach((key, fact) -> {
            if (!isName(key)) return;
            String[] parts = fact.split(" ", 4);
            Kind kind = KINDS.stream().filter(k -> key.startsWith(k.key + " ")).findFirst().orElse(null);
            ResourceLocation id = kind == null ? null : ResourceLocation.tryParse(key.substring(kind.key.length() + 1));
            if (id == null || parts.length < 4 || !parts[1].matches("\\d{1,9}")) return;
            Names now = lists.computeIfAbsent(parts[0] + " " + kind.key, k -> new Names(today.getCompound(parts[0]), kind));
            Set<ResourceLocation> ids = now.ids.get(new Own(parts[3], Integer.parseInt(parts[1])));
            if (ids == null) return;
            ResourceLocation found = found(kind, id), to = ids.iterator().next();
            if (parts[2].equals("1")) {
                to = TwinNames.twinOf(kind.registry, to);
                if (to.equals(found)) return;
            } else if (found != null && ids.contains(found)) {
                return;
            }
            out.put(key, to.toString());
        });
        return out;
    }

    /** {@code name} of something saved when {@code names} held; the name itself when it is none of them. */
    static String of(Map<String, String> names, UnitWorlds.What what, String name) {
        if (names.isEmpty() || what != UnitWorlds.What.BLOCK && what != UnitWorlds.What.ITEM) return name;
        return names.getOrDefault((what == UnitWorlds.What.BLOCK ? Kind.BLOCK : Kind.ITEM).key + " " + name, name);
    }

    static String sample(java.util.Collection<String> names) {
        return String.join(", ", names.stream().limit(20).toList()) + (names.size() > 20 ? " and " + (names.size() - 20) + " more" : "");
    }
}
