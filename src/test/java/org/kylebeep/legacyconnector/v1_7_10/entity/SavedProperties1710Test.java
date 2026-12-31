package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.IExtendedEntityProperties;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/** Forge 1.7.10's Entity.writeToNBT and readFromNBT hand every extended property the entity's own tag; a mod reads and changes the values there. */
class SavedProperties1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** With what EntityLegacyDataMixin does, which is not applied in a unit test. */
    private static final class Saved extends Pig implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Saved() throws ReflectiveOperationException {
            super(EntityType.PIG, BlocksLevel.of(Map.of()));
        }

        @Override
        public CompoundTag saveWithoutId(CompoundTag tag) {
            EntityBridge.saveExtended(this);
            return super.saveWithoutId(tag);
        }

        @Override
        public void readAdditionalSaveData(CompoundTag tag) {
            Entity known = EntityBridge.existing(this);
            if (known != null) EntityBridge.readSaved(known, this);
            super.readAdditionalSaveData(tag);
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

    private static final class Mana implements IExtendedEntityProperties {
        int mana, loads, saves;
        String extra = "";

        @Override
        public void saveNBTData(NBTTagCompound tag) {
            saves++;
            tag.setInteger("Mana", mana);
        }

        @Override
        public void loadNBTData(NBTTagCompound tag) {
            loads++;
            mana = tag.getInteger("Mana");
            extra = tag.getString("ManaExtra");
        }

        @Override
        public void init(Entity entity, World world) {
        }
    }

    private record One(Saved pig, Entity view, Mana mana) {
        static One of(int value) throws ReflectiveOperationException {
            Saved pig = new Saved();
            Entity view = EntityBridge.wrap(pig);
            Mana mana = new Mana();
            view.registerExtendedProperties("mana", mana);
            mana.mana = value;
            return new One(pig, view, mana);
        }

        NBTTagCompound written() {
            var tag = new NBTTagCompound();
            view.writeToNBT(tag);
            return tag;
        }
    }

    @Test
    void theyStandInTheEntitysTag() throws ReflectiveOperationException {
        One one = One.of(4711);
        assertEquals(4711, one.written().getInteger("Mana"));
        assertEquals(1, one.mana.saves, "asked once");
        one.mana.mana = 5;
        assertEquals(5, one.written().getInteger("Mana"), "the value of now");
    }

    @Test
    void theyAreReadOnceFromIt() throws ReflectiveOperationException {
        var tag = One.of(4711).written();
        One back = One.of(1);
        back.view.readFromNBT(tag);
        assertEquals(4711, back.mana.mana);
        assertEquals(1, back.mana.loads);
    }

    @Test
    void whatAModChangesInTheTagCounts() throws ReflectiveOperationException {
        var tag = One.of(4711).written();
        tag.setInteger("Mana", 12);
        tag.setString("ManaExtra", "new");
        var before = tag.copy();
        One back = One.of(1);
        back.view.readFromNBT(tag);
        assertEquals(12, back.mana.mana);
        assertEquals("new", back.mana.extra);
        assertEquals(1, back.mana.loads);
        assertEquals(before, tag, "the mod's tag is not touched");
    }

    /** The present game's own save, or a tag taken with an older version of the layer: only the persistent data has them. */
    @Test
    void theyAreReadFromThePresentGamesSaveToo() throws ReflectiveOperationException {
        var save = new CompoundTag();
        One.of(4711).pig.saveWithoutId(save);
        assertFalse(save.contains("Mana"), "saved in one place");
        One back = One.of(1);
        back.view.readFromNBT(new NBTTagCompound(save));
        assertEquals(4711, back.mana.mana);
        assertEquals(1, back.mana.loads);
        One loaded = One.of(1);
        loaded.pig.load(save);
        assertEquals(4711, loaded.mana.mana);
        assertEquals(1, loaded.mana.loads);
    }

    /** The original asks every property, whatever the tag has. */
    @Test
    void aTagWithoutThemIsReadToo() throws ReflectiveOperationException {
        One one = One.of(7);
        one.written();
        one.view.readFromNBT(new NBTTagCompound());
        assertEquals(0, one.mana.mana);
        assertEquals(1, one.mana.loads);
    }
}
