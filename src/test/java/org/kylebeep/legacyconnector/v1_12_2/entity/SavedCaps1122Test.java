package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** What mods attached to an entity stands in the tag of Entity.writeToNBT, and a mod that changes it there means it. */
class SavedCaps1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** With what EntityLegacyDataMixin does, which is not applied in a unit test. */
    private static final class Saved extends Pig {
        Saved() throws ReflectiveOperationException {
            super(EntityType.PIG, BlocksLevel.of(Map.of()));
        }

        @Override
        public CompoundTag saveWithoutId(CompoundTag tag) {
            EntityBridge1122.saveCaps(this);
            return super.saveWithoutId(tag);
        }

        @Override
        public void readAdditionalSaveData(CompoundTag tag) {
            Entity known = EntityBridge1122.existing(this);
            if (known != null) EntityBridge1122.readSaved(known, this);
            super.readAdditionalSaveData(tag);
        }
    }

    private static ExtendedProperties189Test.Mana mana(Entity view, int value) {
        var mana = new ExtendedProperties189Test.Mana();
        view.registerExtendedProperties("mana", mana);
        mana.value = value;
        return mana;
    }

    private static NBTTagCompound written(int value) throws ReflectiveOperationException {
        Entity view = EntityBridge1122.wrap(new Saved());
        mana(view, value);
        return view.writeToNBT(new NBTTagCompound());
    }

    @Test
    void readOnceFromTheTag() throws ReflectiveOperationException {
        var tag = written(4711);
        assertEquals(4711, tag.getInteger("mana"));
        Entity back = EntityBridge1122.wrap(new Saved());
        var mana = mana(back, 1);
        back.readFromNBT(tag);
        assertEquals(4711, mana.value);
        assertEquals(1, mana.loads);
    }

    @Test
    void whatAModChangesInTheTagCounts() throws ReflectiveOperationException {
        var tag = written(4711);
        tag.setInteger("mana", 12);
        Entity back = EntityBridge1122.wrap(new Saved());
        var mana = mana(back, 1);
        back.readFromNBT(tag);
        assertEquals(12, mana.value);
        assertEquals(1, mana.loads);
    }

    @Test
    void readFromThePresentGamesSaveToo() throws ReflectiveOperationException {
        var save = new CompoundTag();
        var pig = new Saved();
        mana(EntityBridge1122.wrap(pig), 4711);
        pig.saveWithoutId(save);
        Entity back = EntityBridge1122.wrap(new Saved());
        var mana = mana(back, 1);
        back.readFromNBT(new NBTTagCompound(save));
        assertEquals(4711, mana.value);
        assertEquals(1, mana.loads);
    }
}
