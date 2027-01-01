package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MissingMappings1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The names of the deepslate forms the layer gives old mods' ores. No mod knows them, so nobody answers for one that is gone: a form is called after its ore
 * ({@code ore_deepslate}, a subtype's block {@code ore_deepslate_3}), and goes where its ore goes. Every former name of an ore has the forms' names with it.
 */
public final class TwinNames {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/MissingMappings");
    public static final String SUFFIX = "_deepslate";

    /** {@code base}: the ore itself; {@code stem}: what the name is made of, for a subtype's block the ore's first block. */
    private record Twin(String version, ResourceLocation id, ResourceLocation base, ResourceLocation stem) {
        /** The form's name after another name of the stem. */
        ResourceLocation after(ResourceLocation name) {
            return name.withSuffix(id.getPath().substring(stem.getPath().length()));
        }
    }

    private static final Map<Registry<?>, List<Twin>> TWINS = new IdentityHashMap<>();

    private TwinNames() {}

    /** A form that was registered, or whose name reads as the ore because it gets none. */
    public static void note(String version, Registry<?> registry, ResourceLocation id, ResourceLocation base) {
        note(version, registry, id, base, base);
    }

    public static synchronized void note(String version, Registry<?> registry, ResourceLocation id, ResourceLocation base, ResourceLocation stem) {
        if (!id.getNamespace().equals(stem.getNamespace()) || !id.getPath().startsWith(stem.getPath())) {
            LOG.warn("The deepslate form {} is not called after {}: it does not follow its ore", id, stem);
            return;
        }
        List<Twin> all = TWINS.computeIfAbsent(registry, r -> new ArrayList<>());
        if (all.stream().noneMatch(t -> t.id.equals(id))) all.add(new Twin(version, id, base, stem));
    }

    /**
     * The name of a form an earlier build may have made and this one does not, asked when everything is registered: what a world holds under it, standing
     * or in a chest, is what the form was made from. Whether it got one was decided by rules that changed since, so the name is known either way.
     */
    public static synchronized boolean dropped(String version, Registry<?> registry, ResourceLocation id, ResourceLocation base, ResourceLocation stem) {
        if (registry.containsKey(id) || !registry.containsKey(registry.resolve(base)) || !registry.resolve(id).equals(id)) return false;
        try {
            registry.addAlias(id, base);
        } catch (RuntimeException e) {
            LOG.debug("Alias {} -> {} not added: {}", id, base, e.getMessage());
            return false;
        }
        note(version, registry, id, base, stem);
        return true;
    }

    private static List<Twin> of(Registry<?> registry) {
        return TWINS.getOrDefault(registry, List.of());
    }

    /** When everything is registered: the former names the ores have by now. */
    public static synchronized void aliasFormer() {
        int added = 0;
        for (Registry<?> registry : List.<Registry<?>>of(BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM)) {
            Map<ResourceLocation, ResourceLocation> aliases = MissingMappings1201.aliasMap(registry);
            if (aliases == null || of(registry).isEmpty()) continue;
            Map<ResourceLocation, List<Twin>> byStem = new java.util.HashMap<>();
            for (Twin t : of(registry)) byStem.computeIfAbsent(t.stem, k -> new ArrayList<>()).add(t);
            for (ResourceLocation former : List.copyOf(aliases.keySet())) {
                for (Twin t : byStem.getOrDefault(registry.resolve(former), List.of())) if (add(registry, t.after(former), t.id)) added++;
            }
        }
        if (added > 0) LOG.info("{} former name(s) of deepslate ores are known", added);
    }

    /** One more former name of an ore, for as long as the game runs. */
    public static synchronized void aliasFormer(Registry<?> registry, ResourceLocation former) {
        ResourceLocation now = registry.resolve(former);
        for (Twin t : of(registry)) if (t.stem.equals(now)) add(registry, t.after(former), t.id);
    }

    private static boolean add(Registry<?> registry, ResourceLocation from, ResourceLocation to) {
        if (from.equals(to) || registry.containsKey(from) || !registry.containsKey(registry.resolve(to)) || !registry.resolve(from).equals(from)) return false;
        // as BlockBridge.aliasRenamed: the item of a block of that name
        if (registry == BuiltInRegistries.ITEM && BuiltInRegistries.BLOCK.containsKey(from)) return false;
        try {
            registry.addAlias(from, to);
            return true;
        } catch (RuntimeException e) {
            LOG.debug("Alias {} -> {} not added: {}", from, to, e.getMessage());
            return false;
        }
    }

    /**
     * The names a world may hold for the forms of an ore it calls {@code former}, with what they are now that {@code former} is {@code now}. Another mod's ore
     * has no form of ours: its own deepslate ore, else the ore itself.
     */
    public static synchronized Map<ResourceLocation, ResourceLocation> following(Registry<?> registry, ResourceLocation former, ResourceLocation now) {
        Map<ResourceLocation, ResourceLocation> out = new LinkedHashMap<>();
        if (registry != BuiltInRegistries.BLOCK && registry != BuiltInRegistries.ITEM || former.getPath().contains(SUFFIX)) return out;
        ResourceLocation ore = registry.resolve(now);
        for (Twin t : of(registry)) if (t.stem.equals(ore)) out.put(t.after(former), t.id);
        ResourceLocation deep = twinOf(registry, ore);
        if (!deep.equals(ore) || soundsLikeOre(former)) out.putIfAbsent(former.withSuffix(SUFFIX), deep);
        out.keySet().removeIf(name -> registry.containsKey(name) || !registry.resolve(name).equals(name));
        return out;
    }

    /** A world saved without a list of the forms: whether it may hold one of this. */
    public static boolean soundsLikeOre(ResourceLocation id) {
        return ORE.matcher(id.getPath()).find();
    }

    private static final java.util.regex.Pattern ORE = java.util.regex.Pattern.compile("(^|[^a-z])ore|ores?($|[^a-z])");

    /** The ore a form of ours is made from; null for anything else. */
    static synchronized ResourceLocation oreOf(Registry<?> registry, ResourceLocation form) {
        for (Twin t : of(registry)) if (t.id.equals(form)) return t.base;
        return null;
    }

    /** The deepslate form of an ore, or the ore when it has none. */
    static synchronized ResourceLocation twinOf(Registry<?> registry, ResourceLocation ore) {
        for (Twin t : of(registry)) if (t.base.equals(ore) && registry.containsKey(registry.resolve(t.id))) return registry.resolve(t.id);
        for (ResourceLocation name : List.of(ore.withPrefix("deepslate_"), ore.withSuffix(SUFFIX))) if (registry.containsKey(name)) return name;
        return ore;
    }

    /** The forms a version's ores have, for the names a world is saved with: {@code K} the form, {@code B} its ore. */
    static synchronized CompoundTag saved(String version) {
        CompoundTag out = new CompoundTag();
        for (var kind : List.of(MissingContent.Kind.BLOCK, MissingContent.Kind.ITEM)) {
            ListTag list = new ListTag();
            for (Twin t : of(kind.registry())) {
                if (!t.version.equals(version) || !kind.registry().containsKey(t.id)) continue;
                CompoundTag e = new CompoundTag();
                e.putString("K", t.id.toString());
                e.putString("B", t.base.toString());
                list.add(e);
            }
            if (!list.isEmpty()) out.put(kind.key, list);
        }
        return out;
    }

    /** For tests. */
    static synchronized void forget(String version) {
        TWINS.values().forEach(all -> all.removeIf(t -> t.version.equals(version)));
    }
}
