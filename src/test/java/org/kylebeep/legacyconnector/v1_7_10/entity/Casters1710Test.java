package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.EntityAIArrowAttack;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.util.EntityDamageSourceIndirect;
import legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import testmod1710.Casters1710;
import testmod1710.Monsters1710;

/** Splash potions, wither skulls and the mobs that throw them do in a mod's hands what 1.7.10's classes did (values read from its bytecode). */
class Casters1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void nothingDropped() {
        Casters1710.DROPS.clear();
    }

    /** What stands for a thrown thing in the level. */
    private static final class Thrown extends net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Thrown(Level level) {
            super(EntityType.SNOWBALL, level);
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

    private static <T extends Entity> T thrown(T legacy, BlocksLevel level) {
        EntityBridge.bind(legacy, new Thrown(level));
        legacy.setPosition(0.5, 64.0, 0.5);
        return legacy;
    }

    private static Entity victim(BlocksLevel level, double x) throws ReflectiveOperationException {
        var mob = HostedMob1710.in(Monsters1710.Golem.class, level);
        mob.setLocationAndAngles(x, 64.0, 0.5, 0.0F, 0.0F);
        return mob;
    }

    private static int poison(Entity mob) {
        var effect = HostedMob1710.host(mob).getEffect(MobEffects.POISON);
        return effect == null ? 0 : effect.getDuration();
    }

    @Test
    void aSplashReachesFourBlocksAndFades() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var potion = thrown(new EntityPotion((World) null), level);
        potion.setPotionDamage(16388);
        int full = Items.potionitem.getEffects(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(Items.potionitem, 1, 16388)).get(0).getDuration();
        assertTrue(full > 100, "a poison");
        var hit = victim(level, 1.5);
        var near = victim(level, 2.5);
        var far = victim(level, 5.0);
        potion.mcc$impact(new MovingObjectPosition(hit));
        assertEquals(full, poison(hit), "the one it hit gets all of it");
        assertEquals((int) (0.5 * full + 0.5), poison(near), "half of it two blocks away");
        assertEquals(0, poison(far));
        assertTrue(potion.mcc$entity.isRemoved());
    }

    @Test
    void aSkullWithersAndBlowsUp() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var skull = thrown(new Casters1710.Skull(null), level);
        var golem = (Monsters1710.Golem) victim(level, 1.0);
        skull.mcc$impact(new MovingObjectPosition(golem));
        assertEquals(1, golem.hits);
        var wither = HostedMob1710.host(golem).getEffect(MobEffects.WITHER);
        assertNotNull(wither);
        assertEquals(200, wither.getDuration(), "ten seconds on normal");
        assertEquals(1, wither.getAmplifier());
        assertEquals(List.of(1.0F), level.blasts());
        assertTrue(skull.mcc$entity.isRemoved());
    }

    @Test
    void theBlueSkullIsSlowerAndBreaksWhatIsHard() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var skull = thrown(new Casters1710.Skull(null), level);
        var blast = new net.minecraft.world.level.Explosion(level, skull.mcc$entity, 0, 64, 0, 1.0F, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        assertEquals(0.95F, skull.drag());
        assertTrue(HostForwards1710.explosionResistance(skull, blast, BlockPos.ZERO, Blocks.OBSIDIAN.defaultBlockState()) > 100.0F);
        skull.setInvulnerable(true);
        assertEquals(0.73F, skull.drag());
        assertEquals(0.8F, HostForwards1710.explosionResistance(skull, blast, BlockPos.ZERO, Blocks.OBSIDIAN.defaultBlockState()));
        assertTrue(HostForwards1710.explosionResistance(skull, blast, BlockPos.ZERO, Blocks.BEDROCK.defaultBlockState()) > 100.0F);
        assertFalse(skull.isBurning());
        assertFalse(skull.canBeCollidedWith());
    }

    @Test
    void anExplosionAsksTheModsEntity() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var charge = thrown(new Casters1710.Charge(null), level);
        var blast = new net.minecraft.world.level.Explosion(level, charge.mcc$entity, 0, 64, 0, 1.0F, false, net.minecraft.world.level.Explosion.BlockInteraction.DESTROY);
        charge.spared = BlockBridge.legacyBlock(Blocks.GLASS.defaultBlockState());
        assertEquals(Boolean.FALSE, HostForwards1710.explosionDestroys(charge, blast, BlockPos.ZERO, Blocks.GLASS.defaultBlockState(), 1.0F));
        assertEquals(Boolean.TRUE, HostForwards1710.explosionDestroys(charge, blast, BlockPos.ZERO, Blocks.STONE.defaultBlockState(), 1.0F));
        assertEquals(7.0F, HostForwards1710.explosionResistance(charge, blast, BlockPos.ZERO, Blocks.STONE.defaultBlockState()));
        assertNull(HostForwards1710.explosionDestroys(HostedMob1710.of(Monsters1710.Golem.class), blast, BlockPos.ZERO, Blocks.STONE.defaultBlockState(), 1.0F));
    }

    @Test
    void aModsWitchThrowsDropsAndShrugsOffMagic() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var witch = HostedMob1710.in(Casters1710.Witch.class, level);
        assertEquals(List.of(1, 2, 2, 3, 3), witch.tasks.taskEntries.stream().map(e -> e.priority).toList());
        assertEquals(List.of(1, 2), witch.targetTasks.taskEntries.stream().map(e -> e.priority).toList());
        assertTrue(witch.tasks.taskEntries.stream().anyMatch(e -> e.action instanceof EntityAIArrowAttack));
        assertTrue(witch.mcc$answers("applyPotionDamageCalculations"), "the host asks it");
        for (int i = 0; i < 300; ++i) witch.die(0);
        assertEquals(Set.of(Items.glowstone_dust, Items.sugar, Items.redstone, Items.spider_eye, Items.glass_bottle, Items.gunpowder, Items.stick),
                Set.copyOf(Casters1710.DROPS));
    }

    @Test
    void aModsGhastDropsTearsAndPowder() throws ReflectiveOperationException {
        var ghast = HostedMob1710.of(Casters1710.Ghast.class);
        for (int i = 0; i < 200; ++i) ghast.die(0);
        assertEquals(Set.of(Items.ghast_tear, Items.gunpowder), Set.copyOf(Casters1710.DROPS));
    }

    @Test
    void aModsWitherFightsLikeTheGames() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withWorldData().withDamage();
        var wither = HostedMob1710.in(Casters1710.Wither.class, level);
        assertEquals(List.of(0, 2, 5, 6, 7), wither.tasks.taskEntries.stream().map(e -> e.priority).toList());
        assertEquals(List.of(1, 2), wither.targetTasks.taskEntries.stream().map(e -> e.priority).toList());
        wither.setInvulTime(2);
        assertFalse(wither.attackEntityFrom(DamageSource.magic, 5.0F), "nothing hurts it while it appears");
        wither.think();
        assertEquals(List.of(), level.blasts());
        wither.think();
        assertEquals(List.of(7.0F), level.blasts());
        assertEquals(0, wither.getInvulTime());
        assertFalse(wither.attackEntityFrom(DamageSource.drown, 5.0F));
        wither.setHealth(wither.getMaxHealth() / 2.0F);
        assertTrue(wither.isArmored());
        assertFalse(wither.attackEntityFrom(new EntityDamageSourceIndirect("arrow", new EntityArrow((World) null), null), 5.0F), "arrows bounce off");
        wither.die();
        assertEquals(List.of(Items.nether_star), Casters1710.DROPS);
    }

    @Test
    void aModsSilverfishLikesStone() throws ReflectiveOperationException {
        var fish = HostedMob1710.in(Casters1710.Silverfish.class, BlocksLevel.of(Map.of(new BlockPos(3, 63, 3), Blocks.STONE.defaultBlockState())).withWorldData().withServer());
        assertEquals(10.0F, fish.getBlockPathWeight(3, 64, 3));
    }

    @Test
    void aModsBatStaysBelowTheSea() throws ReflectiveOperationException {
        var bat = HostedMob1710.in(Casters1710.Bat.class, BlocksLevel.of(Map.of()).withWorldData());
        bat.setLocationAndAngles(0.5, 64.0, 0.5, 0.0F, 0.0F);
        for (int i = 0; i < 50; ++i) assertFalse(bat.getCanSpawnHere());
    }
}
