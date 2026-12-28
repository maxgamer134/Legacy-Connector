package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.google.common.collect.ImmutableMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * 1.16's {@code ChangeJobTask} and 1.17-1.19.2's {@code ResetProfession}: a villager without a job site whose profession is set but never used (no
 * experience, level 1 or below, not a nitwit) loses it. 1.19.3 made it a factory ({@code ResetProfession.create()}, the same rule); a mod's subclass
 * (MCA's {@code LoseUnimportantJobTask}, which adds its own condition and calls this one) extends this class ({@code forward/1.19.2/mc-classes.tsv}),
 * a brain behavior with the 1.19.2 start condition and start.
 */
public class ResetProfession1192 extends Behavior<Villager> {
    public ResetProfession1192() {
        super(ImmutableMap.of(MemoryModuleType.JOB_SITE, MemoryStatus.VALUE_ABSENT));
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
        VillagerData data = villager.getVillagerData();
        return data.getProfession() != VillagerProfession.NONE && data.getProfession() != VillagerProfession.NITWIT
                && villager.getVillagerXp() == 0 && data.getLevel() <= 1;
    }

    @Override
    protected void start(ServerLevel level, Villager villager, long gameTime) {
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.NONE));
        villager.refreshBrain(level);
    }
}
