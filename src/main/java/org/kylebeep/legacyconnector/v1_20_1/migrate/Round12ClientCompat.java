package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Client-side helpers of gap round 12 (1.20.1 mods on 1.21.1). Reached from {@code mc-calls.tsv}, {@code mc-fields.tsv} and {@code mc-classes.tsv}. */
public final class Round12ClientCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger("legacyconnector/1.20.1");

    private Round12ClientCompat() {}

    /** {@code MultipartModelData.builder()} (Forge 1.20.1): see {@link LegacyMultipartBuilder}. */
    public static LegacyMultipartBuilder multipartBuilder() {
        return new LegacyMultipartBuilder();
    }

    // ---- text fields: the "select" flag became a parameter ------------------------------------------------------------------------------------

    /** {@code EditBox.moveCursorToEnd()} (1.20.1): 1.21.1 takes whether the selection extends; the old call read the box's {@code shiftPressed} ({@link EditBoxShift1201}). */
    public static void moveCursorToEnd(EditBox box) {
        box.moveCursorToEnd(EditBoxShift1201.shiftPressed(box));
    }

    /** {@code EditBox.moveCursor(delta)} (1.20.1): see {@link #moveCursorToEnd}. */
    public static void moveCursor(EditBox box, int delta) {
        box.moveCursor(delta, EditBoxShift1201.shiftPressed(box));
    }

    // ---- the widgets texture -------------------------------------------------------------------------------------------------------------------

    private static final Identifier WIDGETS = Identifier.withDefaultNamespace("textures/gui/legacy_widgets.png");
    private static boolean widgetsRegistered;

    /**
     * {@code AbstractWidget.WIDGETS_LOCATION} (1.20.1: {@code textures/gui/widgets.png}; 1.21.1 draws widgets from GUI sprites and has no such file). The location
     * answered is a texture the layer composes once from the 1.21.1 sprites at the places the old file had them (hotbar, buttons, language and lock buttons:
     * {@code LegacyWidgets.compose}), so a mod that blits its own button backgrounds from it still sees buttons.
     * Regions of the old file with no sprite counterpart stay transparent.
     */
    public static synchronized Identifier widgetsLocation() {
        if (!widgetsRegistered) {
            widgetsRegistered = true;
            Runnable register = () -> {
                try {
                    Minecraft mc = Minecraft.getInstance();
                    NativeImage image = new NativeImage(256, 256, true);
                    org.kylebeep.legacyconnector.v1_7_10.client.LegacyWidgets.compose(image);
                    mc.getTextureManager().register(WIDGETS, new DynamicTexture(image));
                } catch (Exception | LinkageError e) {
                    LOGGER.warn("could not compose the legacy widgets texture: {}", e.toString());
                }
            };
            if (RenderSystem.isOnRenderThread()) register.run();
            else RenderSystem.recordRenderCall(register::run);
        }
        return WIDGETS;
    }

    private static final Identifier BUNDLE = Identifier.withDefaultNamespace("textures/gui/container/legacy_bundle.png");
    private static boolean bundleRegistered;

    /**
     * {@code ClientBundleTooltip.TEXTURE_LOCATION} (1.20.1: {@code textures/gui/container/bundle.png}, a 128x128 sheet; 1.21.1 draws the bundle tooltip from
     * GUI sprites and has no such file). A mod's own container tooltip that blits slots and borders from the sheet at the 1.20.1 places read null and failed to
     * draw. The location answered is a sheet the layer composes once from the 1.21.1 sprites at those places: the slot at 0,0 and the blocked slot at 0,40 (18x20
     * each), the one-pixel border (the background sprite's edge colour) along row 20 and row 60 and down column 0 from row 21 to 37.
     */
    public static synchronized Identifier bundleLocation() {
        if (!bundleRegistered) {
            bundleRegistered = true;
            Runnable register = () -> registerBundleSheet(BUNDLE);
            if (RenderSystem.isOnRenderThread()) register.run();
            else RenderSystem.recordRenderCall(register::run);
        }
        return BUNDLE;
    }

    /** 1.20.1's own name of the bundle sheet, which 1.21.1 does not ship. */
    public static final Identifier ORIGINAL_BUNDLE = Identifier.withDefaultNamespace("textures/gui/container/bundle.png");
    private static boolean originalBundleRegistered;

    /**
     * A mod that names 1.20.1's sheet itself ({@code new Identifier("textures/gui/container/bundle.png")}, not the field) gets the same composed
     * sheet under that name, the first time the texture manager is asked for it ({@code LegacyGuiSheets}, render thread).
     */
    public static synchronized void ensureOriginalBundle() {
        if (originalBundleRegistered || !RenderSystem.isOnRenderThread()) return;
        originalBundleRegistered = true;
        registerBundleSheet(ORIGINAL_BUNDLE);
    }

    private static void registerBundleSheet(Identifier name) {
        try {
            Minecraft mc = Minecraft.getInstance();
            NativeImage image = new NativeImage(128, 128, true);
            paste(mc, image, "container/bundle/slot", 0, 0);
            paste(mc, image, "container/bundle/blocked_slot", 0, 40);
            int border = edgeColour(mc, "container/bundle/background");
            if (border != 0) {
                for (int i = 0; i < 18; i++) {
                    image.setPixelABGR(i, 20, border);
                    image.setPixelABGR(i, 60, border);
                }
                for (int j = 21; j < 38; j++) image.setPixelABGR(0, j, border);
            }
            mc.getTextureManager().register(name, new DynamicTexture(image));
        } catch (Exception | LinkageError e) {
            LOGGER.warn("could not compose the legacy bundle texture: {}", e.toString());
        }
    }

    /** The colour (NativeImage ABGR) of a sprite's left edge at half height, or 0 when the sprite cannot be read. */
    private static int edgeColour(Minecraft mc, String sprite) {
        Identifier file = Identifier.withDefaultNamespace("textures/gui/sprites/" + sprite + ".png");
        try (InputStream in = mc.getResourceManager().getResourceOrThrow(file).open(); NativeImage src = NativeImage.read(in)) {
            return src.getPixelABGR(0, src.getHeight() / 2);
        } catch (Exception e) {
            LOGGER.debug("no sprite {} for the legacy bundle texture: {}", sprite, e.toString());
            return 0;
        }
    }

    private static void paste(Minecraft mc, NativeImage target, String sprite, int x, int y) {
        Identifier file = Identifier.withDefaultNamespace("textures/gui/sprites/" + sprite + ".png");
        try (InputStream in = mc.getResourceManager().getResourceOrThrow(file).open(); NativeImage src = NativeImage.read(in)) {
            for (int j = 0; j < src.getHeight() && y + j < target.getHeight(); j++) {
                for (int i = 0; i < src.getWidth() && x + i < target.getWidth(); i++) target.setPixelABGR(x + i, y + j, src.getPixelABGR(i, j));
            }
        } catch (Exception e) {
            LOGGER.debug("no sprite {} for the legacy widgets texture: {}", sprite, e.toString());
        }
    }

    // ---- renderers --------------------------------------------------------------------------------------------------------------------------

    /** The partial tick 1.21.1's {@code renderNameTag} takes last (1.20.1's did not): the one of the frame being drawn. */
    public static float partialTick(Entity ignored) {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** The screen open now: the parent 1.21.1 asks for where 1.20.1 had none ({@code WorldOpenFlows.createFreshLevel} returns there when it fails). */
    public static net.minecraft.client.gui.screens.Screen currentScreen() {
        return net.minecraft.client.Minecraft.getInstance().screen;
    }

    /** {@code TitleScreen.realmsButtonClicked()} (1.21.1 inlines it into the Realms button's action): the Realms screen over the title screen. */
    public static void realmsButtonClicked(net.minecraft.client.gui.screens.TitleScreen screen) {
        net.minecraft.client.Minecraft.getInstance().setScreen(new com.mojang.realmsclient.RealmsMainScreen(screen));
    }

    private static volatile java.lang.reflect.Method bookLocalCopy;

    /**
     * {@code BookEditScreen.updateLocalCopy(sign)} (1.20.1: the pages written into the screen's book, plus author and title when signing; a lectern
     * screen subclass calls it before sending the pages through its own packet): 1.21.1's {@code updateLocalCopy()}, which writes the pages. Signing is
     * the server's (it turns the book into a written one from the packet), so only the local copy's pages change, as 1.21.1's own screen does.
     */
    public static void updateBookLocalCopy(net.minecraft.client.gui.screens.inventory.BookEditScreen screen, boolean sign) {
        try {
            java.lang.reflect.Method m = bookLocalCopy;
            if (m == null) {
                m = net.minecraft.client.gui.screens.inventory.BookEditScreen.class.getDeclaredMethod("updateLocalCopy");
                m.setAccessible(true);
                bookLocalCopy = m;
            }
            m.invoke(screen);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("BookEditScreen.updateLocalCopy cannot be called", e);
        }
    }

    /** {@link #partialTick(Entity)} for a call typed with an item frame ({@code ItemFrameRenderer.renderNameTag}). */
    public static float partialTick(net.minecraft.world.entity.decoration.ItemFrame frame) {
        return partialTick((Entity) frame);
    }

    /** {@link #partialTick(Entity)} for a call typed with a player ({@code PlayerRenderer.renderNameTag}). */
    public static float partialTick(net.minecraft.client.player.AbstractClientPlayer player) {
        return partialTick((Entity) player);
    }

    /**
     * {@code ItemRenderer.getCompassFoilBufferDirect(source, type, pose)}. APPROXIMATION: 1.21.1 only has the non-direct compass glint; the direct variant (the
     * glint drawn at once, for fabulous graphics) draws through the normal one.
     */
    public static VertexConsumer getCompassFoilBufferDirect(MultiBufferSource source, RenderType type, PoseStack.Pose pose) {
        return ItemRenderer.getCompassFoilBuffer(source, type, pose);
    }

    // ---- selection lists: what a list leaves out (AbstractSelectionListLookLegacy1201Mixin) --------------------------------------------------

    /** {@code AbstractSelectionList.setRenderBackground(boolean)} (1.20.1): the dirt behind the rows. */
    public static void setRenderBackground(AbstractSelectionList<?> list, boolean render) {
        ((LegacyListLook) list).legacyconnector$renderBackground(render);
    }

    /** {@code AbstractSelectionList.renderBackground(graphics)} (1.20.1): empty, a place for a list's own drawing before the dirt ({@link LegacyListBackground1201}). */
    public static void listBackgroundHook(AbstractSelectionList<?> list, net.minecraft.client.gui.GuiGraphicsExtractor graphics) {}

    /** {@code AbstractSelectionList.setRenderSelection(boolean)} (1.20.1): the box around the chosen row. */
    public static void setRenderSelection(AbstractSelectionList<?> list, boolean render) {
        ((LegacyListLook) list).legacyconnector$renderSelection(render);
    }

    /** {@code AbstractSelectionList.setRenderTopAndBottom(boolean)} (1.20.1): the dirt and the shades above and below. */
    public static void setRenderTopAndBottom(AbstractSelectionList<?> list, boolean render) {
        ((LegacyListLook) list).legacyconnector$renderTopAndBottom(render);
    }

    /**
     * The height of a list built with {@code (minecraft, width, height, top, bottom, itemHeight)} (1.20.1). Its {@code height} was the screen's and only
     * {@code top} and {@code bottom} bounded the list; 1.21.1 takes the list's own height, so the screen's let it run on below {@code bottom}. The
     * screen's is kept for the strip below the list ({@link LegacyListDirt1201#below}).
     */
    public static int listHeight(int height, int top, int bottom) {
        LegacyListDirt1201.nextHeight(height);
        return bottom - top;
    }

    /** {@code AbstractSelectionList.updateSize(width, height, top, bottom)} (1.20.1): the list is as wide as the screen, {@code bottom - top} high, starting at {@code top}. */
    public static void updateSize(AbstractSelectionList<?> list, int width, int height, int top, int bottom) {
        list.updateSizeAndPosition(width, bottom - top, top);
        ((LegacyListLook) list).legacyconnector$size(width, height);
    }

    /** The three colour floats of 1.20.1's layer renderers as the opaque ARGB int 1.21.1's take. */
    public static int rgb(float r, float g, float b) {
        return ARGB.ARGB32.colorFromFloat(1.0F, r, g, b);
    }
}
