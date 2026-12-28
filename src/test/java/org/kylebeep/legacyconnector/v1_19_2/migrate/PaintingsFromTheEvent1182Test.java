package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat;

/**
 * A painting registered into the registry of {@code RegistryEvent.Register<Motive>} is written as data, with the picture of its own id; two of the same size
 * are equal records and stay two paintings.
 */
class PaintingsFromTheEvent1182Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void eachIsWrittenWithItsOwnPicture() {
        ForgeRegistryWrapper registry = new ForgeRegistryWrapper(Registries.PAINTING_VARIANT);
        Identifier poker = Identifier.parse("paintingevent:poker"), boat = Identifier.parse("paintingevent:boat");
        PaintingVariant first = RoundCompat.newPaintingVariant(32, 16), second = RoundCompat.newPaintingVariant(32, 16);
        registry.register(poker, first);
        registry.register(boat, second);
        assertEquals(poker, WorldgenData1192.idOf(Registries.PAINTING_VARIANT, first));
        assertEquals(boat, WorldgenData1192.idOf(Registries.PAINTING_VARIANT, second));
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        WorldgenData1192.files(out);
        for (Identifier id : new Identifier[] {poker, boat}) {
            Supplier<byte[]> file = out.get("data/paintingevent/painting_variant/" + id.getPath() + ".json");
            assertNotNull(file, id.toString());
            JsonObject json = JsonParser.parseString(new String(file.get(), StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals(id.toString(), json.get("asset_id").getAsString());
            assertEquals("2x1", json.get("width").getAsInt() + "x" + json.get("height").getAsInt());
        }
    }
}
