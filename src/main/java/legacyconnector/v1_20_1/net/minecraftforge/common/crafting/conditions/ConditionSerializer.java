package legacyconnector.v1_20_1.net.minecraftforge.common.crafting.conditions;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.conditions.ICondition;

/**
 * The serializers of Forge 1.20.1's built-in recipe conditions (each {@code <Name>Condition$Serializer} facade beside this class), which NeoForge 1.21.1 replaced by a codec
 * on each condition. A mod hands one with a condition to code that writes the condition into JSON (a recipe's output condition for a data writer):
 * {@code write} fills the condition's members through NeoForge's codec and {@code getID} answers the type NeoForge reads them under, so the JSON written
 * is a condition NeoForge loads; {@code read} parses the same members back.
 */
public class ConditionSerializer<T extends ICondition> implements IConditionSerializer<T> {
    private final Identifier id;
    private final MapCodec<T> codec;

    protected ConditionSerializer(String path, MapCodec<T> codec) {
        this.id = Identifier.fromNamespaceAndPath("neoforge", path);
        this.codec = codec;
    }

    @Override
    public void write(JsonObject json, T value) {
        JsonElement out = codec.codec().encodeStart(JsonOps.INSTANCE, value).getOrThrow(JsonParseException::new);
        if (out instanceof JsonObject members) for (var e : members.entrySet()) json.add(e.getKey(), e.getValue());
    }

    @Override
    public T read(JsonObject json) {
        JsonObject members = json.deepCopy();
        members.remove("type");
        return codec.codec().parse(JsonOps.INSTANCE, members).getOrThrow(JsonParseException::new);
    }

    @Override
    public Identifier getID() {
        return id;
    }
}
