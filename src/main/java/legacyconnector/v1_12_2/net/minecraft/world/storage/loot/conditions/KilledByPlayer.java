package legacyconnector.v1_12_2.net.minecraft.world.storage.loot.conditions;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootContext;

/** 1.12.2 loot condition: the looted entity was (or, inverted, was not) killed by a player. */
public class KilledByPlayer implements LootCondition {
    private final boolean inverse;

    public KilledByPlayer(boolean inverse) {
        this.inverse = inverse;
    }

    /** What the game wrote of it into a table's JSON. */
    public void mcc$write(com.google.gson.JsonObject json, com.google.gson.JsonSerializationContext context) {
        json.addProperty("inverse", inverse);
    }

    @Override
    public boolean testCondition(Random rand, LootContext context) {
        boolean byPlayer = context.getKillerPlayer() != null;
        return byPlayer == !inverse;
    }
}
