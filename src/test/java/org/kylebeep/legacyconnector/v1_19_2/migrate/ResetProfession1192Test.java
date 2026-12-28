package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.npc.villager.Villager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.16-1.19.2's ResetProfession as a class a mod can extend: a brain behavior (so a subclass is added to a villager's brain as in 1.19.2) that waits for
 * the job site to be absent, with the start condition and start a subclass overrides and calls (MCA's LoseUnimportantJobTask).
 */
class ResetProfession1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aBehaviorWaitingForNoJobSite() throws Exception {
        ResetProfession1192 behavior = new ResetProfession1192() {
        };
        assertTrue(behavior instanceof Behavior<?>);
        java.lang.reflect.Field entry = Behavior.class.getDeclaredField("entryCondition");
        entry.setAccessible(true);
        assertEquals(Map.of(MemoryModuleType.JOB_SITE, MemoryStatus.VALUE_ABSENT), entry.get(behavior));
        Method condition = ResetProfession1192.class.getDeclaredMethod("checkExtraStartConditions", ServerLevel.class, Villager.class);
        Method start = ResetProfession1192.class.getDeclaredMethod("start", ServerLevel.class, Villager.class, long.class);
        assertTrue(Modifier.isProtected(condition.getModifiers()) && Modifier.isProtected(start.getModifiers()), "overridable and callable by a subclass");
    }
}
