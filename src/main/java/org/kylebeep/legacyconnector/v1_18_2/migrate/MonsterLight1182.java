package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;

/**
 * The light a mod's own monster spawns in, as {@code Monster.isDarkEnoughToSpawn} of its version said (read in the classes of 1.14.4 to 1.20.1). 1.18 and 1.18.2 wanted
 * no block light in any dimension; since 1.19 the dimension type says how much is allowed (the Nether: 15) and how the rest is drawn. A mod up to 1.18.2 names the method
 * for its own monsters (a placement rule or a call in one), so this is asked for those only: the game's and other mods' monsters keep the rule of 1.21.1.
 */
public final class MonsterLight1182 {
    private MonsterLight1182() {}

    public static boolean isDarkEnoughToSpawn(ServerLevelAccessor level, BlockPos pos, RandomSource random) {
        return dark(level, pos, random, true);
    }

    public static boolean checkMonsterSpawnRules(EntityType<? extends Monster> type, ServerLevelAccessor level, EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        return rules(type, level, reason, pos, random, true);
    }

    /** {@code noBlockLight}: 1.18's limit, which 1.17.1 and older did not have. A trial spawner (new in 1.21) asks no light of any monster. */
    public static boolean rules(EntityType<? extends Monster> type, ServerLevelAccessor level, EntitySpawnReason reason, BlockPos pos, RandomSource random, boolean noBlockLight) {
        return level.getDifficulty() != Difficulty.PEACEFUL && (EntitySpawnReason.ignoresLightRequirements(reason) || dark(level, pos, random, noBlockLight))
                && Mob.checkMobSpawnRules(type, level, reason, pos, random);
    }

    public static boolean dark(ServerLevelAccessor level, BlockPos pos, RandomSource random, boolean noBlockLight) {
        return dark(() -> level.getBrightness(LightLayer.SKY, pos), noBlockLight ? () -> level.getBrightness(LightLayer.BLOCK, pos) : () -> 0,
                () -> level.getLevel().isThundering() ? level.getMaxLocalRawBrightness(pos, 10) : level.getMaxLocalRawBrightness(pos), random);
    }

    /** The order of the game's method, so the random numbers are drawn as there. */
    static boolean dark(IntSupplier sky, IntSupplier block, IntSupplier local, RandomSource random) {
        if (sky.getAsInt() > random.nextInt(32)) return false;
        if (block.getAsInt() > 0) return false;
        return local.getAsInt() <= random.nextInt(8);
    }
}
