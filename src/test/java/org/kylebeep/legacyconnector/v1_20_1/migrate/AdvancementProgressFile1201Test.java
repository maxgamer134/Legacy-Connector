package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.util.Map;
import net.minecraft.advancements.AdvancementProgress;
import org.junit.jupiter.api.Test;

/** owo-lib reads, fills and writes advancement progress of players who are not online. */
class AdvancementProgressFile1201Test {
    @Test
    void progressIsFilledAndReadBackWithGson() {
        Gson gson = new GsonBuilder().registerTypeAdapter(AdvancementProgress.class, new LegacyAdvancementProgressSerializer()).create();
        AdvancementProgress progress = new AdvancementProgress();
        AdvancementCompat.updateProgress(progress, Map.of("tick", new Object()), new String[][] {{"tick"}});
        assertFalse(progress.isDone());
        assertNull(AdvancementCompat.obtained(progress.getCriterion("tick")));
        assertTrue(progress.grantProgress("tick"));
        assertNotNull(AdvancementCompat.obtained(progress.getCriterion("tick")));

        AdvancementProgress read = gson.fromJson(gson.toJson(progress, AdvancementProgress.class), AdvancementProgress.class);
        AdvancementCompat.updateProgress(read, Map.of("tick", new Object()), new String[][] {{"tick"}});
        assertTrue(read.isDone());
    }
}
