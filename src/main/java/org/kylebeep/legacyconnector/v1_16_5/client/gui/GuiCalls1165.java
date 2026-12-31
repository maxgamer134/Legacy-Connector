package org.kylebeep.legacyconnector.v1_16_5.client.gui;

import java.util.UUID;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.WorldLocal;

/**
 * In-game HUD calls of 1.16 whose shape 1.17 changed (forward stage A1, {@code forward/1.16.5/mc-calls.tsv}).
 */
public final class GuiCalls1165 {
    private GuiCalls1165() {}

    /**
     * {@code Gui.renderSlot(x, y, partialTick, player, stack)}: a hotbar slot's item with its pick-up animation; 1.17 added the seed of the item's model
     * (vanilla numbered the hotbar slots from 1) and 1.20 the graphics, the current one here.
     */
    public static void renderSlot(Gui gui, int x, int y, float partialTick, Player player, ItemStack stack) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.Round11ClientCompat.guiRenderSlot(gui,
                org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.graphics(null), x, y, partialTick, player, stack, 1);
    }

    /**
     * {@code Gui.setTitles(title, subtitle, fadeIn, stay, fadeOut)}, one method for what the title packet did (1.17 split it): all null and negative
     * clears, a title shows it, else a subtitle sets it, else the times change (a negative one keeps its value).
     */
    public static void setTitles(Gui gui, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        if (title == null && subtitle == null && fadeIn < 0 && stay < 0 && fadeOut < 0) {
            gui.clear();
        } else if (title != null) {
            gui.setTitle(title);
        } else if (subtitle != null) {
            gui.setSubtitle(subtitle);
        } else {
            gui.setTimes(fadeIn, stay, fadeOut);
        }
    }

    /**
     * {@code new LerpingBossEvent(packet)}: the boss bar read from the boss event packet (1.17 made the packet an operation the client's handler
     * dispatches). Like 1.16, what the packet's operation does not carry stays unset (no name, colour or style, progress 0, no flags).
     */
    public static LerpingBossEvent lerpingBossEvent(ClientboundBossEventPacket packet) {
        Read read = read(packet);
        return new LerpingBossEvent(read.id, read.name, read.progress, read.color, read.overlay, read.darkenScreen, read.playMusic, read.createWorldFog);
    }

    // A mod's own boss bar class calls super(packet): forward/1.16.5/mc-calls.tsv turns that into the 1.21.1 super constructor, each argument read
    // from the packet by one of these (the packet is read once: the last one read is kept).
    public static UUID bossId(ClientboundBossEventPacket packet) { return read(packet).id; }
    public static Component bossName(ClientboundBossEventPacket packet) { return read(packet).name; }
    public static float bossProgress(ClientboundBossEventPacket packet) { return read(packet).progress; }
    public static BossEvent.BossBarColor bossColor(ClientboundBossEventPacket packet) { return read(packet).color; }
    public static BossEvent.BossBarOverlay bossOverlay(ClientboundBossEventPacket packet) { return read(packet).overlay; }
    public static boolean bossDarkenScreen(ClientboundBossEventPacket packet) { return read(packet).darkenScreen; }
    public static boolean bossPlayMusic(ClientboundBossEventPacket packet) { return read(packet).playMusic; }
    public static boolean bossCreateWorldFog(ClientboundBossEventPacket packet) { return read(packet).createWorldFog; }

    private static final WorldLocal<Read> LAST = new WorldLocal<>(null, true);

    private static Read read(ClientboundBossEventPacket packet) {
        long started = LAST.generation();
        Read last = LAST.get();
        if (last != null && last.packet == packet) return last;
        Read read = new Read();
        read.packet = packet;
        packet.dispatch(read);
        LAST.setIfCurrent(started, read);
        return read;
    }

    private static final class Read implements ClientboundBossEventPacket.Handler {
        ClientboundBossEventPacket packet;
        UUID id;
        Component name;
        float progress;
        BossEvent.BossBarColor color;
        BossEvent.BossBarOverlay overlay;
        boolean darkenScreen;
        boolean playMusic;
        boolean createWorldFog;

        @Override
        public void add(UUID id, Component name, float progress, BossEvent.BossBarColor color, BossEvent.BossBarOverlay overlay, boolean darkenScreen,
                boolean playMusic, boolean createWorldFog) {
            this.id = id;
            this.name = name;
            this.progress = progress;
            this.color = color;
            this.overlay = overlay;
            this.darkenScreen = darkenScreen;
            this.playMusic = playMusic;
            this.createWorldFog = createWorldFog;
        }

        @Override
        public void remove(UUID id) {
            this.id = id;
        }

        @Override
        public void updateProgress(UUID id, float progress) {
            this.id = id;
            this.progress = progress;
        }

        @Override
        public void updateName(UUID id, Component name) {
            this.id = id;
            this.name = name;
        }

        @Override
        public void updateStyle(UUID id, BossEvent.BossBarColor color, BossEvent.BossBarOverlay overlay) {
            this.id = id;
            this.color = color;
            this.overlay = overlay;
        }

        @Override
        public void updateProperties(UUID id, boolean darkenScreen, boolean playMusic, boolean createWorldFog) {
            this.id = id;
            this.darkenScreen = darkenScreen;
            this.playMusic = playMusic;
            this.createWorldFog = createWorldFog;
        }
    }
}
