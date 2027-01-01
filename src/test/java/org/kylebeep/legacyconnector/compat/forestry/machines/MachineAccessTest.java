package org.kylebeep.legacyconnector.compat.forestry.machines;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forestry 4's lock: who may do what to a machine. */
class MachineAccessTest {
    private static final GameProfile OWNER = new GameProfile(new UUID(1, 2), "someone"), OTHER = new GameProfile(new UUID(3, 4), "else");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static MachineAccess of(int access) {
        MachineAccess out = new MachineAccess();
        out.owner(OWNER);
        for (int i = 0; i < access; i++) assertTrue(out.change(OWNER));
        assertEquals(access, out.access());
        return out;
    }

    private static boolean[] may(MachineAccess lock, GameProfile who, boolean op) {
        return new boolean[] {lock.allowsViewing(who, op), lock.allowsAlteration(who, op)};
    }

    @Test
    void whoMayLookAndWhoMayTake() {
        for (int access = 0; access < 3; access++) {
            assertArrayEquals(new boolean[] {true, true}, may(of(access), OWNER, false));
            assertArrayEquals(new boolean[] {true, true}, may(of(access), OTHER, true), "an operator");
            assertArrayEquals(new boolean[] {access < 2, access == 0}, may(of(access), OTHER, false), "access " + access);
            assertEquals(access == 0, of(access).allowsPipes());
        }
        MachineAccess nobodys = new MachineAccess();
        assertArrayEquals(new boolean[] {true, true}, may(nobodys, OTHER, false));
    }

    @Test
    void onlyTheOwnerSwitchesAndInACircle() {
        MachineAccess lock = of(2);
        assertFalse(lock.change(OTHER));
        assertEquals(MachineAccess.PRIVATE, lock.access());
        assertTrue(lock.change(OWNER));
        assertEquals(MachineAccess.SHARED, lock.access());
        assertFalse(new MachineAccess().change(OTHER), "nobody's");
    }

    @Test
    void theOwnerIsKnownByIdAndWithoutOneByName() {
        assertTrue(MachineAccess.same(OWNER, new GameProfile(new UUID(1, 2), "renamed")));
        assertFalse(MachineAccess.same(OWNER, new GameProfile(new UUID(3, 4), "someone")));
        NBTTagCompound tag = new NBTTagCompound(), owner = new NBTTagCompound();
        owner.setString("Name", "someone");
        tag.setTag("owner", owner);
        tag.setInteger("Access", 2);
        MachineAccess read = new MachineAccess();
        read.read(tag);
        assertArrayEquals(new boolean[] {true, true}, may(read, OWNER, false));
        assertArrayEquals(new boolean[] {false, false}, may(read, OTHER, false));
    }

    @Test
    void itIsSavedAsForestry4SavedIt() {
        NBTTagCompound tag = new NBTTagCompound();
        of(1).write(tag);
        assertEquals(1, tag.getInteger("Access"));
        assertEquals("someone", tag.getCompoundTag("owner").getString("Name"));
        assertEquals(new UUID(1, 2).toString(), tag.getCompoundTag("owner").getString("Id"));
        MachineAccess again = new MachineAccess();
        again.read(tag);
        assertEquals(1, again.access());
        assertEquals(OWNER, again.owner());
        again.read(new NBTTagCompound());
        assertEquals(0, again.access());
        NBTTagCompound wrong = new NBTTagCompound();
        wrong.setInteger("Access", 7);
        again.read(wrong);
        assertEquals(0, again.access());
        NBTTagCompound none = new NBTTagCompound();
        new MachineAccess().write(none);
        assertNull(none.getTag("owner"));
    }

    @Test
    void aPipeReachesOnlyASharedMachine() {
        RainTankTile tile = new RainTankTile();
        tile.setInventorySlotContents(RainCore.OUT, new ItemStack(Items.water_bucket));
        ItemStack bucket = new ItemStack(Items.bucket);
        for (int access = 0; access < 3; access++) {
            NBTTagCompound tag = new NBTTagCompound();
            tile.writeToNBT(tag);
            tag.setInteger("Access", access);
            tile.readFromNBT(tag);
            boolean shared = access == 0;
            assertEquals(shared ? 2 : 0, tile.getAccessibleSlotsFromSide(1).length);
            assertEquals(shared, tile.canInsertItem(RainCore.IN, bucket, 1));
            assertEquals(shared, tile.canExtractItem(RainCore.OUT, tile.getStackInSlot(RainCore.OUT), 1));
            assertTrue(tile.takes(RainCore.IN, bucket), "by hand");
        }
    }
}
