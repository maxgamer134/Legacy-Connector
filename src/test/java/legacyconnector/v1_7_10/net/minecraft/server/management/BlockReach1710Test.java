package legacyconnector.v1_7_10.net.minecraft.server.management;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.7.10's {@code blockReachDistance}: a field of 5.0 that answers what was written into it. */
class BlockReach1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    @Test
    void theReachAnswersWhatWasSet() throws ReflectiveOperationException {
        var player = AServerPlayer.of(BlocksLevel.of(Map.of()), GameType.CREATIVE);
        Allocated.set(player, LivingEntity.class, "attributes", new AttributeMap(AttributeSupplier.builder().add(Attributes.BLOCK_INTERACTION_RANGE).build()));
        var range = player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
        double plain = range.getValue();
        // the half block the game gives a creative player
        range.addTransientModifier(new AttributeModifier(ResourceLocation.withDefaultNamespace("creative_mode_block_range"), 0.5, AttributeModifier.Operation.ADD_VALUE));
        var manager = Allocated.of(ItemInWorldManager.class);
        Allocated.set(manager, ItemInWorldManager.class, "mcc$player", player);
        assertEquals(5.0, manager.getBlockReachDistance());
        for (int i = 0; i < 3; i++) { // what a ring of far reach does when it is put on and taken off
            manager.setBlockReachDistance(manager.getBlockReachDistance() + 3.5);
            assertEquals(8.5, manager.getBlockReachDistance());
            assertEquals(plain + 0.5 + 3.5, range.getValue());
            manager.setBlockReachDistance(manager.getBlockReachDistance() - 3.5);
            assertEquals(5.0, manager.getBlockReachDistance());
        }
        assertEquals(plain + 0.5, range.getValue(), "as before");
        range.addTransientModifier(new AttributeModifier(ResourceLocation.parse("test:long_arms"), 2.0, AttributeModifier.Operation.ADD_VALUE));
        for (int i = 0; i < 3; i++) {
            manager.setBlockReachDistance(manager.getBlockReachDistance() + 3.5);
            manager.setBlockReachDistance(manager.getBlockReachDistance() - 3.5);
        }
        assertEquals(plain + 0.5 + 2.0, range.getValue(), "beside another mod's modifier");
    }
}
