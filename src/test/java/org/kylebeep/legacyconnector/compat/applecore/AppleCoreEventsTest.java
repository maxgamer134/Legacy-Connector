package org.kylebeep.legacyconnector.compat.applecore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.util.FoodStats;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** The hooks the loader lists for the newer builds are the ones there are, and a player's food stats know the player. */
class AppleCoreEventsTest {
    @Test
    void everyListedHookIsThere() throws Exception {
        // the loader's list, by its source: the two are separate programs
        String source = Files.readString(Path.of("loader/src/main/java/org/kylebeep/legacyconnector/loader/transform/compat/AppleCoreHooks1710.java"));
        var hooks = Pattern.compile("\"(fire\\w+|on\\w+Added|on\\w+Eaten|getItemInUseMaxDuration)\"").matcher(source).results().map(r -> r.group(1)).distinct().sorted().toList();
        List<String> there = Arrays.stream(AppleCoreEvents.class.getDeclaredMethods()).filter(m -> java.lang.reflect.Modifier.isPublic(m.getModifiers()))
                .map(java.lang.reflect.Method::getName).distinct().sorted().toList();
        assertEquals(17, there.size());
        assertEquals(there, hooks);
    }

    @Test
    void foodStatsKnowTheirPlayer() throws Exception {
        GameForTests.boot();
        EntityPlayer player = Allocated.of(testmod1710.TurnPlayer1710.class);
        var field = FoodStats.class.getDeclaredField("entityplayer"); // found by this name by hunger mods
        field.setAccessible(true);
        assertSame(player, field.get(new FoodStats(new net.minecraft.world.food.FoodData(), player)));
    }
}
