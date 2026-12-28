package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.util.Mth;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementTabType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemStack;

/**
 * Vanilla HUD and screen parts whose 1.16-1.19.2 methods took what 1.20 folded into {@code GuiGraphicsExtractor} (forward stage C,
 * {@code forward/1.19.2/mc-calls.tsv}); the plain PoseStack-to-graphics cases are {@code =args} rows with {@link Gui1192#graphics(PoseStack)}.
 */
public final class GuiCalls1192 {
    private GuiCalls1192() {}

    /**
     * {@code ChatComponent.render(poseStack, tickCount)}: 1.20 also takes the mouse position (for the hovered message's tag) and whether the chat is
     * open, which 1.19.2 asked the screen itself; both are read where the old method read the focus.
     */
    public static void renderChat(ChatComponent chat, PoseStack poseStack, int tickCount) {
        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();
        int mouseX = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / Math.max(1, window.getScreenWidth()));
        int mouseY = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / Math.max(1, window.getScreenHeight()));
        chat.render(Gui1192.graphics(poseStack), tickCount, mouseX, mouseY, mc.screen instanceof ChatScreen);
    }

    /**
     * {@code AdvancementTabType.drawIcon(x, y, index, itemRenderer, stack)}: the tab's icon drawn with its decorations ({@code renderAndDecorateFakeItem}),
     * at the tab's place as 1.16-1.19.2 put it; 1.20's {@code drawIcon(graphics, ...)} draws the bare item at the same place.
     */
    public static void drawIcon(AdvancementTabType type, int x, int y, int index, ItemRenderer itemRenderer, ItemStack stack) {
        GuiGraphicsExtractor graphics = Gui1192.graphics(null);
        type.drawIcon(graphics, x, y, index, stack);
        int ix = x + type.getX(index);
        int iy = y + type.getY(index);
        switch (type) {
            case ABOVE -> { ix += 6; iy += 9; }
            case BELOW -> { ix += 6; iy += 6; }
            case LEFT -> { ix += 10; iy += 5; }
            case RIGHT -> { ix += 6; iy += 5; }
        }
        graphics.renderItemDecorations(Minecraft.getInstance().font, stack, ix, iy);
    }

    /**
     * {@code AbstractSelectionList.moveSelection(direction, predicate)} (protected, gone in 1.19.4 with {@code SelectionDirection}, which is
     * {@code ScreenDirection} now: mc-classes.tsv): selects the next entry up or down that passes the test, as the arrow keys did, and scrolls it
     * into view; nothing past either end.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void moveSelection(AbstractSelectionList list, ScreenDirection direction, Predicate predicate) {
        List children = list.children();
        if (children.isEmpty()) return;
        int step = direction == ScreenDirection.UP ? -1 : 1;
        int at = children.indexOf(list.getSelected());
        while (true) {
            int next = Mth.clamp(at + step, 0, children.size() - 1);
            if (next == at) return;
            Object entry = children.get(next);
            if (predicate == null || predicate.test(entry)) {
                list.setSelected((AbstractSelectionList.Entry) entry);
                list.ensureVisible((AbstractSelectionList.Entry) entry);
                return;
            }
            at = next;
        }
    }

    /** {@code moveSelection(direction)}: any entry. */
    @SuppressWarnings("rawtypes")
    public static void moveSelection(AbstractSelectionList list, ScreenDirection direction) {
        moveSelection(list, direction, null);
    }

    /**
     * {@code AbstractSelectionList.renderBackground(PoseStack)}: an empty hook from 1.16 to 1.20.1 (lists drew their own background around it), which
     * a mod's override called through {@code super}: nothing, as it did. The override itself is asked through {@link LegacyListBackground1192}.
     */
    @SuppressWarnings("rawtypes")
    public static void listBackgroundHook(AbstractSelectionList list, PoseStack poseStack) {}

    /** {@code CommandSuggestions.getNarrationMessage()} answered the text the narrator reads; 1.19 answers it as a component. */
    public static String getNarrationMessage(CommandSuggestions suggestions) {
        return suggestions.getNarrationMessage().getString();
    }
}
