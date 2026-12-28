package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.BurningBlocks;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;

/**
 * {@code Entity.burn(amount)}, gone since 1.17. In 1.15 and older an entity standing in fire took its damage through this method, which mods override to make an
 * entity fire proof or to burn it their own way. Since 1.16 the fire block hurts the entity itself; {@code BaseFireBlockBurns1152Mixin} asks an
 * entity with an override of its own instead. 1.16.5 kept the method, but nothing in its game called it: only the mods' own calls count there.
 */
public final class Fire1152 {
    private Fire1152() {}

    /** Put on a translated entity class that overrides {@code burn} (forward/1.16.5/mc-bridges.tsv): what {@code entity.burn(amount)} of a mod reaches. */
    public interface OwnBurn {
        void burn(int amount);
    }

    /** The same of a mod for 1.15 or older (forward/1.15.2/mc-bridges.tsv): fire burns the entity through it. */
    public interface Burns extends OwnBurn {}

    /**
     * Put on a translated block of a mod for 1.15 or older that wrote its own Forge {@code isBurning} (forward/1.15.2/mc-bridges.tsv). Up to 1.15 the entity
     * looked for such blocks around it ({@code Level.containsFireBlock}, asked by {@code Entity.move}); since 1.16 fire blocks do the burning themselves
     * and the method only says what mobs avoid, so a block of 1.16 or newer has no mark.
     */
    public interface BurningBlock {
        boolean isBurning(BlockState state, BlockGetter level, BlockPos pos);
    }

    /** The entity is in the block's space ({@code BurningBlocks1152Mixin}). A mod's block that extends the game's fire burns it by itself. */
    public static void inside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide() || !burns(state.getBlock(), state, level, pos)) return;
        BurningBlocks.touch(entity, () -> {
            if (!(entity instanceof Burns own)) return entity.hurtOrSimulate(entity.damageSources().inFire(), 1.0F);
            own.burn(1);
            return true;
        });
    }

    static boolean burns(Block block, BlockState state, BlockGetter level, BlockPos pos) {
        if (!(block instanceof BurningBlock own) || block instanceof BaseFireBlock) return false;
        try {
            return own.isBurning(state, level, pos);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isBurning", own, e, null);
            return false;
        }
    }

    /** {@code super.burn(amount)}: fire damage, unless the entity does not burn. */
    public static void superBurn(Object self, int amount) {
        if (self instanceof Entity entity && !entity.fireImmune()) entity.hurtOrSimulate(entity.damageSources().inFire(), amount);
    }

    /** {@code entity.burn(amount)}. */
    public static void burn(Entity entity, int amount) {
        if (entity instanceof OwnBurn own) own.burn(amount);
        else superBurn(entity, amount);
    }
}
