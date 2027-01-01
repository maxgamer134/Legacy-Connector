package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonNull;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.critereon.DistancePredicate;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.testsupport.ForwardRows;

/** Predicate factories 1.20.2 moved or removed: LocationPredicate.inDimension and atYLocation, DistancePredicate's JSON form. */
class PredicateRows1201Test {
    private static final String P = "net/minecraft/advancements/critereon/";
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void locations() throws Exception {
        LocationPredicate nether = (LocationPredicate) ForwardRows.call("1.20.1", P + "LocationPredicate", "inDimension",
                "(Lnet/minecraft/resources/ResourceKey;)L" + P + "LocationPredicate;", Level.NETHER);
        assertEquals(Optional.of(Level.NETHER), nether.dimension());
        assertTrue(nether.position().isEmpty() && nether.biomes().isEmpty() && nether.structures().isEmpty() && nether.block().isEmpty());
        MinMaxBounds.Doubles high = MinMaxBounds.Doubles.atLeast(100);
        LocationPredicate up = (LocationPredicate) ForwardRows.call("1.20.1", P + "LocationPredicate", "atYLocation",
                "(L" + P + "MinMaxBounds$Doubles;)L" + P + "LocationPredicate;", high);
        assertEquals(high, up.position().orElseThrow().y());
        assertTrue(up.position().orElseThrow().x().isAny() && up.dimension().isEmpty());
    }

    private static DistancePredicate read(String json) throws Exception {
        return (DistancePredicate) ForwardRows.call("1.20.1", P + "DistancePredicate", "fromJson", "(Lcom/google/gson/JsonElement;)L" + P + "DistancePredicate;",
                json == null ? null : JsonParser.parseString(json));
    }

    private static Object write(DistancePredicate predicate) throws Exception {
        return ForwardRows.call("1.20.1", P + "DistancePredicate", "serializeToJson", "()Lcom/google/gson/JsonElement;", predicate);
    }

    @Test
    void distances() throws Exception {
        MinMaxBounds.Doubles any = MinMaxBounds.Doubles.ANY;
        DistancePredicate none = new DistancePredicate(any, any, any, any, any);
        assertEquals(none, read(null));
        assertEquals(none, read("null"));
        assertEquals(JsonNull.INSTANCE, write(none));
        DistancePredicate d = read("{\"y\":{\"min\":3.0},\"horizontal\":{\"max\":7.5},\"z\":2}");
        assertEquals(new DistancePredicate(any, MinMaxBounds.Doubles.atLeast(3), MinMaxBounds.Doubles.exactly(2), MinMaxBounds.Doubles.atMost(7.5), any), d);
        assertEquals(JsonParser.parseString("{\"x\":null,\"y\":{\"min\":3.0},\"z\":2.0,\"horizontal\":{\"max\":7.5},\"absolute\":null}"), write(d));
        assertEquals(d, read(write(d).toString()));
    }
}
