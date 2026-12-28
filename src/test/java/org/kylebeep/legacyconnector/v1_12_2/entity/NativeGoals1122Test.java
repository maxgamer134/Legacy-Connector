package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ai.goal.Goal;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A vanilla mob's own goals as 1.12 task entries: the class mapping and the switch to the legacy task once a mod changes its class. */
class NativeGoals1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void vanillaClassesMapToTheirLegacyClasses() {
        assertEquals(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityOcelot.class, NativeGoals1122.legacyOf(net.minecraft.world.entity.animal.feline.Ocelot.class));
        assertEquals(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class, NativeGoals1122.legacyOf(net.minecraft.world.entity.player.Player.class));
        assertEquals(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityEnderman.class, NativeGoals1122.legacyOf(net.minecraft.world.entity.monster.EnderMan.class));
        assertEquals(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityPigZombie.class,
                NativeGoals1122.legacyOf(net.minecraft.world.entity.monster.zombie.ZombifiedPiglin.class));
        assertNull(NativeGoals1122.legacyOf(net.minecraft.world.entity.animal.feline.Cat.class), "1.12 had no cat");
    }

    private static final class Probe extends Goal {
        boolean use;
        int starts;

        Probe() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return use;
        }

        @Override
        public void start() {
            starts++;
        }
    }

    private static final class View extends EntityAIBase {
        Object cls = "ocelot";
        boolean execute;

        @Override
        public boolean shouldExecute() {
            return execute;
        }
    }

    @Test
    void theGoalRunsUntilAModChangesTheClassThenTheLegacyTaskDoes() {
        Probe nativeGoal = new Probe();
        View view = new View();
        var s = new NativeGoals1122.Switch(nativeGoal, view, "ocelot", () -> view.cls, false);
        assertEquals(EnumSet.of(Goal.Flag.MOVE), s.getFlags());
        nativeGoal.use = true;
        assertTrue(s.canUse());
        s.start();
        assertEquals(1, nativeGoal.starts);
        assertTrue(s.canContinueToUse());

        view.cls = "player";
        assertFalse(s.canContinueToUse(), "a changed class ends the running goal");
        view.execute = false;
        assertFalse(s.canUse(), "the legacy task answers now, not the goal");
        view.execute = true;
        assertTrue(s.canUse());

        view.cls = "ocelot";
        nativeGoal.use = false;
        assertFalse(s.canUse(), "back to the goal when the class is the original again");
    }
}
