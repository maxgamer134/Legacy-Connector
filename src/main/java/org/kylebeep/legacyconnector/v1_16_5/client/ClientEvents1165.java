package org.kylebeep.legacyconnector.v1_16_5.client;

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
        DispatcherSections1165.install();
        DispatcherFluids1165.install();
        org.kylebeep.legacyconnector.v1_18_2.fluids.HookedFluids1182.install();
        Screens1165.install();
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

    /**
     * 1.16's {@code ContainerScreen.inventory} (the player inventory handed to the screen's constructor, a screen's title of it): 1.21.1's screen keeps
     * only that inventory's title. Container screens open for the local player, so it is that player's inventory.
     */
    public static net.minecraft.world.entity.player.Inventory containerScreenInventory(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? null : mc.player.getInventory();
    }

    /**
     * {@code ClientChatReceivedEvent.getType()} of Forge 36 to 40 (the old {@code ChatType} enum, {@code LegacyChatType1182} here): a system message is
     * {@code GAME_INFO} when it goes to the action bar, else {@code SYSTEM}; a player's message is {@code CHAT}.
     */
    public static org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182 chatType(ClientChatReceivedEvent event) {
        if (event instanceof ClientChatReceivedEvent.System system) {
            return system.isOverlay() ? org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182.GAME_INFO
                    : org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182.SYSTEM;
        }
        return event.isSystem() ? org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182.SYSTEM
                : org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182.CHAT;
    }

    /** {@code ClientPlayerNetworkEvent.LoggedInEvent.getNetworkManager()}: the connection. */
    public static Connection networkManager(ClientPlayerNetworkEvent event) {
        return event.getConnection();
    }

    /** {@code ClientPlayerNetworkEvent.getController()} (Forge 1.14.4 to 1.17.1): the player's game mode. */
    public static net.minecraft.client.multiplayer.MultiPlayerGameMode controller(ClientPlayerNetworkEvent event) {
        return event.getMultiPlayerGameMode();
    }

    /** {@code RenderTooltipEvent.Pre.getMaxWidth()}: the maximum width the tooltip is wrapped with ({@link TooltipStyle1165}; -1: no limit). */
    public static int maxWidth(RenderTooltipEvent.Pre event) {
        return TooltipStyle1165.maxWidth(event);
    }

    /** {@code RenderTooltipEvent.Pre.setMaxWidth(width)}: the tooltip is wrapped again with it before it is drawn ({@link TooltipStyle1165}). */
    public static void setMaxWidth(RenderTooltipEvent.Pre event, int width) {
        TooltipStyle1165.setMaxWidth(event, width);
    }

    /** {@code RenderTooltipEvent.getLines()}: the tooltip's text lines as styled text (image components have none). */
    public static List<? extends FormattedText> lines(RenderTooltipEvent event) {
        return Tooltips1165.lines(event.getComponents());
    }

    /** {@code RenderTooltipEvent.Color.getBackground()}: the background colour (its top; NeoForge has a gradient). */
    public static int background(RenderTooltipEvent.Color event) {
        return event.getBackgroundStart();
    }

    /** {@code RenderTooltipEvent.Color.getOriginalBackground()}: the drawing call's background ({@link TooltipStyle1165}), else the event's. */
    public static int originalBackground(RenderTooltipEvent.Color event) {
        return TooltipStyle1165.originalBackground(event);
    }

    /** {@code RenderTooltipEvent.Color.getOriginalBorderStart()}: the drawing call's border colour, else the event's. */
    public static int originalBorderStart(RenderTooltipEvent.Color event) {
        return TooltipStyle1165.originalBorderStart(event);
    }

    /** {@code RenderTooltipEvent.Color.getOriginalBorderEnd()}. */
    public static int originalBorderEnd(RenderTooltipEvent.Color event) {
        return TooltipStyle1165.originalBorderEnd(event);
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

    /** Argument helpers of the {@code =args} rows of Forge 36's tooltip event constructors (a mod's subclass passes the same arguments to super). */
    public static ItemStack tooltipStack(ItemStack stack) {
        return stack == null ? ItemStack.EMPTY : stack;
    }

    @SuppressWarnings("rawtypes")
    public static List<ClientTooltipComponent> tooltipComponents(List lines) {
        return components(lines);
    }

    /**
     * Whether this is the event after a click (or a released button) that the screen handled: Forge 36 did not post {@code MouseClickedEvent.Post} and
     * {@code MouseReleasedEvent.Post} for those, so a listener of that time returns at once ({@code HandledClicks1165Pass}).
     */
    public static boolean clickHandled(Object event) {
        return event instanceof net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Post pressed && pressed.wasClickHandled()
                || event instanceof net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonReleased.Post released && released.wasReleaseHandled();
    }

    /** The handled flag of Forge 36's {@code MouseClickedEvent.Post}, posted only for a click the screen had not handled. */
    public static boolean notHandled() {
        return false;
    }

    public static net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner defaultPositioner() {
        return DefaultTooltipPositioner.INSTANCE;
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
