package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The tab list's header, footer and its own ping and heart drawing, for 1.12.2's {@code GuiPlayerTabOverlay} members. */
@Mixin(PlayerTabOverlay.class)
public interface PlayerTabOverlayAccessor {
    @Accessor("header")
    Component legacyconnector$header();

    @Accessor("footer")
    Component legacyconnector$footer();

    @Invoker("renderPingIcon")
    void legacyconnector$renderPingIcon(GuiGraphicsExtractor gui, int width, int x, int y, PlayerInfo info);

    @Invoker("renderTablistHearts")
    void legacyconnector$renderHearts(int y, int minX, int maxX, java.util.UUID player, GuiGraphicsExtractor gui, int health);
}
