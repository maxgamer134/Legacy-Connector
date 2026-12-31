package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity;
import legacyconnector.vb1_7_3.net.minecraft.item.ItemStack;
import net.minecraft.stats.Stats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Beta added one to "items dropped" for every stack a player dropped, also for those a mod made them drop. */
class DropCountB173Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        VanillaB173.init();
    }

    @Test
    void whatAModLetsThePlayerDropCountsOnce() throws ReflectiveOperationException {
        var modern = AServerPlayer.source(BlocksLevel.of(Map.of()).withWorldData().withServer().writable());
        var player = new PlayerEntity(null) {};
        player.mcc$modern = modern;
        player.dropItem(new ItemStack(4, 2, 0));
        assertEquals(1, AServerPlayer.counted(modern, Stats.DROP));
        player.dropItem(new ItemStack(4, 2, 0), true);
        assertEquals(2, AServerPlayer.counted(modern, Stats.DROP));
        player.dropItem(null);
        assertEquals(2, AServerPlayer.counted(modern, Stats.DROP), "nothing was dropped");
    }
}
