package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.16's to 1.20.1's {@code Advancement.Builder.fromJson(json, context)}: 1.21.1 reads an advancement with a codec. A mod's mixin of it (Abnormals Core: an event
 * that lets mods change each advancement as it is built) moves here (mixin-targets C row). When one did, each advancement a data load read goes through
 * {@link #fromJson}, which holds the old method's locals with the values the game read, and the builder it answers is what loads.
 */
public final class AdvancementJson1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Advancements");
    private static final ThreadLocal<Advancement> READ = new ThreadLocal<>();

    private AdvancementJson1201() {}

    /** The advancements to load ({@code json}: the files they were read from). */
    public static Map<Identifier, AdvancementHolder> built(Map<Identifier, AdvancementHolder> read, Map<Identifier, JsonElement> json) {
        if (!MixedIn1201.any(AdvancementJson1201.class)) return read;
        return built(read, json, AdvancementJson1201::fromJson);
    }

    static Map<Identifier, AdvancementHolder> built(Map<Identifier, AdvancementHolder> read, Map<Identifier, JsonElement> json,
            java.util.function.BiFunction<JsonObject, LegacyDeserializationContext, Advancement.Builder> fromJson) {
        ImmutableMap.Builder<Identifier, AdvancementHolder> out = ImmutableMap.builder();
        boolean logged = false;
        for (var e : read.entrySet()) {
            AdvancementHolder holder = e.getValue();
            READ.set(holder.value());
            try {
                JsonObject file = json.get(e.getKey()) instanceof JsonObject o ? o : new JsonObject();
                Advancement.Builder builder = fromJson.apply(file, new LegacyDeserializationContext(e.getKey()));
                Advancement b = builder.build(e.getKey()).value();
                Advancement made = new Advancement(b.parent(), b.display(), b.rewards(), AdvancementFields1201.changed(b.criteria()), b.requirements(),
                        b.sendsTelemetryEvent() || holder.value().sendsTelemetryEvent(), holder.value().name());
                if (!made.equals(holder.value())) holder = new AdvancementHolder(e.getKey(), made);
            } catch (RuntimeException | LinkageError x) {
                if (!logged) LOG.warn("A mod's change of the advancement {} failed; it loads as its file says (further ones are not logged)", e.getKey(), x);
                logged = true;
            } finally {
                READ.remove();
            }
            out.put(e.getKey(), holder);
        }
        return out.buildOrThrow();
    }

    /** The old method, its locals in the old order up to the {@code new} mods inject at. */
    public static Advancement.Builder fromJson(JsonObject json, LegacyDeserializationContext context) {
        Identifier parent = READ.get().parent().orElse(null);
        DisplayInfo display = READ.get().display().orElse(null);
        AdvancementRewards rewards = READ.get().rewards();
        Map<String, Criterion<?>> criteria = new LinkedHashMap<>(READ.get().criteria());
        JsonArray requirements = GsonHelper.getAsJsonArray(json, "requirements", new JsonArray());
        String[][] names = AdvancementFields1201.names(READ.get().requirements());
        boolean telemetry = READ.get().sendsTelemetryEvent();
        return fill(new Advancement.Builder(), parent, display, rewards, criteria, names, telemetry);
    }

    /** {@code new Advancement.Builder(parent, display, rewards, criteria, requirements)} (to 1.19.2). */
    public static Advancement.Builder newBuilder(Identifier parent, DisplayInfo display, AdvancementRewards rewards, Map<String, Criterion<?>> criteria,
            String[][] requirements) {
        return fill(new Advancement.Builder(), parent, display, rewards, criteria, requirements, false);
    }

    /** {@code new Advancement.Builder(parent, display, rewards, criteria, requirements, sendsTelemetryEvent)} (1.20.1). */
    public static Advancement.Builder newBuilder(Identifier parent, DisplayInfo display, AdvancementRewards rewards, Map<String, Criterion<?>> criteria,
            String[][] requirements, boolean telemetry) {
        return fill(new Advancement.Builder(), parent, display, rewards, criteria, requirements, telemetry);
    }

    private static Advancement.Builder fill(Advancement.Builder builder, Identifier parent, DisplayInfo display, AdvancementRewards rewards,
            Map<String, Criterion<?>> criteria, String[][] requirements, boolean telemetry) {
        if (parent != null) builder.parent(parent);
        if (display != null) builder.display(display);
        builder.rewards(rewards == null ? AdvancementRewards.EMPTY : rewards);
        if (criteria != null) criteria.forEach(builder::addCriterion);
        if (requirements != null) builder.requirements(AdvancementFields1201.requirements(requirements));
        return telemetry ? builder.sendsTelemetryEvent() : builder;
    }
}
