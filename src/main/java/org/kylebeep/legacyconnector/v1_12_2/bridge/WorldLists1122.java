package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.GameList;
import org.kylebeep.legacyconnector.core.LevelMoves;
import org.kylebeep.legacyconnector.core.Mirrored;

/** The lists a 1.12.2 world kept as fields, as {@link GameList}s. */
public final class WorldLists1122 {
    private WorldLists1122() {}

    public static GameList<EntityPlayer> players(World w) {
        return new GameList<>(new Mirrored<>(() -> modernPlayers(w),
                p -> EntityBridge1122.wrap(p) instanceof EntityPlayer legacy ? legacy : null, () -> LevelMoves.tick(w.mcc$levelObject())),
                () -> LevelMoves.tick(w.mcc$levelObject()));
    }

    private static List<? extends net.minecraft.world.entity.player.Player> modernPlayers(World w) {
        var level = w.mcc$levelObject();
        return level == null ? List.of() : level.players();
    }

    public static GameList<Entity> entities(World w) {
        return new GameList<>(() -> World.mcc$entitiesNow(w), () -> LevelMoves.tick(w.mcc$levelObject()));
    }

    /** {@code onEntityRemoved} of an entity the mod had taken out of the entity list: the second step of a move by hand. */
    public static void removed(World w, GameList<Entity> entities, Entity entity) {
        if (entity != null && entities != null && entities.takeRemoved(entity)) LevelMoves.leave(w.mcc$liveLevel(), entity.mcc$modern());
    }
}
