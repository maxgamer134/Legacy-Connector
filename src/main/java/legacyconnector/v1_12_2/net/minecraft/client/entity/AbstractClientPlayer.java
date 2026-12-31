package legacyconnector.v1_12_2.net.minecraft.client.entity;

/** A player on the client (the local player and the others). */
public abstract class AbstractClientPlayer extends legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer {
    protected AbstractClientPlayer(net.minecraft.world.entity.player.Player modern) {
        super(modern);
    }

    public AbstractClientPlayer(legacyconnector.v1_12_2.net.minecraft.world.World world, com.mojang.authlib.GameProfile profile) {
        super(world, profile);
    }

    /** The name a downloaded skin of this player is kept under. */
    public static legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getLocationSkin(String username) {
        return new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(
                "skins/" + legacyconnector.v1_12_2.net.minecraft.util.StringUtils.stripControlCodes(username));
    }

    /** Phantom: the elytra's x rotation of the player model (the modern client player's {@code elytraRotX}). */
    @Deprecated
    public float rotateElytraX;

    public static float mcc$get$rotateElytraX(AbstractClientPlayer p) {
        return p.mcc$player() instanceof net.minecraft.client.player.AbstractClientPlayer c ? c.elytraRotX : 0.0F;
    }

    public static void mcc$set$rotateElytraX(AbstractClientPlayer p, float v) {
        if (p.mcc$player() instanceof net.minecraft.client.player.AbstractClientPlayer c) c.elytraRotX = v;
    }

    /** Phantom: the elytra's y rotation of the player model (the modern client player's {@code elytraRotY}). */
    @Deprecated
    public float rotateElytraY;

    public static float mcc$get$rotateElytraY(AbstractClientPlayer p) {
        return p.mcc$player() instanceof net.minecraft.client.player.AbstractClientPlayer c ? c.elytraRotY : 0.0F;
    }

    public static void mcc$set$rotateElytraY(AbstractClientPlayer p, float v) {
        if (p.mcc$player() instanceof net.minecraft.client.player.AbstractClientPlayer c) c.elytraRotY = v;
    }

    /** Phantom: the elytra's z rotation of the player model (the modern client player's {@code elytraRotZ}). */
    @Deprecated
    public float rotateElytraZ;

    public static float mcc$get$rotateElytraZ(AbstractClientPlayer p) {
        return p.mcc$player() instanceof net.minecraft.client.player.AbstractClientPlayer c ? c.elytraRotZ : 0.0F;
    }

    public static void mcc$set$rotateElytraZ(AbstractClientPlayer p, float v) {
        if (p.mcc$player() instanceof net.minecraft.client.player.AbstractClientPlayer c) c.elytraRotZ = v;
    }

    @Override
    public boolean isSpectator() {
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$player(), org.kylebeep.legacyconnector.core.swap.SwapSlot.SPECTATOR)) {
            return mcc$player().isSpectator();
        }
    }

    @Override
    public boolean isCreative() {
        return mcc$player().isCreative();
    }

    /** Whether the player's skin is known: 1.12.2 answered true for everyone in the tab list (also with a default skin), false without an entry. */
    public boolean hasSkin() {
        var info = getPlayerInfo();
        return info != null && info.hasLocationSkin();
    }

    /** "slim" for the thin-armed skin model, "default" otherwise (the key of RenderManager.getSkinMap()). */
    public String getSkinType() {
        return mcc$player() instanceof net.minecraft.client.player.AbstractClientPlayer p && p.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM
                ? "slim" : "default";
    }

    /** The skin texture (the modern skin manager's, a downloaded or default skin). */
    public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getLocationSkin() {
        net.minecraft.resources.ResourceLocation skin = mcc$player() instanceof net.minecraft.client.player.AbstractClientPlayer p
                ? p.getSkin().texture() : net.minecraft.client.resources.DefaultPlayerSkin.getDefaultTexture();
        return new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(skin.getNamespace(), skin.getPath());
    }

    // ------------------------------------------------------------------ area R2b: tab list entry, cape, elytra, model parts

    /** The player's tab list entry (null when the server does not list them). */
    /** Phantom: the tab-list entry (skin, cape, game mode), read through {@link #getPlayerInfo()}. */
    @Deprecated private legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo playerInfo;

    public static legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo mcc$get$playerInfo(AbstractClientPlayer p) {
        return p.getPlayerInfo();
    }

    protected legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo getPlayerInfo() {
        if (mcc$playerInfo == null) {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            var info = connection == null ? null : connection.getPlayerInfo(mcc$player().getUUID());
            mcc$playerInfo = legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo.mcc$of(info);
        }
        return mcc$playerInfo;
    }

    /** The entry once it was found: a player who left the list keeps it, as in 1.12.2. */
    private legacyconnector.v1_12_2.net.minecraft.client.network.NetworkPlayerInfo mcc$playerInfo;

    public boolean hasPlayerInfo() {
        return getPlayerInfo() != null;
    }

    public boolean isPlayerInfoSet() {
        return hasPlayerInfo();
    }

    public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getLocationCape() {
        var capeSite = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122.CAPE; // coremod hook site (no-op unless listed)
        if (capeSite.listed() && capeSite.active()) {
            Object[] answer = capeSite.answer(this);
            if (answer != null && answer[0] instanceof legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation cape) return cape;
        }
        try (var scope = org.kylebeep.legacyconnector.core.swap.SwapGuard.forward(mcc$player(), org.kylebeep.legacyconnector.core.swap.SwapSlot.CAPE)) {
            var info = getPlayerInfo();
            return info == null ? null : info.getLocationCape();
        }
    }

    public legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation getLocationElytra() {
        var info = getPlayerInfo();
        return info == null ? null : info.getLocationElytra();
    }

    /** Whether the player shows this skin layer. */
    public boolean isWearing(legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts part) {
        return part != null && mcc$player().isModelPartShown(part.mcc$modern());
    }

    public legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide getPrimaryHand() {
        return legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide.mcc$of(mcc$player().getMainArm());
    }

    /** The field of view factor (sprinting, flying, bows, speed effects). */
    public float getFovModifier() {
        return mcc$player() instanceof net.minecraft.client.player.AbstractClientPlayer p ? p.getFieldOfViewModifier() : 1.0F;
    }

    /** The scoreboard of the player's world. */
    public legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard getWorldScoreboard() {
        return legacyconnector.v1_12_2.net.minecraft.scoreboard.Scoreboard.mcc$of(mcc$player().level().getScoreboard());
    }
}
