package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.alchemy.PotionContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** The plain splash potion a 1.7.10 mod throws is the game's of today, with what its 1.7.10 number says in it. */
class PlainPotion1710Test {
    private BlocksLevel level;
    private World world;

    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void world() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage();
        world = World.mcc$wrap(level);
    }

    private EntityLivingBase pig() {
        return (EntityLivingBase) EntityBridge.wrap(EntityType.PIG.create(level));
    }

    /** Saved under the game's own name and read back. */
    private Entity again(Entity shot, String name) {
        var tag = new CompoundTag();
        assertTrue(shot.mcc$entity.saveAsPassenger(tag));
        assertEquals(name, tag.getString("id"));
        return EntityBridge.wrap(EntityType.create(tag, level).orElseThrow());
    }

    private static java.util.List<String> effects(EntityPotion potion) {
        return effects(((ThrownPotion) potion.mcc$entity).getItem());
    }

    private static java.util.List<String> effects(net.minecraft.world.item.ItemStack bottle) {
        var out = new java.util.ArrayList<String>();
        for (var e : bottle.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getAllEffects()) {
            out.add(e.getEffect().unwrapKey().orElseThrow().location().getPath() + " " + e.getAmplifier() + " " + e.getDuration());
        }
        return out;
    }

    /** The bottle of that number, as a player holds it; its effects and their strength are those of 1.7.10's table, and last as long as today's. */
    private static java.util.List<String> old(int damage) {
        var bottle = effects(org.kylebeep.legacyconnector.v1_7_10.bridge.Brewing1710.stackOf(damage));
        assertEquals(table(damage), bottle.stream().map(e -> e.substring(0, e.lastIndexOf(' '))).toList(), "" + damage);
        return bottle;
    }

    private static java.util.List<String> table(int damage) {
        var out = new java.util.ArrayList<String>();
        for (Object o : legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper.getPotionEffects(damage, false)) {
            var e = (legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect) o;
            out.add(org.kylebeep.legacyconnector.v1_7_10.bridge.PotionBridge.effect(e.getPotionID()).unwrapKey().orElseThrow().location().getPath()
                    + " " + e.getAmplifier());
        }
        return out;
    }

    /** Splash potions of several numbers, thrown by a mob. */
    @Test
    void itHoldsWhatItsNumberSays() {
        var pig = pig();
        for (int damage : new int[] {32732, 32660, 32698, 16388, 16421}) {
            var potion = new EntityPotion(world, pig, damage);
            assertSame(ThrownPotion.class, potion.mcc$entity.getClass());
            assertSame(pig.mcc$entity, ((ThrownPotion) potion.mcc$entity).getOwner());
            assertFalse(old(damage).isEmpty(), "" + damage);
            assertEquals(old(damage), effects(potion), "" + damage);
        }
    }

    /** Another number given before it is thrown, as mods do. */
    @Test
    void theModChangesTheNumber() {
        var potion = new EntityPotion(world, pig(), 32732);
        potion.setPotionDamage(32660);
        assertEquals(old(32660), effects(potion));
        potion.setPotionDamage(32698);
        assertEquals(old(32698), effects(potion));
        assertTrue(world.spawnEntityInWorld(potion));
        assertEquals(java.util.List.of(potion.mcc$entity), level.entities);
        var back = again(potion, "minecraft:potion");
        assertEquals(old(32698), effects((EntityPotion) back));
    }
}
