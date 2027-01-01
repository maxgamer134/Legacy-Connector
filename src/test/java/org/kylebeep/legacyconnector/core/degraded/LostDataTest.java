package org.kylebeep.legacyconnector.core.degraded;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        String api = "net.minecraft.nbt.LostDataProbe.func_150298_a(Ljava/lang/String;Lnet/minecraft/nbt/NBTBase;)V";
        for (int i = 0; i < 5; i++) Synth.stub(api);
        assertEquals(1, noted("LostDataProbe")[0], "one line for the member");
        Synth.stub("net.minecraft.block.LostDataOther.onNeighborChange(III)V");
        assertEquals(0, noted("LostDataOther")[0]);
    }

    @Test
    void aStubOfAWholeFileOrPacketThrowsEveryTime() {
        String api = "net.minecraft.nbt.LostDataFile.func_150298_a(Ljava/lang/String;Lnet/minecraft/nbt/NBTBase;Ljava/io/DataOutput;)V";
        for (int i = 0; i < 3; i++) assertThrows(UnsupportedOperationException.class, () -> Synth.stub(api));
        assertEquals(1, noted("LostDataFile")[0], "one line for the member");
        assertTrue(LostData.isWhole("a.B.func_1(Lnet/minecraft/network/PacketBuffer;)V"));
        assertTrue(LostData.isWhole("a.B.write(Lnet/minecraft/nbt/NBTTagCompound;Ljava/io/File;)V"));
        assertTrue(LostData.isWhole("net.minecraft.world.chunk.storage.RegionFile.write(II[BI)V"));
        assertFalse(LostData.isWhole("a.B.writeToNBT(Lnet/minecraft/nbt/NBTTagCompound;)V"));
        assertFalse(LostData.isWhole("a.B.acceptOptions(Ljava/util/List;Ljava/io/File;)V"));
    }

    @Test
    void whatWasEmptyInTheOldGameIsNoLoss() {
        assertDoesNotThrow(() -> Synth.stub("net.minecraft.nbt.NBTTagEnd.func_74734_a(Ljava/io/DataOutput;)V"));
        assertFalse(LostData.isData("net.minecraft.entity.effect.EntityLightningBolt.func_70014_b(Lnet/minecraft/nbt/NBTTagCompound;)V"));
        assertFalse(LostData.isData("net.minecraft.entity.effect.EntityLightningBolt.writeEntityToNBT(Lnet/minecraft/nbt/NBTTagCompound;)V"));
        assertDoesNotThrow(() -> Synth.stub("a.B.<init>(Ljava/io/InputStream;)V"), "a constructor was quiet and stays so");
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
