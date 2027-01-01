package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.ref.WeakReference;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

/** A mod that keeps only a part of a stack's tag still holds the view its changes are read from. */
class WeakStackViews1122Test {
    private static void collect(WeakReference<?> gone) throws InterruptedException {
        for (int i = 0; i < 50 && gone.get() != null; i++) {
            System.gc();
            Thread.sleep(10);
        }
    }

    @Test
    void aPartOfTheTagHoldsItsStack() throws InterruptedException {
        Object view = new Object();
        WeakReference<Object> held = new WeakReference<>(view);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("part", new NBTTagCompound());
        tag.mcc$ownedBy(view);
        NBTTagCompound part = tag.getCompoundTag("part");
        view = null;
        tag = null;
        System.gc();
        Thread.sleep(20);
        System.gc();
        assertNotNull(held.get());
        part.setInteger("n", 1);
        part = null;
        collect(held);
        assertNull(held.get());
    }
}
