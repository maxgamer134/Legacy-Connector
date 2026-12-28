package org.kylebeep.legacyconnector.v1_13_2.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.animal.feline.Ocelot;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.kylebeep.legacyconnector.v1_20_1.ClientSpawnFactories1201;

/** Single members of 1.13.2 that 1.14 and later dropped or changed, each answered from what the game still knows. */
public final class Gaps1132 {
    private static final Map<SignBlockEntity, Integer> EDITED_LINES = Collections.synchronizedMap(new WeakHashMap<>());

    private Gaps1132() {}

    // ---- constructors that had no entity type yet ---------------------------------------------------------------------------------------------

    public static EntityType<Boat> boatType() {
        return EntityType.BOAT;
    }

    public static EntityType<FallingBlockEntity> fallingBlockType() {
        return EntityType.FALLING_BLOCK;
    }

    public static EntityType<Phantom> phantomType() {
        return EntityType.PHANTOM;
    }

    public static int zero() {
        return 0;
    }

    /** A jar locator's {@code new ModFile(path, locator)}. FML finds jars itself and runs no locator of a mod's. */
    public static net.neoforged.fml.loading.moddiscovery.ModFile locatorModFile(java.nio.file.Path path, ModLocator1132 locator) {
        throw new UnsupportedOperationException("a 1.13 jar locator: FML finds jars itself");
    }

    // ---- recipes, light -----------------------------------------------------------------------------------------------------------------------

    /** {@code world.setLightFor(type, pos, value)}: the game works light out itself now, from what the blocks there give. */
    public static void setLight(Level level, LightLayer type, BlockPos pos, int value) {
        level.getLightEngine().checkBlock(pos);
    }

    // ---- members ------------------------------------------------------------------------------------------------------------------------------

    /** Forge's {@code EntityType.Builder.customSpawning(factory, velocityUpdates)}: the client builds the entity through the factory. */
    public static <T extends Entity> EntityType.Builder<T> customSpawning(EntityType.Builder<T> builder, Function<Object, T> factory,
            boolean velocityUpdates) {
        if (factory == null) return builder;
        ClientSpawnFactories1201.remember(builder, (Object spawn, Object level) -> factory.apply(spawn));
        return builder;
    }

    /** {@code world.isTopSolid(pos)}: an opaque material in a full cube, false where the chunk is not loaded. */
    public static boolean topSolid(Level level, BlockPos pos) {
        return level.isLoaded(pos) && Members1132.isTopSolid(level.getBlockState(pos));
    }

    /** An ocelot could be told to sit while it could still be tamed; it cannot now. */
    public static boolean ocelotSitting(Ocelot ocelot) {
        return false;
    }

    /** Forge's {@code tileEntity.shouldRenderInPass(pass)} of a block entity that says nothing else. */
    public static boolean renderInPass(BlockEntity entity, int pass) {
        return pass == 0;
    }

    public static boolean superRenderInPass(Object entity, int pass) {
        return pass == 0;
    }

    /** {@code targetGoal.taskOwner}, typed as the creature 1.13 had there. */
    public static PathfinderMob goalMob(TargetGoal goal) {
        return (PathfinderMob) goal.mob;
    }

    /**
     * {@code nearestTargetGoal.targetEntitySelector}: whom the goal may take. 1.13's held the mod's own rule, no spectators and what every target goal asks
     * (sight, distance, teams); 1.14's conditions hold those.
     */
    public static Predicate<LivingEntity> targetSelector(NearestAttackableTargetGoal<?> goal) {
        return target -> target != null && goal.targetConditions.test(goal.mob, target);
    }

    public static Sorter1132 targetSorter(NearestAttackableTargetGoal<?> goal) {
        return new Sorter1132(goal.mob);
    }

    /** {@code tileEntitySign.lineBeingEdited}, -1 while no screen edits the sign. Only the mod's own screen and renderer use it. */
    public static int editedLine(SignBlockEntity sign) {
        return EDITED_LINES.getOrDefault(sign, -1);
    }

    public static void setEditedLine(SignBlockEntity sign, int line) {
        EDITED_LINES.put(sign, line);
    }
}
