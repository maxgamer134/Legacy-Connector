package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ImmutableMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;

/**
 * The work point 1.19.2/1.20.1 had in {@code ServerAdvancementManager.apply}: a mutable map of the parsed advancements' builders, handed to
 * {@code new AdvancementList().add(builders)}. 1.21.1 parses straight into holders; the layer's mixin runs {@code lc$legacyApply} after that, with the
 * builders map as a local and {@link #legacyListPoint} where the list was made, so legacy injections there (with their captured locals) still run, and
 * what they leave in the map is what loads.
 */
public final class Advancements1201 {
    private Advancements1201() {}

    /** The builders the parsed advancements answer, by id (each the advancement's own parent, display, rewards, criteria, requirements, telemetry flag). */
    public static Map<ResourceLocation, Advancement.Builder> builders(Map<ResourceLocation, AdvancementHolder> loaded) {
        Builders out = new Builders();
        for (var e : loaded.entrySet()) {
            Advancement.Builder b = builderOf(e.getValue().value());
            out.put(e.getKey(), b);
            out.made.put(b, e.getValue());
        }
        return out;
    }

    /** Stands for {@code new AdvancementList()}: the call legacy injections in {@code apply} were placed at. */
    public static void legacyListPoint() {}

    /**
     * The advancements to load after the legacy injections: an id whose builder is still the one made from it keeps its holder; a builder put in by an
     * injection is built.
     */
    public static Map<ResourceLocation, AdvancementHolder> kept(Map<ResourceLocation, AdvancementHolder> loaded, Map<ResourceLocation, Advancement.Builder> builders) {
        Map<Advancement.Builder, AdvancementHolder> made = builders instanceof Builders b ? b.made : Map.of();
        if (builders.size() == loaded.size() && builders.entrySet().stream().allMatch(e -> made.get(e.getValue()) == loaded.get(e.getKey()))) return loaded;
        ImmutableMap.Builder<ResourceLocation, AdvancementHolder> out = ImmutableMap.builder();
        for (var e : builders.entrySet()) {
            AdvancementHolder h = made.get(e.getValue());
            out.put(e.getKey(), h != null && h.id().equals(e.getKey()) ? h : e.getValue().build(e.getKey()));
        }
        return out.buildOrThrow();
    }

    static Advancement.Builder builderOf(Advancement a) {
        Advancement.Builder b = Advancement.Builder.recipeAdvancement();
        a.parent().ifPresent(b::parent);
        a.display().ifPresent(b::display);
        b.rewards(a.rewards());
        a.criteria().forEach(b::addCriterion);
        b.requirements(a.requirements());
        if (a.sendsTelemetryEvent()) b.sendsTelemetryEvent();
        return b;
    }

    /** A plain mutable map (1.19.2 handed a HashMap) that also remembers the holder each builder was made from. */
    private static final class Builders extends LinkedHashMap<ResourceLocation, Advancement.Builder> {
        final Map<Advancement.Builder, AdvancementHolder> made = new IdentityHashMap<>();
    }
}
