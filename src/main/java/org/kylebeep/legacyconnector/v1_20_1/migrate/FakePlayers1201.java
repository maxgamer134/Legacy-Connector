package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201;

/**
 * Fake players of mods up to 1.20.1. NeoForge's {@code FakePlayer.startRiding} always refuses; Forge's had no such method, so a fake player sat down like any
 * player. The ones an old mod asked for or made, and the classes such mods derive, do so again ({@code FakePlayers1201Mixin}); a new mod's own do not.
 * One a new mod shares with an old one (same level and profile) is the old mod's too.
 *
 * <p>The same holds for {@code openMenu} and {@code openHorseInventory}, which Forge up to 1.20.1 did not refuse either: the menu was made, the fake player
 * held it and the call answered its number. There it stayed open until the player's next one; here it is closed when the server's tick is over
 * ({@link #closeAfterTick}), so nobody finds another machine's menu in a shared fake player. The fake players of 1.7.10 and 1.12.2 only sit
 * ({@link #seated}): Forge's {@code openGui} did nothing for them, and they had no connection, without which {@code displayGui} failed.</p>
 */
public final class FakePlayers1201 {
    private FakePlayers1201() {}

    /** What the mixin adds to every fake player. */
    public interface Seated {
        void legacyconnector$ofOldMod(boolean menus);
    }

    /** Whether a class of fake players is an old mod's; asked once per class. */
    private static final ClassValue<Boolean> OLD_CLASS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != FakePlayer.class && c != null; c = c.getSuperclass()) if (LoadGuard1201.hostedModOf(c) != null) return true;
            return false;
        }
    };

    public static boolean oldClass(Class<?> type) {
        return type != FakePlayer.class && OLD_CLASS.get(type);
    }

    public static FakePlayer ofOldMod(FakePlayer player) {
        if (player instanceof Seated s) s.legacyconnector$ofOldMod(true);
        return player;
    }

    /** One of a mod for 1.12.2 or older: it sits, and opens no menus. */
    public static void seated(FakePlayer player) {
        if (player instanceof Seated s) s.legacyconnector$ofOldMod(false);
    }

    /** Closes the menu {@code player} has just opened once this tick's work is done: the caller can still use it. */
    public static void closeAfterTick(ServerPlayer player) {
        Runnable close = closing(player);
        if (close != null) player.server.tell(new TickTask(player.server.getTickCount(), close));
    }

    /** Closes the menu that is open now, unless the player has another one by then; null when none is open. */
    static Runnable closing(ServerPlayer player) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menu == player.inventoryMenu) return null;
        return () -> {
            if (player.containerMenu == menu) player.closeContainer();
        };
    }

    /** {@code FakePlayerFactory.get(level, profile)}. */
    public static FakePlayer get(ServerLevel level, GameProfile profile) {
        return ofOldMod(FakePlayerFactory.get(level, profile));
    }

    /** {@code FakePlayerFactory.getMinecraft(level)}. */
    public static FakePlayer getMinecraft(ServerLevel level) {
        return ofOldMod(FakePlayerFactory.getMinecraft(level));
    }

    /** {@code new FakePlayer(level, profile)}. */
    public static FakePlayer made(ServerLevel level, GameProfile profile) {
        return ofOldMod(new FakePlayer(level, profile));
    }
}
