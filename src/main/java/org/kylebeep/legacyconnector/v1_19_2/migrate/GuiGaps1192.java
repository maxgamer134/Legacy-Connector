package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/**
 * Client members of 1.19.2 that 1.21.1 reshaped or removed, from the ATM8 whole-pack audit (forward stage C). Calls that keep their receiver and only
 * trade the {@code PoseStack} for a {@code GuiGraphics} are {@code =args} rows ({@link Gui1192#graphics}); these are the ones that need a helper.
 */
public final class GuiGaps1192 {
    private GuiGaps1192() {}

    /**
     * {@code RecipeBookComponent.removed()}: 1.19.2 turned the keyboard's key-repeat-to-screen flag off when the recipe book closed; 1.21.1 has no
     * such flag (keys always repeat to screens), so there is nothing left to do.
     */
    public static void removed(RecipeBookComponent book) {}

    /**
     * Forge 43 {@code Screen.renderTooltipInternal(poseStack, components, x, y)}: drawn by {@code GuiGraphics} in 1.21.1, with the screen's font and
     * vanilla's default placement (1.19.2's). A screen's own method of that name is asked.
     */
    public static void renderTooltipInternal(Screen screen, PoseStack poseStack, List<ClientTooltipComponent> components, int x, int y) {
        if (!OwnTooltips1192.ask(screen, OwnTooltips1192.Shape.INTERNAL, poseStack, components, x, y)) tooltipInternalBody(screen, poseStack, components, x, y);
    }

    /** {@code super.renderTooltipInternal(poseStack, components, x, y)}; the tooltip events see no item stack here (1.21.1 keeps it in {@code GuiGraphics}). */
    public static void tooltipInternalBody(Screen screen, PoseStack poseStack, List<ClientTooltipComponent> components, int x, int y) {
        Gui1192.graphics(poseStack).renderTooltipInternal(Minecraft.getInstance().font, components, x, y, DefaultTooltipPositioner.INSTANCE);
    }

    /** {@code Minecraft.getProfileProperties()}: the signed-in profile's properties (1.20.2 dropped the separately fetched copy). */
    public static com.mojang.authlib.properties.PropertyMap getProfileProperties(Minecraft minecraft) {
        return minecraft.getGameProfile().getProperties();
    }

    /** {@code LocalPlayer.openTextEdit(sign)}: 1.20 signs have two sides; 1.19.2 edited the only one, the front. */
    public static void openTextEdit(LocalPlayer player, SignBlockEntity sign) {
        player.openTextEdit(sign, true);
    }

    // ---- group 4 ---------------------------------------------------------------------------------------------------------------------------

