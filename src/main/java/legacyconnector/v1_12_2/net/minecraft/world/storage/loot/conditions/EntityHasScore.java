package legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.ScoreObjective;
import legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard;
import legacyconnector.v1_12_2.net.minecraft.util.JsonUtils;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.RandomValueRange;

/** 1.12.2 loot condition: the entity has each of the scores, within its range (without such an entity it fails). */
public class EntityHasScore implements LootCondition {
    private final Map<String, RandomValueRange> scores;
    private final LootContext.EntityTarget target;

    public EntityHasScore(Map<String, RandomValueRange> scores, LootContext.EntityTarget target) {
        this.scores = scores;
        this.target = target;
    }

    @Override
    public boolean testCondition(Random rand, LootContext context) {
        Entity entity = context.getEntity(target);
        if (entity == null) return false;
        Scoreboard board = Entity.mcc$get$world(entity).getScoreboard();
        for (var score : scores.entrySet()) if (!entityScoreMatch(entity, board, score.getKey(), score.getValue())) return false;
        return true;
    }

    protected boolean entityScoreMatch(Entity entity, Scoreboard board, String name, RandomValueRange range) {
        ScoreObjective objective = board.getObjective(name);
        if (objective == null) return false;
        String holder = entity instanceof EntityPlayerMP ? entity.getName() : entity.getCachedUniqueIdString();
        return board.entityHasObjective(holder, objective) && range.isInRange(board.getOrCreateScore(holder, objective).getScorePoints());
    }

    public static class Serializer extends LootCondition.Serializer<EntityHasScore> {
        protected Serializer() {
            super(new ResourceLocation("entity_scores"), EntityHasScore.class);
        }

        /** For the registration of the game's own types. */
        public static Serializer mcc$make() {
            return new Serializer();
        }

        @Override
        public void serialize(JsonObject json, EntityHasScore value, JsonSerializationContext context) {
            JsonObject all = new JsonObject();
            for (var score : value.scores.entrySet()) all.add(score.getKey(), context.serialize(score.getValue()));
            json.add("scores", all);
            json.add("entity", context.serialize(value.target));
        }

        @Override
        public EntityHasScore deserialize(JsonObject json, JsonDeserializationContext context) {
            Map<String, RandomValueRange> scores = new LinkedHashMap<>();
            for (var score : JsonUtils.getJsonObject(json, "scores").entrySet())
                scores.put(score.getKey(), JsonUtils.deserializeClass(score.getValue(), "score", context, RandomValueRange.class));
            return new EntityHasScore(scores, JsonUtils.deserializeClass(json, "entity", context, LootContext.EntityTarget.class));
        }
    }
}
