package legacyconnector.v1_12_2.net.minecraft.util;

import legacyconnector.v1_12_2.net.minecraft.client.settings.GameSettings;

/** 1.12's keyboard movement input: {@link #updatePlayerMoveState} reads the movement keys (mods make one to give the player back). */
public class MovementInputFromOptions extends MovementInput {
    private final GameSettings gameSettings;

    public MovementInputFromOptions(GameSettings gameSettings) {
        this.gameSettings = gameSettings;
    }

    /** The view of the game's own input. */
    MovementInputFromOptions(net.minecraft.client.player.Input modern) {
        super(modern);
        this.gameSettings = null;
    }

    @Override
    public void updatePlayerMoveState() {
        if (mcc$isView()) {
            super.updatePlayerMoveState();
            return;
        }
        var options = net.minecraft.client.Minecraft.getInstance().options;
        boolean forward = options.keyUp.isDown(), back = options.keyDown.isDown(), left = options.keyLeft.isDown(), right = options.keyRight.isDown();
        boolean sneak = options.keyShift.isDown();
        float strafe = left == right ? 0.0F : left ? 1.0F : -1.0F;
        float ahead = forward == back ? 0.0F : forward ? 1.0F : -1.0F;
        if (sneak) {
            strafe *= 0.3F;
            ahead *= 0.3F;
        }
        mcc$set$forwardKeyDown(this, forward);
        mcc$set$backKeyDown(this, back);
        mcc$set$leftKeyDown(this, left);
        mcc$set$rightKeyDown(this, right);
        mcc$set$moveStrafe(this, strafe);
        mcc$set$moveForward(this, ahead);
        mcc$set$jump(this, options.keyJump.isDown());
        mcc$set$sneak(this, sneak);
    }
}