    /** Forge 43 {@code InventoryScreen.renderEntityInInventoryRaw(x, y, scale, angleX, angleY, entity)}: the angles already worked out from the mouse. */
    public static void renderEntityInInventoryRaw(int x, int y, int scale, float angleX, float angleY, net.minecraft.world.entity.LivingEntity entity) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MiddleClientCompat.renderEntityInInventoryFollowsAngle(Gui1192.graphics(), x, y, scale, angleX, angleY,
                entity);
    }

    /**
     * 1.19.2 {@code LevelRenderer.addChainedFilledBoxVertices(builder, ...)}: the vertices in the coordinates given (1.21.1 transforms them by a pose
     * first; an identity pose keeps them as they were).
     */
    public static void addChainedFilledBoxVertices(org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder builder, double minX, double minY, double minZ, double maxX,
            double maxY, double maxZ, float red, float green, float blue, float alpha) {
        net.minecraft.client.renderer.LevelRenderer.addChainedFilledBoxVertices(new PoseStack(), builder, minX, minY, minZ, maxX, maxY, maxZ, red, green,
                blue, alpha);
    }

    /** 1.19.2 {@code setInitialFocus(listener)} and {@code magicalSpecialHackyFocus(listener)} on a container: both set the focus. */
    public static void setFocused(net.minecraft.client.gui.components.AbstractSelectionList<?> container,
            net.minecraft.client.gui.components.events.GuiEventListener listener) {
        container.setFocused(listener);
    }

    public static void focus(net.minecraft.client.gui.screens.Screen screen, net.minecraft.client.gui.components.events.GuiEventListener listener) {
        screen.setFocused(listener);
    }

    /** {@code magicalSpecialHackyFocus(child)} of a screen or another container: it focused the child. */
    public static void focus(net.minecraft.client.gui.components.events.ContainerEventHandler container, net.minecraft.client.gui.components.events.GuiEventListener listener) {
        container.setFocused(listener);
    }

    /** {@code LocalPlayer.chatSigned(message, preview)}: sends the chat message (1.21.1 signs it on the way out; previews are gone). */
    public static void chatSigned(LocalPlayer player, String message, net.minecraft.network.chat.Component preview) {
        player.connection.sendChat(message);
    }

    /** {@code SimpleSoundInstance.forRecord(sound, x, y, z)}: a jukebox song at that place. */
    public static net.minecraft.client.resources.sounds.SimpleSoundInstance forRecord(net.minecraft.sounds.SoundEvent sound, double x, double y, double z) {
        return net.minecraft.client.resources.sounds.SimpleSoundInstance.forJukeboxSong(sound, new net.minecraft.world.phys.Vec3(x, y, z));
    }

    /** The placement 1.19.2 tooltips had (a parameter 1.20 added to the pre-render event). */
    public static net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner defaultPositioner() {
        return DefaultTooltipPositioner.INSTANCE;
    }

    // ---- group 5 ---------------------------------------------------------------------------------------------------------------------------

    /** {@code ClientPacketListener.callbackScreen}: the screen to return to on disconnect (moved to the common listener in 1.20.2). */
    public static net.minecraft.client.gui.screens.Screen callbackScreen(net.minecraft.client.multiplayer.ClientPacketListener listener) {
        return listener.postDisconnectScreen;
    }

    /** {@code PlayerInfo.getProfilePublicKey()}: the key of the player's chat session, null without one. */
    public static net.minecraft.world.entity.player.ProfilePublicKey getProfilePublicKey(net.minecraft.client.multiplayer.PlayerInfo info) {
        net.minecraft.network.chat.RemoteChatSession session = info.getChatSession();
        return session == null ? null : session.profilePublicKey();
    }

    /** {@code ClientPackSource.getDownloadHeaders()}: the headers 1.19.2 sent with resource pack downloads. */
    public static java.util.Map<String, String> getDownloadHeaders() {
        Minecraft mc = Minecraft.getInstance();
        net.minecraft.WorldVersion version = net.minecraft.SharedConstants.getCurrentVersion();
        return com.google.common.collect.ImmutableMap.of("X-Minecraft-Username", mc.getUser().getName(), "X-Minecraft-UUID",
                com.mojang.util.UndashedUuid.toString(mc.getUser().getProfileId()), "X-Minecraft-Version", version.getName(), "X-Minecraft-Version-ID",
                version.getId(), "X-Minecraft-Pack-Format", String.valueOf(version.getPackVersion(net.minecraft.server.packs.PackType.CLIENT_RESOURCES)),
                "User-Agent", "Minecraft Java/" + version.getName());
    }

    /** 1.19.2 {@code new User(name, uuid, ...)}: the profile id was a string (undashed, as the session service sends it). */
    public static java.util.UUID userUuid(String uuid) {
        return com.mojang.util.UndashedUuid.fromStringLenient(uuid);
    }

    /** 1.19.2 {@code new ModelPart.Cube(...)} drew every face; 1.21.1 takes the faces to draw (the last parameter). */
    public static java.util.Set<net.minecraft.core.Direction> allFaces() {
        return java.util.EnumSet.allOf(net.minecraft.core.Direction.class);
    }

    // ---- group 6 ---------------------------------------------------------------------------------------------------------------------------

    /**
     * The usage of a 1.19.2 {@code VertexBuffer} subclass's {@code super()}: uploaded once and drawn often (1.20 made the usage explicit; 1.19.2's was
     * static draw). {@code new VertexBuffer()} itself is Render1192.vertexBuffer.
     */
    public static com.mojang.blaze3d.vertex.VertexBuffer.Usage staticUsage() {
        return com.mojang.blaze3d.vertex.VertexBuffer.Usage.STATIC;
    }

    /** {@code PlayerInfo.textureLocations}: the player's skin, cape and elytra textures by type, from 1.21.1's skin record. */
    public static java.util.Map<com.mojang.authlib.minecraft.MinecraftProfileTexture.Type, net.minecraft.resources.ResourceLocation> textureLocations(
            net.minecraft.client.multiplayer.PlayerInfo info) {
        java.util.Map<com.mojang.authlib.minecraft.MinecraftProfileTexture.Type, net.minecraft.resources.ResourceLocation> map =
                new java.util.EnumMap<>(com.mojang.authlib.minecraft.MinecraftProfileTexture.Type.class);
        net.minecraft.client.resources.PlayerSkin skin = info.getSkin();
        map.put(com.mojang.authlib.minecraft.MinecraftProfileTexture.Type.SKIN, skin.texture());
        if (skin.capeTexture() != null) map.put(com.mojang.authlib.minecraft.MinecraftProfileTexture.Type.CAPE, skin.capeTexture());
        if (skin.elytraTexture() != null) map.put(com.mojang.authlib.minecraft.MinecraftProfileTexture.Type.ELYTRA, skin.elytraTexture());
        return map;
    }

    /**
     * {@code EditBox.frame}: 1.19.2 counted ticks since the box was created for the cursor blink ({@code frame / 6 % 2}); 1.21.1 blinks by the time
     * since focus, so this counts ticks (50 ms) since then.
     */
    public static int editBoxFrame(net.minecraft.client.gui.components.EditBox box) {
        return (int) ((net.minecraft.Util.getMillis() - box.focusedTime) / 50L);
    }

    /**
     * Forge 1.19.2's {@code Screen.tooltipStack}, set by a screen just before it draws an item's tooltip so tooltip events and gathered tooltip components
     * know the item: 1.21.1 keeps it on the GuiGraphics that draws the tooltip, so the write goes to the current one.
     */
    public static void setTooltipStack(net.minecraft.client.gui.screens.Screen screen, net.minecraft.world.item.ItemStack stack) {
        Gui1192.graphics().tooltipStack = stack == null ? net.minecraft.world.item.ItemStack.EMPTY : stack;
    }

    /** A read of {@code Screen.tooltipStack}: the current GuiGraphics' stack. */
    public static net.minecraft.world.item.ItemStack tooltipStack(net.minecraft.client.gui.screens.Screen screen) {
        return Gui1192.graphics().tooltipStack;
    }

    /**
     * 1.19.2's private {@code Gui.renderHeart(pose, type, x, y, v, blinking, half)}: one 9 x 9 heart from the texture bound now (a mod binds its own heart
     * sheet first, which 1.21.1's sprite drawing would lose), at the column of the heart type and the row {@code v}. As {@code ForgeGui.renderHeart}.
     */
    public static void renderHeart(net.minecraft.client.gui.Gui gui, PoseStack pose, net.minecraft.client.gui.Gui.HeartType type, int x, int y, int v, boolean blinking,
            boolean half) {
        Gui1192.blit(gui, pose, x, y, org.kylebeep.legacyconnector.v1_20_1.migrate.Round15ClientCompat.heartTypeX(type, half, blinking), v, 9, 9);
    }
}
