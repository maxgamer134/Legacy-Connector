package legacyconnector.v1_7_10.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** 1.7.10's client marked values received from the server as a change: entities poll {@code hasChanges} and reload their state. */
class DataWatcherServerValuesTest {
    @Test
    void valuesFromTheServerMarkTheWatcherChanged() {
        DataWatcher watcher = new DataWatcher(null);
        watcher.addObject(20, Byte.valueOf((byte) 7));
        watcher.func_111144_e();
        assertFalse(watcher.hasChanges());

        CompoundTag tag = new CompoundTag();
        tag.putByte("20", (byte) 3);
        watcher.mcc$fromTag(tag);

        assertEquals(3, watcher.getWatchableObjectByte(20));
        assertTrue(watcher.hasChanges());
        watcher.func_111144_e();
        assertFalse(watcher.hasChanges());
    }

    /** Slot 6 is the health of living entities; other entities (a thrown brew) and a mod's living entity that registers it itself have their own data there. */
    @Test
    void slotSixOfAnEntityThatIsNotLivingReachesTheClient() throws ReflectiveOperationException {
        DataWatcher watcher = new DataWatcher(null);
        watcher.addObject(6, Integer.valueOf(41));
        assertEquals(41, watcher.mcc$toTag().getInt("6"));

        var living = org.kylebeep.legacyconnector.Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityZombie.class);
        DataWatcher own = new DataWatcher(living);
        own.addObject(6, Float.valueOf(1.0F));
        assertFalse(own.mcc$toTag().contains("6"), "the modern entity syncs its health itself");
        own.addObject(6, Integer.valueOf(9));
        assertEquals(9, own.mcc$toTag().getInt("6"));
        assertEquals(9, own.getWatchableObjectInt(6));
    }

    @Test
    void theEntityIsToldOfAChangeItMakesItself() {
        java.util.List<Integer> told = new java.util.ArrayList<>();
        DataWatcher watcher = new DataWatcher(new Entity((legacyconnector.v1_7_10.net.minecraft.world.World) null) {
            @Override
            public void func_145781_i(int id) {
                told.add(id);
            }
        });
        watcher.addObject(20, Byte.valueOf((byte) 7));

        watcher.updateObject(20, Byte.valueOf((byte) 3));
        watcher.updateObject(20, Byte.valueOf((byte) 3));

        assertEquals(java.util.List.of(20), told);
    }

    /** With wider ids (EndlessIDs) a mod's value may sit above 31: it is sent as itself, not as the slot 32 below. */
    @Test
    void aWideSlotIsSentAsItself() {
        DataWatcher watcher = new DataWatcher(new Entity((legacyconnector.v1_7_10.net.minecraft.world.World) null) {});
        watcher.addObject(6, Integer.valueOf(41));
        watcher.mcc$ownDone();
        watcher.addObjectByDataType(38, 2);
        watcher.updateObject(38, Integer.valueOf(5));

        CompoundTag sent = watcher.mcc$foreignValues();
        assertEquals(5, sent.getInt("38"));
        assertFalse(sent.contains("6"));
    }

    @Test
    void anUnchangedValueIsNoChange() {
        DataWatcher watcher = new DataWatcher(null);
        watcher.addObject(20, Byte.valueOf((byte) 7));
        watcher.func_111144_e();

        CompoundTag tag = new CompoundTag();
        tag.putByte("20", (byte) 7);
        watcher.mcc$fromTag(tag);

        assertFalse(watcher.hasChanges());
    }
}
