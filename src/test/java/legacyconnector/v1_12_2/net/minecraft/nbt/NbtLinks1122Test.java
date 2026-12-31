package legacyconnector.v1_12_2.net.minecraft.nbt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.ref.WeakReference;
import java.util.concurrent.CountDownLatch;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** A tag knows no parent in the original: a kept part holds none of the rest, and writes to it are still told to what listens above. */
class NbtLinks1122Test {
    private static void collect(WeakReference<?> gone) throws InterruptedException {
        for (int i = 0; i < 50 && gone.get() != null; i++) {
            System.gc();
            Thread.sleep(10);
        }
    }

    /** {@code small: {deep: {}}, list: [{}], n: 1, big: [...]} */
    private static CompoundTag data() {
        CompoundTag root = new CompoundTag();
        CompoundTag small = new CompoundTag();
        small.put("deep", new CompoundTag());
        root.put("small", small);
        ListTag list = new ListTag();
        list.add(new CompoundTag());
        root.put("list", list);
        root.putInt("n", 1);
        root.putByteArray("big", new byte[1 << 16]);
        return root;
    }

    private interface Part {
        NBTBase of(NBTTagCompound root);
    }

    private static void keptAlone(Part part) throws InterruptedException {
        NBTTagCompound root = new NBTTagCompound(data());
        WeakReference<Object> view = new WeakReference<>(root);
        WeakReference<Object> big = new WeakReference<>(root.mcc$modern().get("big"));
        NBTBase kept = part.of(root);
        root = null;
        collect(view);
        collect(big);
        assertNull(view.get(), "the whole tag is held by a part of it");
        assertNull(big.get(), "a sibling's data is held by a part of the tag");
        assertNotNull(kept);
    }

    @Test
    void aKeptCompoundHoldsNothingElse() throws InterruptedException {
        keptAlone(r -> r.getCompoundTag("small"));
    }

    @Test
    void aKeptGrandchildHoldsNothingElse() throws InterruptedException {
        keptAlone(r -> r.getCompoundTag("small").getCompoundTag("deep"));
    }

    @Test
    void aKeptListEntryHoldsNothingElse() throws InterruptedException {
        keptAlone(r -> ((NBTTagList) r.getTag("list")).getCompoundTagAt(0));
    }

    @Test
    void aKeptNumberHoldsNothingElse() throws InterruptedException {
        keptAlone(r -> r.getTag("n"));
    }

    @Test
    void aKeptInsertedTagHoldsNothingElse() throws InterruptedException {
        keptAlone(r -> {
            NBTTagCompound mine = new NBTTagCompound();
            r.setTag("mine", mine);
            return mine;
        });
    }

    @Test
    void writesBelowReachAListenerSetAfterTheTagsWereHandedOut() {
        NBTTagCompound root = new NBTTagCompound(data());
        NBTTagCompound small = root.getCompoundTag("small");
        NBTTagCompound deep = small.getCompoundTag("deep");
        NBTTagCompound entry = ((NBTTagList) root.getTag("list")).getCompoundTagAt(0);
        int[] atRoot = {0}, atSmall = {0};
        root.mcc$setChangeListener(() -> atRoot[0]++);
        small.mcc$setChangeListener(() -> atSmall[0]++);
        int root0 = root.mcc$writes(), small0 = small.mcc$writes(), deep0 = deep.mcc$writes();
        deep.setInteger("a", 1);
        assertEquals(1, atRoot[0]);
        assertEquals(1, atSmall[0]);
        entry.setInteger("a", 1);
        assertEquals(2, atRoot[0]);
        assertEquals(1, atSmall[0]);
        small.setInteger("a", 1);
        root.setInteger("a", 1);
        assertEquals(4, atRoot[0]);
        assertEquals(2, atSmall[0]);
        assertEquals(root0 + 4, root.mcc$writes());
        assertEquals(small0 + 2, small.mcc$writes());
        assertEquals(deep0 + 1, deep.mcc$writes());
    }

