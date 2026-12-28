package legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

/** Reads the model files that name this loader, as in NeoForge for Minecraft 1.21.1. */
public interface IGeometryLoader<T extends IUnbakedGeometry<T>> {
    T read(JsonObject json, JsonDeserializationContext context) throws JsonParseException;
}
