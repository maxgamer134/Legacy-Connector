package legacyconnector.v1_12_2.net.minecraft.entity.item;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** The plain lit TNT a 1.12.2 mod makes is the game's of today. */
class PlainTnt1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** The igniter a mod names gets the credit for what the blast kills: the game asks its own TNT for it. */
    @Test
    void theIgniterAModNames() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage();
        var world = WorldBridge1122.wrap(level);
        var pig = (EntityLivingBase) EntityBridge1122.wrap(EntityType.PIG.create(level));
        var tnt = new EntityTNTPrimed(world, 0.5D, 64.0D, 0.5D, pig);
        assertSame(PrimedTnt.class, tnt.mcc$entity.getClass());
        assertSame(pig.mcc$entity, ((PrimedTnt) tnt.mcc$entity).getOwner());
        assertSame(pig, tnt.getTntPlacedBy());
        assertNull(((PrimedTnt) new EntityTNTPrimed(world, 0.5D, 64.0D, 0.5D, null).mcc$entity).getOwner());
    }
}
