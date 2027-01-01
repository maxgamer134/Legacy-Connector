package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.OwnAttributes;

/** An attribute only a mod knows is saved with the entity, as every attribute was in 1.12.2. */
class OwnAttributes1122Test {
    private static final UUID KIND = UUID.fromString("3f1f1a35-7f5c-4b62-9d3c-0b8f3f6d1c11"), WORN = UUID.fromString("5a7d9e20-1c7e-4f0f-8b1b-6f2c5c3f2a22");
    private static final IAttribute OWN = new RangedAttribute(null, "test.kind", -2.0D, -2.0D, 100.0D);

    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    private static EntityLivingBase mob(boolean known) throws ReflectiveOperationException {
        var view = new Mob((LivingEntity) EntityType.ZOMBIE.create(BlocksLevel.of(Map.of()).withWorldData()));
        if (known) view.getAttributeMap().registerAttribute(OWN).setBaseValue(-2.0D);
        return view;
    }

    private static final class Mob extends EntityLivingBase {
        Mob(LivingEntity modern) {
            super(modern);
        }
    }

    @Test
    void itsBaseAndSavedModifiersComeBack() throws ReflectiveOperationException {
        var mob = mob(true);
        var own = mob.getEntityAttribute(OWN);
        own.setBaseValue(1.0D);
        own.applyModifier(new AttributeModifier(KIND, "kind", 5.0D, 0));
        own.applyModifier(new AttributeModifier(WORN, "worn", 3.0D, 0).setSaved(false));
        var data = new CompoundTag();
        mob.mcc$saveOwnAttributes(data);

        var back = mob(true);
        back.mcc$loadOwnAttributes(data);
        var read = back.getEntityAttribute(OWN);
        assertEquals(1.0D, read.getBaseValue());
        assertEquals(6.0D, read.getAttributeValue(), "the kind, without what was marked as not saved");
        assertEquals("kind", read.getModifier(KIND).getName());
        assertNull(read.getModifier(WORN));
        // read once more (a view made before the data was): nothing doubles
        back.mcc$loadOwnAttributes(data);
        assertEquals(6.0D, read.getAttributeValue());
    }

    /** The modern entity writes what it has itself. */
    @Test
    void theGamesOwnAreLeftToTheGame() throws ReflectiveOperationException {
        var mob = mob(false);
        mob.getAttributeMap().registerAttribute(SharedMonsterAttributes.MAX_HEALTH);
        var data = new CompoundTag();
        mob.mcc$saveOwnAttributes(data);
        assertTrue(data.isEmpty(), data.toString());
    }

    @Test
    void theyWaitForAModThatIsAway() throws ReflectiveOperationException {
        var mob = mob(true);
        mob.getEntityAttribute(OWN).setBaseValue(7.0D);
        var data = new CompoundTag();
        mob.mcc$saveOwnAttributes(data);
        var without = mob(false);
        without.getAttributeMap().registerAttribute(SharedMonsterAttributes.MAX_HEALTH);
        without.mcc$loadOwnAttributes(data);
        without.mcc$saveOwnAttributes(data);
        var back = mob(true);
        back.mcc$loadOwnAttributes(data);
        assertEquals(7.0D, back.getEntityAttribute(OWN).getBaseValue());
        back.mcc$saveOwnAttributes(data);
        assertEquals(1, OwnAttributes.read(data, "1.12.2").size(), "one entry each");
        assertFalse(OwnAttributes.read(data, "1.12.2").isEmpty());
    }
}
