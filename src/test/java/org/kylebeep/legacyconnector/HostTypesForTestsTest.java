package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import legacyconnector.v1_7_10.net.minecraft.entity.IEntityMultiPart;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon;
import legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragonPart;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(HostTypesForTests.class)
class HostTypesForTestsTest {
    private static final Pattern REGISTERS = Pattern.compile("registerFallbacks\\(|(LegacyHosts|Hosts1122)\\.(register|registerMapped)\\(|registerModEntity\\(");

    /** Else its leftovers fail another class, in some runs. */
    @Test
    void everyTestThatRegistersHostsTakesThemAway() throws Exception {
        try (var files = Files.walk(Path.of("src/test/java"))) {
            List<String> without = files.filter(f -> f.toString().endsWith("Test.java")).filter(f -> {
                try {
                    String text = Files.readString(f);
                    return REGISTERS.matcher(text).find() && !text.contains("HostTypesForTests.class)");
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }).map(Path::toString).sorted().toList();
            assertEquals(List.of(), without);
        }
    }

    /** The head of a dragon, whose own tick asks a level for its chunks once it has a host. */
    @Test
    void anEntityMadeAfterwardsHasNoHost() throws Exception {
        GameForTests.living();
        World world = World.mcc$wrap(BlocksLevel.of(Map.of()));
        for (var types : HostTypesForTests.types().entrySet()) assertFalse(types.getValue().isEmpty(), types.getKey());
        HostTypesForTests.gone();
        var owner = new IEntityMultiPart() {
            @Override
            public World func_82194_d() {
                return world;
            }

            @Override
            public boolean attackEntityFromPart(EntityDragonPart part, DamageSource source, float amount) {
                return false;
            }
        };
        assertNull(new EntityDragonPart(owner, "head", 6, 6).mcc$entity);
        HostTypesForTests.there();
        assertNotNull(new EntityDragonPart(owner, "head", 6, 6).mcc$entity);
        HostTypesForTests.gone();
        assertNull(new EntityDragonPart(owner, "head", 6, 6).mcc$entity);
        assertNull(new EntityDragon(world).mcc$entity);
    }
}
