package org.kylebeep.legacyconnector.core.degraded;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.synth.Synth;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SoftLink1201Runtime;

/** What a mod saves through a member that is missing here is not lost in silence, and does not take the rest of the save with it. */
class LostDataTest {
    private static long[] noted(String member) {
        return Degraded.totals(Degraded.Category.DATA_LOST, key -> key.contains(member));
    }

    @Test
    void aStubOfTheOldApiThatWritesIsNoted() {
        String api = "net.minecraft.nbt.LostDataProbe.func_150298_a(Ljava/lang/String;Lnet/minecraft/nbt/NBTBase;Ljava/io/DataOutput;)V";
        for (int i = 0; i < 5; i++) Synth.stub(api);
        assertEquals(1, noted("LostDataProbe")[0], "one line for the member");
        Synth.stub("net.minecraft.block.LostDataOther.onNeighborChange(III)V");
        assertEquals(0, noted("LostDataOther")[0]);
    }

    @Test
    void dataIsToldByNameAndArguments() {
        assertTrue(LostData.isData("a.B.writeToNBT(Lnet/minecraft/nbt/NBTTagCompound;)Lnet/minecraft/nbt/NBTTagCompound;"));
        assertTrue(LostData.isData("a.B.markDirty()V"));
        assertTrue(LostData.isData("a.B.saveAllChunks(Z)V"));
        assertTrue(LostData.isData("a.B.func_1(Lnet/minecraft/network/PacketBuffer;)V"));
        assertFalse(LostData.isData("a.B.loadScreen()V"));
        assertFalse(LostData.isData("a.B.getTag()Lnet/minecraft/nbt/NBTTagCompound;"));
        assertFalse(LostData.isData("a.B.savedStates()I"));
        assertFalse(LostData.isData("a.B.field"));
    }

    @Test
    void aMissingMemberOfANewerModDoesNotStopTheSave() {
        SoftLink1201Runtime.setStrictForTests(false);
        try {
            assertDoesNotThrow(() -> SoftLink1201Runtime.lost("net/minecraft/LostDataGone.save(Lnet/minecraft/nbt/CompoundTag;)V @ mod/Own"));
        } finally {
            SoftLink1201Runtime.setStrictForTests(null);
        }
        assertEquals(1, noted("LostDataGone")[0]);
    }
}
