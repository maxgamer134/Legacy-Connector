package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.tree.ClassNode;

/** The two places of the game that ask about a sleeper say which question it is. */
class SleepAskMixinTest {
    @Test
    void bothPlacesAreWrapped(@TempDir Path player, @TempDir Path living) throws Exception {
        placed(DataVersions1122MixinTest.applied(player, "PlayerSleepTimeMixin", "net.minecraft.world.entity.player.Player"), "tick", "legacyconnector$asksTime");
        placed(DataVersions1122MixinTest.applied(living, "LivingEntitySleepBedMixin", "net.minecraft.world.entity.LivingEntity"), "checkBedExists", "legacyconnector$asksBed");
        String mixins = Files.readString(Path.of("src/main/resources/legacyconnector.mixins.json"));
        assertTrue(mixins.contains("\"PlayerSleepTimeMixin\", \"LivingEntitySleepBedMixin\""));
    }

    private static void placed(ClassNode node, String method, String handler) {
        List<String> calls = DataVersions1122MixinTest.calls(DataVersions1122MixinTest.method(node, method));
        assertEquals(1, calls.stream().filter(c -> c.contains(handler)).count(), calls.toString());
        assertTrue(calls.stream().noneMatch("canEntityContinueSleeping"::equals), calls.toString());
    }
}
