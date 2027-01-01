package legacyconnector.v1_12_2.net.minecraft.entity.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122;
import testmod1122.VanillaSubclasses1122;

/** EntityXPOrb.handleWaterMovement of 1.12.2 is the water's push and nothing else. */
class OrbWater1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @Test
    void waterNeitherEndsItsFallNorPutsItOut() throws Exception {
        var modern = new ExperienceOrb(EntityType.EXPERIENCE_ORB, BlocksLevel.of(Map.of(new BlockPos(0, 64, 0), Blocks.WATER.defaultBlockState())));
        modern.setPos(0.5, 64.1, 0.5);
        modern.fallDistance = 5;
        modern.setRemainingFireTicks(40);
        assertTrue(new EntityXPOrb(modern).handleWaterMovement());
        assertEquals(5, modern.fallDistance);
        assertEquals(40, modern.getRemainingFireTicks());
    }

    @Test
    void theHostOfAModsOrbAsksIt() {
        assertTrue(Hosts1122.answers(VanillaSubclasses1122.Orb.class, "handleWaterMovement"));
    }
}
