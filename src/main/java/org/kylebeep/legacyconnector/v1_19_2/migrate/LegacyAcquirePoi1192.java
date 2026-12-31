package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Optional;
import java.util.function.Predicate;
import com.google.common.collect.ImmutableMap;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.village.poi.PoiType;

/**
 * 1.18-1.19.2's {@code AcquirePoi} behavior for a mod's subclass: 1.19.3 made it a factory. Starting it runs the factory's behaviour, which keeps the
 * search times and retries itself.
 */
public class LegacyAcquirePoi1192 extends Behavior<PathfinderMob> {
    private final BehaviorControl<PathfinderMob> search;
    private final boolean onlyIfAdult;

    public LegacyAcquirePoi1192(Predicate<Holder<PoiType>> types, MemoryModuleType<GlobalPos> acquired, boolean onlyIfAdult, Optional<Byte> event) {
        this(types, acquired, acquired, onlyIfAdult, event);
    }

    public LegacyAcquirePoi1192(Predicate<Holder<PoiType>> types, MemoryModuleType<GlobalPos> validated, MemoryModuleType<GlobalPos> acquired,
            boolean onlyIfAdult, Optional<Byte> event) {
        super(ImmutableMap.of(acquired, MemoryStatus.VALUE_ABSENT));
        this.search = AcquirePoi.create(types, validated, acquired, onlyIfAdult, event);
        this.onlyIfAdult = onlyIfAdult;
    }

    /** 1.18.2's constructors took the type itself. */
    public LegacyAcquirePoi1192(PoiType type, MemoryModuleType<GlobalPos> acquired, boolean onlyIfAdult, Optional<Byte> event) {
        this(holder -> type != null && holder.value() == type, acquired, acquired, onlyIfAdult, event);
    }

    public LegacyAcquirePoi1192(PoiType type, MemoryModuleType<GlobalPos> validated, MemoryModuleType<GlobalPos> acquired, boolean onlyIfAdult,
            Optional<Byte> event) {
        this(holder -> type != null && holder.value() == type, validated, acquired, onlyIfAdult, event);
    }

    /** A static method of the old class, which a subclass calls as its own. */
    public static net.minecraft.world.level.pathfinder.Path findPathToPois(net.minecraft.world.entity.Mob mob,
            java.util.Set<com.mojang.datafixers.util.Pair<Holder<PoiType>, net.minecraft.core.BlockPos>> places) {
        return AcquirePoi.findPathToPois(mob, places);
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, PathfinderMob mob) {
        return !(onlyIfAdult && mob.isBaby());
    }

    @Override
    protected void start(ServerLevel level, PathfinderMob mob, long gameTime) {
        search.tryStart(level, mob, gameTime);
    }
}
