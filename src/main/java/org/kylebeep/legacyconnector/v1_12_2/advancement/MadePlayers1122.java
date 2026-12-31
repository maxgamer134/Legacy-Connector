package org.kylebeep.legacyconnector.v1_12_2.advancement;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * The advancements of players that mods make with {@code new EntityPlayerMP(...)}. The game's player behind one is a fake player, which today never gets
 * an advancement; 1.12.2 refused only Forge's own FakePlayer and gave any other player the advancements of its id, as the player list keeps them.
 */
public final class MadePlayers1122 {
    private static final Map<UUID, PlayerAdvancements> KNOWN = new HashMap<>();

    static {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            synchronized (KNOWN) {
                KNOWN.clear();
            }
        });
    }

    private MadePlayers1122() {}

    /** The game has read its data again; the player list does this for the players it knows. */
    static void reload(net.minecraft.server.ServerAdvancementManager manager) {
        synchronized (KNOWN) {
            for (var known : KNOWN.values()) known.reload(manager);
        }
    }

    public static PlayerAdvancements advancements(ServerPlayer made) {
        var list = made.server.getPlayerList();
        ServerPlayer online = list.getPlayer(made.getUUID());
        if (online != null && online != made) return online.getAdvancements();
        synchronized (KNOWN) {
            PlayerAdvancements known = KNOWN.get(made.getUUID());
            if (known == null) {
                var file = made.server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(made.getUUID() + ".json");
                known = new PlayerAdvancements(made.server.getFixerUpper(), list, made.server.getAdvancements(), file, made);
                KNOWN.put(made.getUUID(), known);
            }
            known.setPlayer(made);
            return known;
        }
    }
}
