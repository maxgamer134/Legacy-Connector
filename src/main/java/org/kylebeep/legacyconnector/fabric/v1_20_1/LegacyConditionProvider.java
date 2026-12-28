package org.kylebeep.legacyconnector.fabric.v1_20_1;

import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;

/**
 * Fabric API 1.20.1's {@code ConditionJsonProvider}, gone in 1.21.1: what a mod's data generator writes a load condition with. Conditions are
 * read through {@link FabricConditions}; this only lets the classes that implement it load.
 */
public interface LegacyConditionProvider {
    Identifier getConditionId();

    void writeParameters(JsonObject object);

    default JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("condition", getConditionId().toString());
        writeParameters(object);
        return object;
    }
}
