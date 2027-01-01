package legacyconnector.vb1_7_3.net.minecraft.client;

/** The original controller's HUD and reach queries, resolved for the current callback actor. */
public class InteractionManager {
    protected final Minecraft minecraft;

    public InteractionManager(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    public boolean canBeRendered() {
        var player = Minecraft.mcc$get$player(minecraft);
        return player == null || !(player.mcc$modern instanceof net.minecraft.world.entity.player.Player nativePlayer)
                || !nativePlayer.isCreative() && !nativePlayer.isSpectator();
    }

    public float getReachDistance() {
        var player = Minecraft.mcc$get$player(minecraft);
        return player != null && player.mcc$modern instanceof net.minecraft.world.entity.player.Player nativePlayer
                ? (float) nativePlayer.blockInteractionRange() : 4.0F;
    }

    /** Beta's {@code createPlayer}: a new client player of that world, not yet in it. */
    public legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity createPlayer(legacyconnector.vb1_7_3.net.minecraft.world.World world) {
        return new legacyconnector.vb1_7_3.net.minecraft.entity.player.ClientPlayerEntity(minecraft, world, minecraft.session, world.dimension.id);
    }

    /**
     * Called with a player that was just put into the world. Beta's base controller did nothing; the single-player one, which a mod's calls
     * reached, made a new player look north. The layer has one controller, so this is the single-player answer.
     */
    public void preparePlayer(legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity player) {
        player.yaw = -180.0F;
    }

    /** Before a player is put into the world again: nothing in Beta's base and single-player controllers, only its unused creative one filled the hotbar. */
    public void preparePlayerRespawn(legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity player) {
    }

    /**
     * Beta's single-player {@code windowClick}: the click goes to the player's open container ({@code player.currentScreenHandler.onSlotClick});
     * the window id is not checked, as Beta's controller did not (inventory sorters drive the inventory this way).
     */
    public legacyconnector.vb1_7_3.net.minecraft.item.ItemStack clickSlot(int syncId, int slot, int button, boolean quick,
            legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity player) {
        if (player == null) return null;
        var handler = player.currentScreenHandler != null ? player.currentScreenHandler : player.playerScreenHandler;
        return handler == null ? null : handler.onSlotClick(slot, button, quick, player);
    }
}
