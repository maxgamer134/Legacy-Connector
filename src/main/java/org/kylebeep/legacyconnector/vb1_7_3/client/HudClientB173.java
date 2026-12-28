package org.kylebeep.legacyconnector.vb1_7_3.client;

import legacyconnector.vb1_7_3.net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.vb1_7_3.HudOverlayB173;

/** The client's half of Beta's in-game HUD: the list of chat lines mods read, clearing the chat, the achievement box. */
final class HudClientB173 {
    private HudClientB173() {}

    static void install() {
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (ClientChatReceivedEvent event) -> {
            if (event instanceof ClientChatReceivedEvent.System system && system.isOverlay()) return;
            InGameHud.mcc$received(legacyText(event.getMessage()), Minecraft.getInstance().font::width);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> InGameHud.mcc$tick());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) ->
                legacyconnector.vb1_7_3.net.minecraft.src.ModLoaderMp.mcc$left());
        HudOverlayB173.installChat(() -> {
            InGameHud.mcc$cleared();
            var mc = Minecraft.getInstance();
            // false: the lines the player typed stay in the up-arrow history, which Beta did not have
            mc.execute(() -> mc.gui.getChat().clearMessages(false));
        });
        HudOverlayB173.installAchievements(shown -> {
            var mc = Minecraft.getInstance();
            mc.execute(() -> show(mc, shown));
        });
    }

    /** The message as Beta's chat had it: one string with its colours and styles as section-sign codes (written codes stay as they are). */
    static String legacyText(Component message) {
        var out = new StringBuilder();
        Style[] last = {Style.EMPTY};
        message.visit((style, text) -> {
            if (!style.equals(last[0])) {
                var color = style.getColor();
                ChatFormatting named = color == null ? null : ChatFormatting.getByName(color.serialize());
                boolean styled = style.isBold() || style.isItalic() || style.isUnderlined() || style.isStrikethrough() || style.isObfuscated();
                boolean before = !last[0].isEmpty();
                if (named != null) out.append(named);
                else if (before || styled) out.append(ChatFormatting.RESET);
                if (style.isObfuscated()) out.append(ChatFormatting.OBFUSCATED);
                if (style.isBold()) out.append(ChatFormatting.BOLD);
                if (style.isStrikethrough()) out.append(ChatFormatting.STRIKETHROUGH);
                if (style.isUnderlined()) out.append(ChatFormatting.UNDERLINE);
                if (style.isItalic()) out.append(ChatFormatting.ITALIC);
                last[0] = style;
            }
            out.append(text);
            return java.util.Optional.empty();
        }, Style.EMPTY);
        return out.toString();
    }

    private static void show(Minecraft mc, HudOverlayB173.Achievement shown) {
        if (shown.tutorial()) {
            AchievementToastB173 open = mc.getToasts().getToast(AchievementToastB173.class, shown);
            if (open != null) {
                open.again();
                return;
            }
        }
        mc.getToasts().addToast(new AchievementToastB173(shown));
    }

    /** Beta's box: the icon with the name of what was got for three seconds, or a hint for as long as it is set again. */
    static final class AchievementToastB173 implements Toast {
        private static final Identifier GOT = Identifier.withDefaultNamespace("toast/advancement");
        private static final Identifier HINT = Identifier.withDefaultNamespace("toast/tutorial");
        private static final long GOT_MS = 3000;
        /** Beta slid a hint out about half a second after it was set for the last time. */
        private static final long HINT_MS = 500;
        private final HudOverlayB173.Achievement shown;
        private final ItemStack icon;
        private long setAt = System.currentTimeMillis();

        AchievementToastB173(HudOverlayB173.Achievement shown) {
            this.shown = shown;
            icon = shown.icon() == null ? ItemStack.EMPTY : new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(shown.icon()));
        }

        void again() {
            setAt = System.currentTimeMillis();
        }

        static boolean visible(boolean tutorial, long shownFor, long sinceSet) {
            return tutorial ? sinceSet < HINT_MS : shownFor < GOT_MS;
        }

        @Override public Object getToken() {
            return shown;
        }

        @Override public Visibility render(GuiGraphicsExtractor graphics, ToastComponent toasts, long shownFor) {
            var font = toasts.getMinecraft().font;
            graphics.blitSprite(shown.tutorial() ? HINT : GOT, 0, 0, width(), height());
            if (shown.tutorial()) {
                Component text = shown.inventoryHint()
                        ? Component.translatable("tutorial.open_inventory.description", Component.keybind("key.inventory"))
                        : Component.literal(shown.description());
                int y = 7;
                // the native hint background is light, Beta's was dark: dark letters instead of white
                for (var line : font.split(text, 125)) {
                    if (y > 24) break;
                    graphics.drawString(font, line, 30, y, 0xFF000000, false);
                    y += font.lineHeight;
                }
            } else {
                graphics.drawString(font, Component.translatable("advancements.toast.task"), 30, 7, 0xFFFFFF00, false);
                graphics.drawString(font, shown.name(), 30, 18, 0xFFFFFFFF, false);
            }
            graphics.renderFakeItem(icon, 8, 8);
            return visible(shown.tutorial(), shownFor, System.currentTimeMillis() - setAt) ? Visibility.SHOW : Visibility.HIDE;
        }
    }
}
