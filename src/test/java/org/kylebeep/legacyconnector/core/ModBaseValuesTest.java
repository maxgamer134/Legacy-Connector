package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What an old mod set stays behind with the player who died; what anybody else set comes along, as in 1.21.1. */
class ModBaseValuesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** The game's class with what {@code AttributeInstanceModBaseMixin} adds. */
    private static final class Marked extends AttributeInstance implements ModBaseValues.Mark {
        private boolean mark;

        Marked(Holder<Attribute> attribute) {
            super(attribute, changed -> {});
        }

        @Override
        public boolean legacyconnector$ofOldMod() {
            return mark;
        }

        @Override
        public void legacyconnector$ofOldMod(boolean mark) {
            this.mark = mark;
        }

        @Override
        public void setBaseValue(double value) {
            mark = false;
            super.setBaseValue(value);
        }
    }

    /** A player's attributes: luck 0, knockback resistance 0, speed 0.1. */
    private static final class Body extends AttributeMap {
        final Marked luck = new Marked(Attributes.LUCK), resistance = new Marked(Attributes.KNOCKBACK_RESISTANCE), speed = new Marked(Attributes.MOVEMENT_SPEED);

        Body() {
            super(AttributeSupplier.builder().build());
            speed.setBaseValue(0.1);
        }

        List<AttributeInstance> all() {
            return List.of(luck, resistance, speed);
        }

        @Override
        public AttributeInstance getInstance(Holder<Attribute> attribute) {
            return all().stream().filter(a -> a.getAttribute().value() == attribute.value()).findFirst().orElse(null);
        }
    }

    private static Body after(Body gone) {
        Body fresh = new Body();
        carry(fresh, gone);
        return fresh;
    }

    private static void carry(Body fresh, Body gone) {
        ModBaseValues.carryOver(fresh, gone.all(), () -> gone.all().forEach(a -> fresh.getInstance(a.getAttribute()).setBaseValue(a.getBaseValue())));
    }

    @Test
    void whatAnOldModSetStaysBehind() {
        Body gone = new Body();
        ModBaseValues.set(gone.resistance, 1);
        ModBaseValues.set(gone.speed, 0.3);
        Body back = after(gone);
        assertEquals(0, back.resistance.getBaseValue());
        assertEquals(0.1, back.speed.getBaseValue());
        assertFalse(back.resistance.mark);
    }

    @Test
    void whatAnybodyElseSetComesAlong() {
        Body gone = new Body();
        gone.luck.setBaseValue(5);
        ModBaseValues.set(gone.resistance, 1);
        gone.resistance.setBaseValue(0.5);
        ModBaseValues.set(gone.speed, 0.3);
        gone.speed.setBaseValue(0.3); // the same value, set by a command
        Body back = after(gone);
        assertEquals(5, back.luck.getBaseValue());
        assertEquals(0.5, back.resistance.getBaseValue());
        assertEquals(0.3, back.speed.getBaseValue());
    }

    /** An old mod that already gave the new player something keeps that, and it is the mod's. */
    @Test
    void whatTheNewPlayerGotAlreadyStays() {
        Body gone = new Body(), fresh = new Body();
        ModBaseValues.set(gone.luck, 2.5);
        ModBaseValues.set(fresh.luck, 1);
        carry(fresh, gone);
        assertEquals(1, fresh.luck.getBaseValue());
        assertTrue(fresh.luck.mark);
    }

    @Test
    void theMarkIsSavedWithThePlayer() {
        Body gone = new Body();
        ModBaseValues.set(gone.resistance, 1);
        gone.luck.setBaseValue(5);
        CompoundTag saved = new CompoundTag();
        ModBaseValues.save(gone.all(), saved);
        Body again = new Body();
        again.resistance.setBaseValue(1);
        again.luck.setBaseValue(5);
        ModBaseValues.load(again, saved);
        Body back = after(again);
        assertEquals(0, back.resistance.getBaseValue());
        assertEquals(5, back.luck.getBaseValue());
        CompoundTag nothing = new CompoundTag();
        ModBaseValues.save(back.all(), nothing);
        assertTrue(nothing.isEmpty());
    }

    /** The writes of each version's mods go through the mark; those that do not are the game's. */
    @Test
    void theStepHeightAndReachOfOldModsAreMarked() {
        Marked reach = new Marked(Attributes.BLOCK_INTERACTION_RANGE);
        org.kylebeep.legacyconnector.core.host.BlockReach.setBase(reach, 9);
        assertTrue(reach.mark);
        assertEquals(9, org.kylebeep.legacyconnector.core.host.BlockReach.base(reach));
    }
}
