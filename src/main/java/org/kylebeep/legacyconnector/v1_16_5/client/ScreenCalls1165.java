package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Method;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.progress.StoringChunkProgressListener;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;

/**
 * Screen methods 1.16.5 mods call whose shape changed (forward stage A1 rows of {@code forward/1.16.5/mc-calls.tsv}, section "screen calls"):
 * chat sent from a screen, Forge's screen factory lookup, and two drawing methods that take a {@code GuiGraphicsExtractor} now. Render thread only.
 */
public final class ScreenCalls1165 {
    private ScreenCalls1165() {}

    /**
     * {@code screen.sendMessage(text, addToChat)}: 1.19 moved sending into {@code ChatScreen.handleChatInput}; this is that method (commands go as
     * commands, the rest as chat, both through the connection, which fires NeoForge's client chat and command events as Forge 36's method did).
     */
    public static void sendMessage(Screen screen, String text, boolean addToChat) {
        Minecraft mc = Minecraft.getInstance();
        if (text == null || text.isEmpty() || mc.player == null) return;
        if (addToChat) mc.gui.getChat().addRecentChat(text);
        if (text.startsWith("/")) mc.player.connection.sendCommand(org.kylebeep.legacyconnector.v1_20_1.migrate.GiveLines1201.now(text.substring(1)));
        else mc.player.connection.sendChat(text);
    }

    /** {@code screen.sendMessage(text)} (1.16 to 1.18.2): the text goes to the chat history too. */
    public static void sendMessage(Screen screen, String text) {
        sendMessage(screen, text, true);
    }

    /** Forge 36's {@code MenuScreens.getScreenFactory(type, minecraft, windowId, title)}: NeoForge asks for the type alone. */
    public static <T extends AbstractContainerMenu> Optional<MenuScreens.ScreenConstructor<T, ?>> getScreenFactory(MenuType<T> type, Minecraft minecraft,
            int windowId, Component title) {
        return MenuScreens.getScreenFactory(type);
    }

    /** {@code LevelLoadingScreen.renderChunks(poseStack, ...)}: 1.20 draws through a {@code GuiGraphicsExtractor}; the one of the mod's stack. */
    public static void renderChunks(PoseStack poseStack, StoringChunkProgressListener listener, int x, int y, int size, int spacing) {
        LevelLoadingScreen.renderChunks(Gui1192.graphics(poseStack), listener, x, y, size, spacing);
    }

    private static volatile Method floatingItem;

    /**
     * {@code screen.renderFloatingItem(stack, x, y, altText)} (the item under the cursor while dragging; a mod's own container screen calls its super
     * method): 1.20 takes the {@code GuiGraphicsExtractor} first. The game's method, with the graphics the screen is drawing with.
     */
    public static void renderFloatingItem(AbstractContainerScreen<?> screen, ItemStack stack, int x, int y, String altText) {
        GuiGraphicsExtractor graphics = Gui1192.graphics(null);
        Method m = floatingItem;
        if (m == null) {
            try {
                m = AbstractContainerScreen.class.getDeclaredMethod("renderFloatingItem", GuiGraphicsExtractor.class, ItemStack.class, int.class, int.class,
                        String.class);
                m.setAccessible(true);
                floatingItem = m;
            } catch (ReflectiveOperationException | RuntimeException e) {
                m = null;
            }
        }
        if (m != null) {
            try {
                m.invoke(screen, graphics, stack, x, y, altText);
            } catch (java.lang.reflect.InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException r) throw r;
                if (e.getCause() instanceof Error err) throw err;
                throw new IllegalStateException(e.getCause());
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        } else {
            // what the game's method does (1.21.1), should the method not be reachable
            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 232.0F);
            graphics.renderItem(stack, x, y);
            graphics.renderItemDecorations(Minecraft.getInstance().font, stack, x, y, altText);
            graphics.pose().popPose();
        }
    }
}
