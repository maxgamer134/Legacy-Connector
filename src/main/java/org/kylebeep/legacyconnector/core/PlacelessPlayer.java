package org.kylebeep.legacyconnector.core;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Modifier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The player behind one a mod makes while the game has no world: a main menu drawing the player, a mod trying bone meal in a world of its own while it loads.
 * 1.7.10 took any world for it, the game of today cannot build a player without a level. It knows its profile, nothing ticks it, and what it carries and may
 * do is its own and empty.
 */
public final class PlacelessPlayer extends Player {
    /** Never run: {@link #of} makes them without a constructor. */
    private PlacelessPlayer(Level level, GameProfile profile) {
        super(level, BlockPos.ZERO, 0.0F, profile);
    }

    /** The one for a dedicated server, which has none of the client's player classes. */
    public static Player of(GameProfile profile) {
        return of(PlacelessPlayer.class, profile);
    }

    public static <T extends Player> T of(Class<T> type, GameProfile profile) {
        try {
            var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            var unsafe = (sun.misc.Unsafe) f.get(null);
            T player = type.cast(unsafe.allocateInstance(type));
            for (Class<?> c = type; c != null; c = c.getSuperclass()) {
                for (var field : c.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    Class<?> kind = field.getType();
                    Object own = kind == GameProfile.class ? profile
                            : kind == Inventory.class ? new Inventory(player)
                            : kind == Abilities.class ? new Abilities()
                            : kind == FoodData.class ? new FoodData()
                            : kind == Vec3.class ? Vec3.ZERO
                            : kind == BlockPos.class ? BlockPos.ZERO : null;
                    if (own != null) unsafe.putObject(player, unsafe.objectFieldOffset(field), own);
                }
            }
            return player;
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new IllegalStateException("cannot make a player without a world", e);
        }
    }

    @Override
    public boolean isSpectator() {
        return false;
    }

    @Override
    public boolean isCreative() {
        return false;
    }
}
