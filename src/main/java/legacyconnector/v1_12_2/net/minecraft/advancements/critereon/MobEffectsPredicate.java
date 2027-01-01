package legacyconnector.v1_12_2.net.minecraft.advancements.critereon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/** The potion effects an entity must have, each with amplifier and duration ranges and the ambient and visible flags (1.12's predicate). */
public class MobEffectsPredicate {
    public static final MobEffectsPredicate ANY = new MobEffectsPredicate(java.util.Collections.emptyMap());
    private final Map<Potion, InstancePredicate> effects;

    public MobEffectsPredicate(Map<Potion, InstancePredicate> effects) {
        this.effects = effects == null ? java.util.Collections.emptyMap() : effects;
    }

    public boolean test(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        if (this == ANY || effects.isEmpty()) return true;
        if (entity == null || !(entity.mcc$modern() instanceof net.minecraft.world.entity.LivingEntity living)) return false;
        for (var e : effects.entrySet()) {
            ResourceLocation id = Potion.REGISTRY.getNameForObject(e.getKey());
            var effect = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getHolder(id.mcc$modern()).orElse(null);
            var instance = effect == null ? null : living.getEffect(effect);
            if (instance == null || !e.getValue().test(instance)) return false;
        }
        return true;
    }

    public static MobEffectsPredicate deserialize(JsonElement element) {
        if (element == null || element.isJsonNull()) return ANY;
        Map<Potion, InstancePredicate> out = new LinkedHashMap<>();
        for (var e : element.getAsJsonObject().entrySet()) {
            Potion potion = Potion.REGISTRY.getObject(new ResourceLocation(e.getKey()));
            if (potion == null) throw new com.google.gson.JsonSyntaxException("Unknown effect '" + e.getKey() + "'");
            out.put(potion, InstancePredicate.deserialize(e.getValue().getAsJsonObject()));
        }
        return new MobEffectsPredicate(out);
    }

    /** 1.12's JSON of this condition, JSON null for any effects. */
    public JsonElement mcc$json() {
        if (effects.isEmpty()) return com.google.gson.JsonNull.INSTANCE;
        JsonObject o = new JsonObject();
        for (var e : effects.entrySet()) {
            ResourceLocation id = Potion.REGISTRY.getNameForObject(e.getKey());
            if (id != null) o.add(id.toString(), e.getValue().mcc$json());
        }
        return o;
    }

    /** Amplifier and duration ranges by effect id, as {@link EntityPredicate} keeps them. */
    Map<ResourceLocation, MinMaxBounds[]> mcc$bounds() {
        if (effects.isEmpty()) return null;
        Map<ResourceLocation, MinMaxBounds[]> out = new LinkedHashMap<>();
        for (var e : effects.entrySet()) {
            ResourceLocation id = Potion.REGISTRY.getNameForObject(e.getKey());
            if (id != null) out.put(id, new MinMaxBounds[] {e.getValue().amplifier, e.getValue().duration});
        }
        return out;
    }

    /** The condition on one effect. */
    public static class InstancePredicate {
        private final MinMaxBounds amplifier;
        private final MinMaxBounds duration;
        private final Boolean ambient;
        private final Boolean visible;

        public InstancePredicate() {
            this(MinMaxBounds.UNBOUNDED, MinMaxBounds.UNBOUNDED, null, null);
        }

        public InstancePredicate(MinMaxBounds amplifier, MinMaxBounds duration, Boolean ambient, Boolean visible) {
            this.amplifier = amplifier == null ? MinMaxBounds.UNBOUNDED : amplifier;
            this.duration = duration == null ? MinMaxBounds.UNBOUNDED : duration;
            this.ambient = ambient;
            this.visible = visible;
        }

        boolean test(net.minecraft.world.effect.MobEffectInstance effect) {
            if (!amplifier.test(effect.getAmplifier()) || !duration.test(org.kylebeep.legacyconnector.core.EndlessEffects.toOld(effect))) return false;
            if (ambient != null && ambient != effect.isAmbient()) return false;
            return visible == null || visible == effect.isVisible();
        }

        public static InstancePredicate deserialize(JsonObject o) {
            return new InstancePredicate(MinMaxBounds.deserialize(o.get("amplifier")), MinMaxBounds.deserialize(o.get("duration")),
                    o.has("ambient") ? o.get("ambient").getAsBoolean() : null, o.has("visible") ? o.get("visible").getAsBoolean() : null);
        }

        public JsonObject mcc$json() {
            return org.kylebeep.legacyconnector.v1_12_2.advancement.LegacyJson1122.obj("amplifier", amplifier, "duration", duration, "ambient", ambient, "visible", visible);
        }
    }
}
