package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.GameList;
import org.kylebeep.legacyconnector.core.LevelMoves;
import org.kylebeep.legacyconnector.core.Mirrored;

/** The lists a 1.7.10 world kept as fields, as {@link GameList}s. */
public final class WorldLists1710 {
    private WorldLists1710() {}

    public static GameList<EntityPlayer> players(World w) {
        if (w.mcc$ownWorld()) { // nothing of the game to ask: the list is the world's own
            List<EntityPlayer> own = new ArrayList<>();
            return new GameList<>(() -> own, () -> LevelMoves.tick(null));
        }
        return new GameList<>(new Mirrored<>(() -> modernPlayers(w), p -> (EntityPlayer) EntityBridge.wrap(p), () -> LevelMoves.tick(w.mcc$levelObject())),
                () -> LevelMoves.tick(w.mcc$levelObject()));
    }

    private static List<? extends net.minecraft.world.entity.player.Player> modernPlayers(World w) {
        var in = w.mcc$access();
        if (in == null) return List.of();
        var players = in.players();
        // the server self tests act through a fake player that is not in the level's player list: legacy code that looks the acting player up in
        // playerEntities (GUI opening, per-player state) needs it there while the test runs
        if (World.MCC_TEST_PLAYERS.isEmpty()) return players;
        List<net.minecraft.world.entity.player.Player> all = new ArrayList<>(players);
        for (var p : World.MCC_TEST_PLAYERS) if (p.level() == w.mcc$fullLevel() && !players.contains(p)) all.add(p);
        return all;
    }

    public static GameList<Entity> entities(World w) {
        return new GameList<>(() -> World.mcc$entitiesHeld(w), () -> LevelMoves.tick(w.mcc$levelObject()));
    }

    /** {@code onEntityRemoved} of an entity the mod had taken out of the entity list: the second step of a move by hand. */
    public static void removed(World w, GameList<Entity> entities, Entity entity) {
        if (entity != null && entities != null && entities.takeRemoved(entity)) LevelMoves.leave(w.mcc$fullLevel(), entity.mcc$entity);
    }
}
