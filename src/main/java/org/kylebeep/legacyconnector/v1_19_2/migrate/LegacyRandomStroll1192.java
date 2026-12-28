package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.google.common.collect.ImmutableMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

/**
 * 1.16-1.19.2's {@code RandomStroll} behavior for a mod's subclass ({@code Mc1201Migration.swapBehaviorSuper}): 1.19.3 made it a factory. The same
 * start condition and walk target.
 */
public class LegacyRandomStroll1192 extends Behavior<PathfinderMob> {
    protected final float speedModifier;
    protected final int maxHorizontalDistance;
    protected final int maxVerticalDistance;
    protected final boolean mayStrollFromWater;

    public LegacyRandomStroll1192(float speed) {
        this(speed, true);
    }

    public LegacyRandomStroll1192(float speed, boolean mayStrollFromWater) {
        this(speed, 10, 7, mayStrollFromWater);
    }

    public LegacyRandomStroll1192(float speed, int horizontal, int vertical) {
        this(speed, horizontal, vertical, true);
    }

    public LegacyRandomStroll1192(float speed, int horizontal, int vertical, boolean mayStrollFromWater) {
        super(ImmutableMap.of(MemoryModuleType.WALK_TARGET, MemoryStatus.VALUE_ABSENT));
        this.speedModifier = speed;
        this.maxHorizontalDistance = horizontal;
        this.maxVerticalDistance = vertical;
        this.mayStrollFromWater = mayStrollFromWater;
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, PathfinderMob mob) {
        return mayStrollFromWater || !mob.isInWater();
    }

    @Override
    protected void start(ServerLevel level, PathfinderMob mob, long gameTime) {
        Vec3 target = getTargetPos(mob);
        if (target == null) mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        else mob.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, speedModifier, 0));
    }

    protected Vec3 getTargetPos(PathfinderMob mob) {
        return LandRandomPos.getPos(mob, maxHorizontalDistance, maxVerticalDistance);
    }
}
