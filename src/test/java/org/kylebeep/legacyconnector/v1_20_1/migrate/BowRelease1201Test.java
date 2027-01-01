package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The bow and the time left that old hooks of a bow's shot are handed: the arguments of {@code releaseUsing}, also when the shooter uses no item. */
class BowRelease1201Test {
    @Test
    void theHooksGetTheArgumentsOfTheCall() throws ReflectiveOperationException {
        GameForTests.living();
        var level = BlocksLevel.of(java.util.Map.of());
        Player shooter = AServerPlayer.source(level), other = AServerPlayer.source(level);
        ItemStack bow = new ItemStack(Items.BOW), second = new ItemStack(Items.BOW);
        MixinShapes1201.releasing(bow, shooter, 71970, () -> {
            assertSame(bow, MixinShapes1201.weapon(shooter));
            assertEquals(71970, MixinShapes1201.timeLeft(shooter));
            assertTrue(MixinShapes1201.weapon(other).isEmpty(), "someone else's shot");
            assertThrows(IllegalStateException.class, () -> MixinShapes1201.releasing(second, other, 5, () -> {
                assertSame(second, MixinShapes1201.weapon(other));
                throw new IllegalStateException();
            }));
            assertSame(bow, MixinShapes1201.weapon(shooter), "the outer shot goes on");
        });
        assertTrue(MixinShapes1201.weapon(shooter).isEmpty());
    }
}
