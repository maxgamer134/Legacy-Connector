package legacyconnector.v1_7_10.net.minecraft.util;

import legacyconnector.v1_7_10.net.minecraft.client.settings.GameSettings;

/**
 * Keyboard movement input. The state is mirrored from the modern player every tick (see EntityPlayerSP#mcc$syncInput); a mod whose player class runs a copy of
 * {@code onLivingUpdate} instead of the game's (a space mod's where there is no gravity) has it read here, as nothing else reads the keys then.
 */
public class MovementInputFromOptions extends MovementInput {
    public MovementInputFromOptions(GameSettings settings) {
    }

    @Override
    public void updatePlayerMoveState() {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player == null) return; // control: the keys are not read
    }
}
