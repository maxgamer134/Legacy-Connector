package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** What 1.7.10's entities answer a mod where the present game's answer another thing. */
class EntityAnswers1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    /** The game's cow with the slot for its view, which a mixin gives it in the game. */
    private static class Viewed extends Cow implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Viewed(Level level) {
            super(EntityType.COW, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    /** Its death is only noted. */
    private static final class Mortal extends Viewed {
        final List<String> died = new ArrayList<>();

        Mortal(Level level) {
            super(level);
        }

        @Override
        public void die(net.minecraft.world.damagesource.DamageSource source) {
            died.add(source.getMsgId());
        }
    }

    @Test
    void aModsKillIsADeath() throws ReflectiveOperationException {
        var cow = new Mortal(BlocksLevel.of(Map.of()).withWorldData().withDamage());
        ((EntityLivingBase) EntityBridge.wrap(cow)).onDeath(DamageSource.generic);
        assertEquals(List.of("generic"), cow.died);
    }

    /** Its loot is only counted. */
    private static final class Dropping extends Viewed {
        int drops;

        Dropping(Level level) {
            super(level);
        }

        @Override
        public void dropAllDeathLoot(net.minecraft.server.level.ServerLevel level, net.minecraft.world.damagesource.DamageSource source) {
            drops++;
        }
    }

    @Test
    void oneWithHealthLeftLivesOn() throws ReflectiveOperationException {
        var cow = new Dropping(BlocksLevel.of(Map.of()).withWorldData().withDamage());
        var view = (EntityLivingBase) EntityBridge.wrap(cow);
        view.onDeath(DamageSource.generic);
        assertEquals(1, cow.drops);
        assertFalse(org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.dead(cow));
        assertEquals(net.minecraft.world.entity.Pose.STANDING, cow.getPose());
        cow.setHealth(0.0F);
        view.onDeath(DamageSource.generic);
        view.onDeath(DamageSource.generic);
        assertEquals(2, cow.drops, "its real death, once");
        assertTrue(org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.dead(cow));
    }

    @Test
    void theLookIsTheBodys() throws ReflectiveOperationException {
        var cow = new Viewed(BlocksLevel.of(Map.of()).withWorldData());
        cow.setYRot(90.0F);
        cow.yRotO = 0.0F;
        cow.setYHeadRot(180.0F);
        cow.yHeadRotO = 180.0F;
        var now = EntityBridge.wrap(cow).getLook(1.0F);
        assertEquals(-1.0D, now.xCoord, 1.0E-3D);
        assertEquals(0.0D, now.zCoord, 1.0E-3D);
        var half = EntityBridge.wrap(cow).getLook(0.5F);
        assertEquals(-0.7071D, half.xCoord, 1.0E-3D);
        assertEquals(0.7071D, half.zCoord, 1.0E-3D);
    }

    @Test
    void sightGoesThroughTwoHundredBlocks() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of(new BlockPos(5, 65, 40), Blocks.SHORT_GRASS.defaultBlockState())).withWorldData().withServer();
        var cow = new Viewed(level);
        var far = new Viewed(level);
        cow.setPos(0.5D, 64.0D, 0.5D);
        far.setPos(150.5D, 64.0D, 0.5D);
        var eyes = (EntityLivingBase) EntityBridge.wrap(cow);
        assertTrue(eyes.canEntityBeSeen(EntityBridge.wrap(far)));
        cow.setPos(5.5D, 64.0D, 30.5D);
        far.setPos(5.5D, 64.0D, 50.5D);
        assertFalse(eyes.canEntityBeSeen(EntityBridge.wrap(far)), "grass is in the way");
        for (int x : new int[] {201, 202}) {
            var walled = BlocksLevel.of(Map.of(new BlockPos(x, 65, 0), Blocks.STONE.defaultBlockState())).withWorldData().withServer();
            var here = new Viewed(walled);
            var there = new Viewed(walled);
            here.setPos(0.5D, 64.0D, 0.5D);
            there.setPos(300.5D, 64.0D, 0.5D);
            assertEquals(x == 202, ((EntityLivingBase) EntityBridge.wrap(here)).canEntityBeSeen(EntityBridge.wrap(there)), "a wall at " + x);
        }
    }

    /** A mod's block, only as far as its steps are asked. */
    private static final class Carpet extends Block {
        Carpet() {
            super(Material.cloth);
        }

        @Override
        public Material getMaterial() {
            return Material.cloth;
        }
    }

    public static class Walker extends Entity {
        List<String> played;

        public Walker(World world) {
            super(world);
        }

        void step(Block block) {
            playStepSound(1, 64, 1, block);
        }

        @Override
        public void playSound(String name, float volume, float pitch) {
            played.add(name + " " + volume + " " + pitch);
        }

        @Override
        public void entityInit() {}

        @Override
        public void readEntityFromNBT(NBTTagCompound tag) {}

        @Override
        public void writeEntityToNBT(NBTTagCompound tag) {}
    }

    @Test
    void theBlockNamedIsTheOneHeard() throws ReflectiveOperationException {
        var walker = Allocated.of(Walker.class);
        walker.played = new ArrayList<>();
        walker.mcc$entity = EntityType.COW.create(BlocksLevel.of(Map.of(new BlockPos(1, 64, 1), Blocks.STONE.defaultBlockState())).withWorldData().withServer());
        var carpet = Allocated.of(Carpet.class);
        carpet.stepSound = new Block.SoundType("cloth", 2.0F, 0.5F);
        walker.step(carpet);
        assertEquals(List.of("step.cloth 0.3 0.5"), walker.played);
    }
}
