package org.kylebeep.legacyconnector.v1_13_2.migrate;

import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import java.util.function.BooleanSupplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper;
import legacyconnector.v1_20_1.net.minecraftforge.common.crafting.conditions.IConditionSerializer;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;

/** Recipe conditions of Forge 25, registered as today's ({@link ConditionSerializer1132}). */
public final class Conditions1132 {
    private Conditions1132() {}

    /** {@code CraftingHelper.register(id, serializer)}. */
    public static ConditionSerializer1132 register(Identifier id, ConditionSerializer1132 serializer) {
        CraftingHelper.register(new IConditionSerializer<Parsed>() {
            @Override
            public void write(JsonObject json, Parsed value) {
                for (var e : value.json.entrySet()) if (!e.getKey().equals("type")) json.add(e.getKey(), e.getValue());
            }

            @Override
            public Parsed read(JsonObject json) {
                return new Parsed(id, json, serializer.parse(json));
            }

            @Override
            public Identifier getID() {
                return id;
            }
        });
        return serializer;
    }

    /** {@code CraftingHelper.getCondition(JsonObject)}: the mods' own as they answer, the game's and the newer ones in the context of the running reload. */
    public static BooleanSupplier getCondition(JsonObject json) {
        ICondition condition = CraftingHelper.getCondition(json);
        return () -> org.kylebeep.legacyconnector.v1_18_2.migrate.Misc1182.testCondition(condition);
    }

    /** A condition such a serializer read. */
    private record Parsed(Identifier id, JsonObject json, BooleanSupplier answer) implements ICondition {
        @Override
        public boolean test(IContext context) {
            return answer.getAsBoolean();
        }

        @Override
        @SuppressWarnings("unchecked")
        public MapCodec<? extends ICondition> codec() {
            return CraftingHelper.conditionCodecOf(id);
        }
    }
}
