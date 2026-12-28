package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import java.util.Optional;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.SimpleCriterionTrigger;
import net.minecraft.resources.Identifier;

/**
 * Stands in for {@code AbstractCriterionTriggerInstance} (1.20.1): the base of a custom advancement trigger's condition object. It implements 1.21.1's
 * {@code SimpleInstance}; the JSON side ({@link #serializeToJson}) is what {@link LegacySimpleCriterionTrigger}'s codec calls.
 */
public abstract class LegacyCriterionInstance implements SimpleCriterionTrigger.SimpleInstance {
    private final Identifier criterion;
    private final ContextAwarePredicate player;

    protected LegacyCriterionInstance(Identifier criterion, ContextAwarePredicate player) {
        this.criterion = criterion;
        this.player = player;
    }

    public Identifier getCriterion() {
        return criterion;
    }

    public JsonObject serializeToJson(LegacySerializationContext context) {
        JsonObject json = new JsonObject();
        if (player != null) {
            var element = CritCompat.toJson(player);
            if (element != null && !(element.isJsonArray() && element.getAsJsonArray().isEmpty())) json.add("player", element);
        }
        return json;
    }

    /** 1.16's {@code getPlayerPredicate()}: the player conditions, never null (1.16 answered "any player" for none). */
    public ContextAwarePredicate getPlayerPredicate() {
        return player != null ? player : CritCompat.anyPlayer();
    }

    @Override
    public Optional<ContextAwarePredicate> player() {
        return Optional.ofNullable(player);
    }
}
