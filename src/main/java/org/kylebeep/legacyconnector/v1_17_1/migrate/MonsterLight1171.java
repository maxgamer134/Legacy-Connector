package org.kylebeep.legacyconnector.v1_17_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ServerLevelAccessor;
import org.kylebeep.legacyconnector.v1_18_2.migrate.MonsterLight1182;

/** Up to 1.17.1 a mod's monster came at a light of 0 to 7, block light too (the darker, the likelier); see {@link MonsterLight1182}. */
public final class MonsterLight1171 {
    private MonsterLight1171() {}

    public static boolean isDarkEnoughToSpawn(ServerLevelAccessor level, BlockPos pos, RandomSource random) {
        return MonsterLight1182.dark(level, pos, random, false);
    }

    public static boolean checkMonsterSpawnRules(EntityType<? extends Monster> type, ServerLevelAccessor level, EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        return MonsterLight1182.rules(type, level, reason, pos, random, false);
    }
}
