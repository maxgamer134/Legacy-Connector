package legacyconnector.v1_20_1.net.minecraftforge.client.gui.overlay;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;

/**
 * Forge 1.20.1's in-game GUI subclass, which overlays received as their first argument and {@code (ForgeGui) mc.gui} answered. A plain {@code Gui} of its own;
 * the layer keeps one instance. Its bar heights ({@code leftHeight}/{@code rightHeight}) are the game GUI's: taken
 * from it when the instance is handed out, and what a mod added is passed back ({@link #mcc$flush}) after each overlay and legacy overlay event.
 */
public class ForgeGui extends Gui {
    /** Forge's reach for the block and fluid lines of the debug screen (mods' own debug lines read it too). */
    public static double rayTraceDistance = 20.0D;
    /**
     * Forge's bar heights, declared here as Forge declared them (mods link against this class's own members); they hide the inherited {@code Gui} fields of
     * this separate instance and stand for the game GUI's (see {@link #mcc$flush}).
     */
    public int leftHeight = 39;
    public int rightHeight = 39;
    /** 1.20.1's {@code Gui.screenWidth/screenHeight} (gone from 1.21.1's Gui): the scaled window size, refreshed whenever an overlay gets this instance. */
    public int screenWidth;
    public int screenHeight;
    private final Minecraft mcc$minecraft;
    /** The bar heights last taken from the game's GUI (what a mod changed since is the difference). */
    private int mcc$handedLeft = 39;
    private int mcc$handedRight = 39;

    public ForgeGui(Minecraft mc) {
        super(mc);
        this.mcc$minecraft = mc;
    }

    public Minecraft getMinecraft() {
        return mcc$minecraft;
    }

    public boolean shouldDrawSurvivalElements() {
        return mcc$minecraft.gameMode != null && mcc$minecraft.gameMode.canHurtPlayer() && mcc$minecraft.getCameraEntity() instanceof net.minecraft.world.entity.player.Player;
    }

    public void setupOverlayRenderState(boolean blend, boolean depthTest) {
        if (blend) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        } else {
            RenderSystem.disableBlend();
        }
        if (depthTest) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
    }

    /**
     * Forge 1.19.2's {@code setupOverlayRenderState(blend, depthTest, texture)}: the blend and depth states, then the texture overlays draw with (none
     * when null), the white shader colour and the position-texture shader.
     */
    public void setupOverlayRenderState(boolean blend, boolean depthTest, @javax.annotation.Nullable net.minecraft.resources.ResourceLocation texture) {
        setupOverlayRenderState(blend, depthTest);
        if (texture != null) RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
    }

    /**
     * 1.19.2's {@code Gui.renderHeart(pose, type, x, y, v, blinking, half)}, which Forge's overlays could call on this class: one 9 x 9 heart from the
     * texture bound now (a mod binds its own heart sheet first) at the column of the heart type and the row {@code v}. 1.21.1's renderHeart is private and
     * draws sprites, so a mod's own sheet would be lost there.
     */
    public void renderHeart(com.mojang.blaze3d.vertex.PoseStack pose, Gui.HeartType type, int x, int y, int v, boolean blinking, boolean half) {
        org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.blit(this, pose, x, y,
                org.kylebeep.legacyconnector.v1_20_1.migrate.Round15ClientCompat.heartTypeX(type, half, blinking), v, 9, 9);
    }

    private static ForgeGui instance;

    /** The shared instance handed to overlays. */
    public static synchronized ForgeGui mcc$instance() {
        if (instance == null) instance = new ForgeGui(Minecraft.getInstance());
        mcc$flush();
        if (instance.mcc$minecraft.getWindow() != null) {
            instance.screenWidth = instance.mcc$minecraft.getWindow().getGuiScaledWidth();
            instance.screenHeight = instance.mcc$minecraft.getWindow().getGuiScaledHeight();
        }
        Gui game = instance.mcc$minecraft.gui;
        if (game != null && game != instance) {
            instance.leftHeight = instance.mcc$handedLeft = game.leftHeight + org.kylebeep.legacyconnector.core.client.BareArmorRow.missing();
            instance.rightHeight = instance.mcc$handedRight = game.rightHeight;
        }
        return instance;
    }

    /**
     * Passes what mods added to the instance's bar heights since it was handed out to the game's GUI, as a difference (the game's own layers moved them
     * meanwhile too). Called after each legacy overlay and legacy overlay event, and before the instance is handed out again.
     */
    public static synchronized void mcc$flush() {
        if (instance == null) return;
        Gui game = instance.mcc$minecraft.gui;
        if (game == null || game == instance) return;
        game.leftHeight += instance.leftHeight - instance.mcc$handedLeft;
        game.rightHeight += instance.rightHeight - instance.mcc$handedRight;
        instance.mcc$handedLeft = instance.leftHeight;
        instance.mcc$handedRight = instance.rightHeight;
    }
}
