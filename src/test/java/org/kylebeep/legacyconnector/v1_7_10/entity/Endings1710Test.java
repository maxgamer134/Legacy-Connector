package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Animals1710;
import testmod1710.Endings1710;

/** What the game's own classes of 1.7.10 did for a mod's subclass (EntityDragon, EntityLightningBolt, EntityAnimal, EnchantmentDamage; read from their bytecode). */
class Endings1710Test {
    private Endings1710.Land land;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void empty() throws ReflectiveOperationException {
        land = Allocated.of(Endings1710.Land.class).reset();
    }

    @Test
    void aModsDragonDiesAsTheGamesDid() throws ReflectiveOperationException {
        var dragon = HostedMob1710.of(Endings1710.Dragon.class);
        dragon.land = land;
        for (int i = 0; i < 199; i++) HostedMob1710.host(dragon).tickDeath();
        assertEquals(199, legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon.mcc$get$deathTicks(dragon));
        assertEquals(0, dragon.gone);
        assertSame(Blocks.air, land.getBlock(0, 64, 0));
        assertEquals(1, land.log.stream().filter("broadcast 1018"::equals).count());
        HostedMob1710.host(dragon).tickDeath();
        assertEquals(1, dragon.gone);
        assertEquals(12000, land.experience);
        assertEquals(20.0, dragon.risen, 1.0E-4);
        assertEquals(21, land.log.stream().filter(l -> l.startsWith("hugeexplosion")).count());
        for (int y : new int[] {63, 64, 65, 66, 67}) assertSame(Blocks.bedrock, land.getBlock(0, y, 0), "y " + y);
        assertSame(Blocks.dragon_egg, land.getBlock(0, 68, 0));
        assertSame(Blocks.torch, land.getBlock(1, 66, 0));
        assertSame(Blocks.end_portal, land.getBlock(2, 64, 1));
        assertSame(Blocks.bedrock, land.getBlock(3, 64, 0));
        assertSame(Blocks.air, land.getBlock(3, 63, 0));
        assertSame(Blocks.air, land.getBlock(4, 64, 0));
        assertFalse(legacyconnector.v1_7_10.net.minecraft.block.BlockEndPortal.field_149948_a);
    }

    @Test
    void aModsBoltStrikesBurnsAndEnds() throws ReflectiveOperationException {
        var spider = HostedMob1710.of(Endings1710.Spider.class);
        land.near.add(spider);
        land.setBlock(0, 64, 0, Blocks.stone); // fire needs ground that is solid on top, or something that burns
        var cold = new Endings1710.Bolt(land, 0.5, 65, 0.5);
        assertSame(Blocks.air, land.getBlock(0, 65, 0), "the rule keeps fires out");
        land.fires = true;
        var bolt = new Endings1710.Bolt(land, 0.5, 65, 0.5);
        assertSame(Blocks.fire, land.getBlock(0, 65, 0));
        for (int i = 0; i < 200 && !Entity.mcc$get$isDead(bolt); i++) bolt.onUpdate();
        assertTrue(Entity.mcc$get$isDead(bolt), "it ends by itself");
        assertTrue(bolt.updates > 2);
        assertTrue(spider.struck >= 2, "struck " + spider.struck);
        assertEquals(-2.5, land.asked.minX);
        assertEquals(62.0, land.asked.minY);
        assertEquals(74.0, land.asked.maxY);
        assertFalse(Entity.mcc$get$isDead(cold));
    }

    @Test
    void baneOfArthropodsSlowsThem() throws ReflectiveOperationException {
        var spider = HostedMob1710.of(Endings1710.Spider.class);
        Enchantment.baneOfArthropods.func_151368_a(spider, spider, 3);
        assertEquals(1, spider.given.size());
        var effect = spider.given.get(0);
        assertEquals(Potion.moveSlowdown.id, effect.getPotionID());
        assertEquals(3, effect.getAmplifier());
        assertTrue(effect.getDuration() >= 20 && effect.getDuration() < 50, "" + effect.getDuration());
        Enchantment.smite.func_151368_a(spider, spider, 3);
        Enchantment.baneOfArthropods.func_151368_a(spider, HostedMob1710.of(Animals1710.Cow.class), 3);
        assertEquals(1, spider.given.size());
    }
}