    /** The listener stands for an item stack: a part of its tag, kept alone, still writes back to it. */
    @Test
    void aKeptGrandchildHoldsWhatListensAbove() throws InterruptedException {
        NBTTagCompound root = new NBTTagCompound(data());
        NBTTagCompound deep = root.getCompoundTag("small").getCompoundTag("deep");
        int[] told = {0};
        Object stack = new Object();
        WeakReference<Object> held = new WeakReference<>(stack);
        root.mcc$setChangeListener(listener(stack, told));
        stack = null;
        root = null;
        System.gc();
        Thread.sleep(20);
        System.gc();
        assertNotNull(held.get());
        deep.setInteger("a", 1);
        assertEquals(1, told[0]);
        deep = null;
        collect(held);
        assertNull(held.get());
    }

    private static Runnable listener(Object stack, int[] told) {
        return () -> {
            if (stack != null) told[0]++;
        };
    }

    @Test
    void anInsertedTagTellsWhereItWasPutLast() {
        NBTTagCompound mine = new NBTTagCompound();
        NBTTagCompound before = new NBTTagCompound();
        mine.setTag("g", before);
        NBTTagCompound a = new NBTTagCompound(), b = new NBTTagCompound(), top = new NBTTagCompound();
        int[] atA = {0}, atB = {0}, atTop = {0};
        a.mcc$setChangeListener(() -> atA[0]++);
        b.mcc$setChangeListener(() -> atB[0]++);
        a.setTag("mine", mine);
        atA[0] = 0;
        before.setInteger("x", 1);
        assertEquals(1, atA[0], "handed out before the insert");
        NBTTagCompound after = new NBTTagCompound();
        mine.setTag("h", after);
        atA[0] = 0;
        after.setInteger("x", 1);
        assertEquals(1, atA[0]);
        b.setTag("mine", mine);
        atA[0] = 0;
        atB[0] = 0;
        before.setInteger("x", 2);
        after.setInteger("x", 2);
        mine.setInteger("x", 2);
        assertEquals(0, atA[0]);
        assertEquals(3, atB[0]);
        top.setTag("b", b);
        top.mcc$setChangeListener(() -> atTop[0]++);
        before.setInteger("x", 3);
        assertEquals(1, atTop[0], "the tag above was itself put somewhere later");
    }

    @Test
    void aListTellsItsOwner() {
        NBTTagList list = new NBTTagList();
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("l", list);
        int[] told = {0};
        root.mcc$setChangeListener(() -> told[0]++);
        NBTTagCompound appended = new NBTTagCompound(), set = new NBTTagCompound();
        list.appendTag(appended);
        list.appendTag(new NBTTagCompound());
        list.set(1, set);
        told[0] = 0;
        appended.setInteger("x", 1);
        set.setInteger("x", 1);
        list.getCompoundTagAt(0).setInteger("x", 2);
        assertEquals(3, told[0]);
    }

    @Test
    void twoThreadsTakingTagsAtOnceAreBothHeard() throws InterruptedException {
        for (int round = 0; round < 500; round++) {
            ListTag entries = new ListTag();
            entries.add(new CompoundTag());
            entries.add(new CompoundTag());
            NBTTagList list = new NBTTagList(entries);
            NBTTagCompound[] views = new NBTTagCompound[2];
            CountDownLatch go = new CountDownLatch(1);
            Thread other = new Thread(() -> {
                try {
                    go.await();
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
                views[1] = list.getCompoundTagAt(1);
            });
            other.start();
            go.countDown();
            views[0] = list.getCompoundTagAt(0);
            other.join();
            int[] told = {0};
            list.mcc$setChangeListener(() -> told[0]++);
            views[0].setInteger("x", 1);
            views[1].setInteger("x", 1);
            assertEquals(2, told[0]);
        }
    }
}
