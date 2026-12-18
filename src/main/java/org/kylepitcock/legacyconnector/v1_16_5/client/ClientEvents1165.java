package org.kylepitcock.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/**
 * Forge 36 client event members NeoForge renamed or reshaped (forward stage A1, {@code forward/1.16.5/mc-calls.tsv}), and the client events of
 * forward stage A1 that are posted from NeoForge's ({@link #install}, from the layer's client runtime).
 */
public final class ClientEvents1165 {
    private ClientEvents1165() {}

    public static void install() {
        FogDensity1165.install();
        GlState1165.install();
    }

    /** {@code FOVUpdateEvent.getEntity()}: the player. */
    public static Player fovEntity(ComputeFovModifierEvent event) {
        return event.getPlayer();
    }

    /** Forge 36 {@code PlaySoundEvent.getSound()}: the sound as it was played (NeoForge's {@code getSound()} answers the result). */
    public static SoundInstance originalSound(PlaySoundEvent event) {
        return event.getOriginalSound();
    }

    /** {@code PlaySoundEvent.getResultSound()}. */
    public static SoundInstance resultSound(PlaySoundEvent event) {
        return event.getSound();
    }

    /** {@code PlaySoundEvent.setResultSound(sound)}. */
    public static void setResultSound(PlaySoundEvent event, SoundInstance sound) {
        event.setSound(sound);
    }

    /** {@code ClientChatReceivedEvent.getSenderUUID()}. */
    public static UUID chatSender(ClientChatReceivedEvent event) {
        return event.getSender();
    }

    /** {@code ClientPlayerNetworkEvent.LoggedInEvent.getNetworkManager()}: the connection. */
    public static Connection networkManager(ClientPlayerNetworkEvent event) {
        return event.getConnection();
    }

    /** {@code RenderTooltipEvent.Pre.getMaxWidth()}: NeoForge wraps tooltips itself; -1 is Forge 36's "no limit". */
    public static int maxWidth(RenderTooltipEvent.Pre event) {
        return -1;
    }

    /** {@code RenderTooltipEvent.Pre.setMaxWidth(width)}: nothing reads it (NeoForge wraps the lines before the event). */
    public static void setMaxWidth(RenderTooltipEvent.Pre event, int width) {
    }

    /** {@code RenderTooltipEvent.getLines()}: the tooltip's text lines as styled text (image components have none). */
    public static List<? extends FormattedText> lines(RenderTooltipEvent event) {
        return Tooltips1165.lines(event.getComponents());
    }

    /** {@code RenderTooltipEvent.Color.getBackground()}: the background colour (its top; NeoForge has a gradient). */
    public static int background(RenderTooltipEvent.Color event) {
        return event.getBackgroundStart();
    }

    /** {@code RenderTooltipEvent.Color.getOriginalBackground()}. */
    public static int originalBackground(RenderTooltipEvent.Color event) {
        return event.getOriginalBackgroundStart();
    }

    /** Forge 36's {@code new RenderTooltipEvent.Pre(stack, lines, pose, x, y, screenWidth, screenHeight, maxWidth, font)} (mods post it to ask others). */
    @SuppressWarnings("rawtypes")
    public static RenderTooltipEvent.Pre newPre(ItemStack stack, List lines, PoseStack pose, int x, int y, int screenWidth, int screenHeight, int maxWidth,
            Font font) {
        return new RenderTooltipEvent.Pre(stack == null ? ItemStack.EMPTY : stack, graphics(pose), x, y, screenWidth, screenHeight, font, components(lines),
                DefaultTooltipPositioner.INSTANCE);
    }

    /** Forge 36's {@code new RenderTooltipEvent.Color(stack, lines, pose, x, y, font, background, borderStart, borderEnd)}. */
    @SuppressWarnings("rawtypes")
    public static RenderTooltipEvent.Color newColor(ItemStack stack, List lines, PoseStack pose, int x, int y, Font font, int background, int borderStart,
            int borderEnd) {
        return new RenderTooltipEvent.Color(stack == null ? ItemStack.EMPTY : stack, graphics(pose), x, y, font, background, borderStart, borderEnd,
                components(lines));
    }

    private static GuiGraphics graphics(PoseStack pose) {
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        if (pose != null) g.pose().last().pose().mul(pose.last().pose());
        return g;
    }

    @SuppressWarnings("rawtypes")
    private static List<ClientTooltipComponent> components(List lines) {
        List<ClientTooltipComponent> out = new ArrayList<>();
        if (lines == null) return out;
        for (Object line : lines) {
            if (line instanceof FormattedText text) out.add(ClientTooltipComponent.create(Language.getInstance().getVisualOrder(text)));
        }
        return out;
    }
}
