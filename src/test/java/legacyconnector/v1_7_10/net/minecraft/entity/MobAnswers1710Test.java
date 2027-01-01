package legacyconnector.v1_7_10.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySlime;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.IMob;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAmbientCreature;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityAnimal;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityChicken;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityHorse;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityWaterMob;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What a mob answers a mod and what its protected methods do, as 1.7.10's living entities. */
class MobAnswers1710Test {
    @BeforeAll static void boot() {
        GameForTests.living();
    }

    private static final class Air extends World {
        Air() {
            super((net.minecraft.world.level.LevelAccessor) null);
        }

        @Override public boolean spawnEntityInWorld(Entity entity) {
            return true;
        }
    }

    private static World air() throws ReflectiveOperationException {
        var air = Allocated.of(Air.class);
        air.rand = new Random(1);
        return air;
    }

    private static Pig modernPig() throws ReflectiveOperationException {
        return new Pig(net.minecraft.world.entity.EntityType.PIG, BlocksLevel.of(Map.of()).withWorldData());
    }

    /** The client's removal took the effect out of the list and ran no end of it: what the effect changed stays. */
    @Test void removingAnEffectOnTheClientsSideRunsNoEndOfIt() throws Exception {
        var modern = modernPig();
        var pig = new EntityPig(modern) {};
        pig.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 200, 0));
        int modifiers = modern.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().size();
        assertTrue(modifiers > 0);
        pig.removePotionEffectClient(Potion.moveSpeed.id);
        assertTrue(modern.getActiveEffects().isEmpty());
        assertEquals(modifiers, modern.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().size());
    }

    private static final class Armoured extends EntityPig {
        final List<Float> wear = new ArrayList<>();

        Armoured(Pig modern) {
            super(modern);
        }

        @Override public int getTotalArmorValue() {
            return 10;
        }

        @Override protected void damageArmor(float damage) {
            wear.add(damage);
        }
    }

    /** The armour sum also wore the armour, by the damage as it came in. */
    @Test void armourTakesItsShareAndIsWornByTheWholeHit() throws Exception {
        var mob = new Armoured(modernPig());
        assertEquals(12.0F, mob.mcc$applyArmorCalculations(DamageSource.cactus, 20.0F), 1.0E-4F);
        assertEquals(List.of(20.0F), mob.wear);
        mob.wear.clear();
        assertEquals(20.0F, mob.mcc$applyArmorCalculations(DamageSource.fall, 20.0F), 1.0E-4F);
        assertTrue(mob.wear.isEmpty(), "damage that ignores armour wears none");
    }

    @Test void theFleeingBonusHasItsOwnId() {
        assertEquals(UUID.fromString("E199AD21-BA8A-4C53-8D13-6182D5C69D3A"), EntityCreature.field_110179_h);
    }

    @Test void eachSpawnKindNamesItsClassAndItsElement() {
        assertSame(IMob.class, EnumCreatureType.monster.getCreatureClass());
        assertSame(EntityAnimal.class, EnumCreatureType.creature.getCreatureClass());
        assertSame(EntityAmbientCreature.class, EnumCreatureType.ambient.getCreatureClass());
        assertSame(EntityWaterMob.class, EnumCreatureType.waterCreature.getCreatureClass());
        assertSame(Material.air, EnumCreatureType.monster.getCreatureMaterial());
        assertSame(Material.air, EnumCreatureType.ambient.getCreatureMaterial());
        assertSame(Material.water, EnumCreatureType.waterCreature.getCreatureMaterial());
    }

    private static final class Green extends EntitySlime {
        Green(World world) {
            super(world);
        }

        @Override public void playSound(String name, float volume, float pitch) {}

        int delay() {
            return getJumpDelay();
        }

        void ease() {
            alterSquishAmount();
        }

        boolean soundsOnJump() {
            return makesSoundOnJump();
        }

        boolean soundsOnLand() {
            return makesSoundOnLand();
        }
    }

    @Test void aSlimesJumpsSquashAndSounds() throws Exception {
        var slime = new Green(air());
        slime.rand = new Random(7);
        assertEquals(new Random(7).nextInt(20) + 10, slime.delay());
        EntitySlime.mcc$set$squishAmount(slime, 1.0F);
        slime.ease();
        assertEquals(0.6F, EntitySlime.mcc$get$squishAmount(slime), 1.0E-6F);
        slime.setSlimeSize(1);
        assertTrue(slime.soundsOnJump());
        assertFalse(slime.soundsOnLand());
        slime.setSlimeSize(4);
        assertTrue(slime.soundsOnLand());
    }

    @Test void aChickenJockeyStaysMarked() throws Exception {
        var chicken = new EntityChicken(air()) {};
        assertFalse(chicken.func_152116_bZ());
        chicken.func_152117_i(true);
        assertTrue(chicken.func_152116_bZ());
    }

    private static void mouth(EntityHorse horse, String name, float value) throws ReflectiveOperationException {
        Field field = EntityHorse.class.getDeclaredField(name);
        field.setAccessible(true);
        field.setFloat(horse, value);
    }

    @Test void whatAHorseSaysOfItself() throws Exception {
        var horse = new EntityHorse(air()) {};
        mouth(horse, "prevMouthOpenness", 0.2F);
        mouth(horse, "mouthOpenness", 1.0F);
        assertEquals(0.4F, horse.func_110201_q(0.25F), 1.0E-6F);
        horse.setHorseType(0);
        assertFalse(horse.isSterile());
        horse.setHorseType(2);
        assertTrue(horse.isSterile(), "a mule");
        horse.setHorseType(3);
        assertTrue(horse.isSterile(), "a zombie horse");
        assertFalse(horse.isHorseJumping());
        horse.setHorseJumping(true);
        assertTrue(horse.isHorseJumping());
    }
}
