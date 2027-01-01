package legacyconnector.v1_7_10.net.minecraft.client.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * A client player class a coremod swapped in for the game's own reads the keys when it asks {@code movementInput} to (#666: Galacticraft's player runs its own
 * copy of {@code onLivingUpdate} on a space station; its input was one without keys, and the player stood still in every game mode).
 */
class SwappedPlayerKeysTest {
    /** As a mod writes it: 1.7.10's constructor of the client player, which the class swap calls. */
    private static final class ModPlayer extends EntityClientPlayerMP {
        ModPlayer() {
            super(null, null, null, null, null);
        }
    }

    /** The game's input with the forward and the jump key held. */
    private static final class Held extends Input {
        @Override
        public void tick(boolean slow, float by) {
            forwardImpulse = 1;
            leftImpulse = 0;
            jumping = true;
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        SwappedClientPlayerViewTest.bootstrap(); // the client's side, whichever test loaded the loader's classes first
    }

    @AfterAll
    static void restoreSide() throws Exception {
        SwappedClientPlayerViewTest.restoreSide();
    }

    /** A player without a world: only what the view reads while it is constructed. */
    private static <T extends Player> T hollow(Class<T> type) throws ReflectiveOperationException {
        T player = Allocated.of(type);
        Allocated.set(player, Player.class, "inventory", new Inventory(player));
        Allocated.set(player, Player.class, "abilities", new Abilities());
        Allocated.set(player, Player.class, "foodData", new FoodData());
        return player;
    }

    @Test
    void theGamesPlayerInAModsClassReadsTheKeys() throws Exception {
        try (var game = new RunningGame()) {
            LocalPlayer real = hollow(LocalPlayer.class);
            real.input = new Held();
            game.minecraft.player = real;
            var view = (ModPlayer) EntityBridge.construct(real, ModPlayer::new);

            view.movementInput.updatePlayerMoveState();

            assertEquals(1.0F, view.movementInput.moveForward);
            assertTrue(view.movementInput.jump);
        }
    }

    /** The view of another player in the same class is not steered by this keyboard. */
    @Test
    void aStandInReadsNoKeys() throws Exception {
        try (var game = new RunningGame()) {
            LocalPlayer real = hollow(LocalPlayer.class);
            real.input = new Held();
            game.minecraft.player = real;
            var view = (ModPlayer) EntityBridge.construct(hollow(RemotePlayer.class), ModPlayer::new);

            view.movementInput.updatePlayerMoveState();

            assertEquals(0.0F, view.movementInput.moveForward);
            assertFalse(view.movementInput.jump);
        }
    }
}
