package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import java.util.Optional;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;

/**
 * Stands in for {@code AbstractCriterionTriggerInstance} (1.20.1): the base of a custom advancement trigger's condition object. It implements 1.21.1's
 * {@code SimpleInstance}; the JSON side ({@link #serializeToJson}) is what {@link LegacySimpleCriterionTrigger}'s codec calls.
 */
public abstract class LegacyCriterionInstance implements SimpleCriterionTrigger.SimpleInstance {
    private final ResourceLocation criterion;
    // mods' accessor mixins and reflection ask for the field by either name: the game's own of 1.20.1, and the one builds on other names carry
    private final ContextAwarePredicate player;
    private final ContextAwarePredicate playerPredicate;

    protected LegacyCriterionInstance(ResourceLocation criterion, ContextAwarePredicate player) {
        this.criterion = criterion;
        this.player = player;
        this.playerPredicate = player;
    }

    public ResourceLocation getCriterion() {
        return criterion;
    }

    public JsonObject serializeToJson(LegacySerializationContext context) {
        JsonObject json = new JsonObject();
        if (playerPredicate != null) {
            var element = CritCompat.toJson(playerPredicate);
            if (element != null && !(element.isJsonArray() && element.getAsJsonArray().isEmpty())) json.add("player", element);
        }
        return json;
    }

    /** 1.16's {@code getPlayerPredicate()}: the player conditions, never null (1.16 answered "any player" for none). */
    public ContextAwarePredicate getPlayerPredicate() {
        return playerPredicate != null ? playerPredicate : CritCompat.anyPlayer();
    }

    @Override
    public Optional<ContextAwarePredicate> player() {
        return Optional.ofNullable(playerPredicate);
    }
}
