package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.monster.zombie.Zombie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;

/** Attributes of a 1.15 mod's own: their ids, and the map that is there before the entity's constructor makes one. */
class OwnAttributes1152Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
        GameForTests.living();
    }

    @Test
    void theNameMakesTheId() {
        assertEquals("mod:generic.fall_resistance", OwnAttributes1152.id("mod", "generic.fallResistance").toString());
        assertEquals("mod:jump_height", OwnAttributes1152.id("mod", "Jump Height").toString());
        assertEquals("legacyconnector:reach", OwnAttributes1152.id("?", "reach").toString());
    }

    @Test
    void anEffectKeepsTheHolderOfTheComingEntry() {
        var own = new RangedAttribute("test.own", 0, 0, 10);
        assertEquals("mod:test.own", OwnAttributes1152.add(own, "mod", "test.own").toString());
        assertEquals("mod:test.own_2", OwnAttributes1152.add(new RangedAttribute("test.own", 0, 0, 10), "mod", "test.own").toString());
        var holder = HolderCompat.holder(own);
        assertEquals(net.minecraft.core.Holder.Kind.REFERENCE, holder.kind());
        assertEquals("mod:test.own", holder.unwrapKey().orElseThrow().identifier().toString());
    }

    @Test
    void anAttributeMadeTooLateIsStillTheModsOwn() throws Exception {
        LivingEntity zombie = unmade();
        var late = new RangedAttribute("test.late", 3, 0, 10);
        assertNull(OwnAttributes1152.attribute(zombie, late));
        var added = OwnAttributes1152.register(OwnAttributes1152.attributes(zombie), late);
        assertSame(added, OwnAttributes1152.attribute(zombie, late));
        assertSame(added, OwnAttributes1152.register(OwnAttributes1152.attributes(zombie), late));
        assertEquals(3, added.getValue());
        assertNull(OwnAttributes1152.attribute(unmade(), late));
    }

    private static LivingEntity unmade() throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var zombie = (Zombie) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(Zombie.class);
        var type = net.minecraft.world.entity.Entity.class.getDeclaredField("type");
        type.setAccessible(true);
        type.set(zombie, EntityType.ZOMBIE);
        return zombie;
    }

    @Test
    void theConstructorTakesTheMapAskedForBefore() throws Exception {
        LivingEntity zombie = unmade(), other = unmade();
        assertNull(zombie.getAttributes());
        AttributeMap early = OwnAttributes1152.attributes(zombie);
        assertSame(early, OwnAttributes1152.attributes(zombie));
        assertNotNull(OwnAttributes1152.attribute(zombie, Attributes.ATTACK_DAMAGE.value()));
        AttributeMap made = new AttributeMap(null);
        assertSame(made, OwnAttributes1152.take(other, made));
        assertSame(early, OwnAttributes1152.take(zombie, made));
        assertSame(made, OwnAttributes1152.take(zombie, made), "only once");
    }
}
