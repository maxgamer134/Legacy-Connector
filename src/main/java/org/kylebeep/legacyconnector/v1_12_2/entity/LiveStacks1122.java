package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * Legacy stacks standing for a modern slot (a hand, an equipment slot, a player inventory slot, an item entity's stack). 1.12.2
 * stacks are plain objects converted at the boundary, but mods change the stack they get from a slot in place
 * ({@code player.getHeldItem(hand).shrink(1)}, {@code entityItem.getItem().setCount(0)}).
 *
 * <p>The legacy stack is a live view of the modern one ({@code ItemStack.mcc$bind}) from the moment it is handed out, and stays the slot's stack
 * for as long as the slot holds that modern stack and somebody reads it, as in 1.12.2, where a slot kept one object. Its count and damage are the
 * modern stack's at once: the game may move the stack to another slot in the same tick, and what a block just took from it must not be there any
 * more. Its tag is written the next time the slot is read through the layer, when a bridge calls {@link #flushAll()} after handing control to
 * legacy code, and at the end of every tick.</p>
 *
 * <p>Reading such a slot again (a HUD handler, a render layer: hundreds of times per frame) converts, copies and compares nothing. The tag is
 * compared on a read only when something was written to it; a byte or int array a mod changes inside the tag is found by the full comparison at
 * the write-back.</p>
 *
 * <p>A stack that cannot be a view (it is the view of another stack already, or the slot holds another one than was put there) is remembered with
 * a snapshot of what it was. A change that only alters the count is applied to the modern stack in place then; other changes replace the slot's
 * stack with the converted legacy one. When vanilla changed the slot in the meantime, a count change is applied as a difference and anything else
 * is dropped.</p>
 */
public final class LiveStacks1122 {
    /** A modern slot. */
    public interface Slot {
        net.minecraft.world.item.ItemStack get();

        void set(net.minecraft.world.item.ItemStack stack);

        /** Legacy code changed the slot's stack in place (seen at the write-back). */
        default void changed() {}
    }

    /** An entity's equipment slot, read and written on the entity itself: a legacy override of the accessors is what calls this. */
    public record Equipment(LivingEntity entity, EquipmentSlot slot) implements Slot {
        @Override
        public net.minecraft.world.item.ItemStack get() {
            if (!(entity instanceof MobHost1122 host)) return entity.getItemBySlot(slot);
            boolean was = host.mcc$ownSlots(true);
            try {
                return entity.getItemBySlot(slot);
            } finally {
                host.mcc$ownSlots(was);
            }
        }

        @Override
        public void set(net.minecraft.world.item.ItemStack stack) {
            if (!(entity instanceof MobHost1122 host)) {
                entity.setItemSlot(slot, stack);
                return;
            }
            boolean was = host.mcc$ownSlots(true);
            try {
                entity.setItemSlot(slot, stack);
            } finally {
                host.mcc$ownSlots(was);
            }
        }
    }

    /** A slot of a player's inventory. */
    public record InventorySlot(Inventory inventory, int index) implements Slot {
        private static final String[] KEYS = new String[41];

        static {
            for (int i = 0; i < KEYS.length; i++) KEYS[i] = "inv:" + i;
        }

        /** The key the slot has in {@link LiveStacks1122}. */
        public static Object key(int index) {
            return index >= 0 && index < KEYS.length ? KEYS[index] : "inv:" + index;
        }

        @Override
        public net.minecraft.world.item.ItemStack get() {
            return inventory.getItem(index);
        }

        @Override
        public void set(net.minecraft.world.item.ItemStack stack) {
            inventory.setItem(index, stack);
        }
    }

    /** What the class did, for the tests: legacy stacks made, snapshots copied, stacks compared in full, slots searched for another key. */
    static final class Work {
        long made, snapshots, compared, searched;
    }

    static final Work WORK = new Work();

    private static final class Entry {
        final Slot slot;
        final ItemStack legacy;
        net.minecraft.world.item.ItemStack modern;
        /** The owner's slots it is remembered in. */
        Map<Object, Entry> home;
        /** Handed out since the last write-back. */
        boolean handed;
        /** The tick of the side it was last handed out in. */
        int used;

        // while the legacy stack is a detached copy
        net.minecraft.world.item.ItemStack modernSnapshot;
        legacyconnector.v1_12_2.net.minecraft.item.Item item;
        int count;
        int meta;
        net.minecraft.nbt.CompoundTag tag;
        NBTTagCompound tagObject;
        int tagWrites;

        // once it is a live view of the modern stack
        boolean bound;
        net.minecraft.world.item.Item modernItem;
        DataComponentPatch seen;
        /** What the slot was last told about. */
        DataComponentPatch toldPatch;
        int toldCount;

        Entry(Slot slot, ItemStack legacy, net.minecraft.world.item.ItemStack modern) {
            this.slot = slot;
            this.legacy = legacy;
            snapshot(modern);
            toldPatch = modern.getComponentsPatch();
            toldCount = modern.getCount();
        }

        /** Whether the legacy stack is a view of the modern stack it was handed out for: its count and damage are in there already. */
        boolean isBound() {
            if (legacy.mcc$backing() != modern) return false;
            if (!bound) {
                bound = true;
                modernItem = null; // looked at on the next read
                modernSnapshot = null;
                tag = null;
                tagObject = null;
            }
            return true;
        }

        void snapshot(net.minecraft.world.item.ItemStack now) {
            modern = now;
            item = legacy.isEmpty() ? null : legacy.getItem();
            if (isBound()) return;
            WORK.snapshots++;
            modernSnapshot = now.copy();
            count = legacy.getCount();
            meta = legacy.mcc$rawDamage();
            NBTTagCompound t = legacy.getTagCompound();
            tag = t == null ? null : t.mcc$modern().copy();
            sawTag(t);
        }

        private void sawTag(NBTTagCompound t) {
            tagObject = t;
            tagWrites = t == null ? 0 : t.mcc$writes();
        }

        /** Whether the slot's stack is what the legacy stack was made from. Its capability providers are the legacy stack's too: what they hold is no other's change. */
        boolean untouched(net.minecraft.world.item.ItemStack now) {
            return now == modern && modernSnapshot != null && org.kylebeep.legacyconnector.core.LegacyStackData.sameButCaps(now, modernSnapshot);
        }

        boolean legacyChanged(boolean exact) {
            Object nowItem = legacy.isEmpty() ? null : legacy.getItem();
            if (nowItem != item || legacy.mcc$rawDamage() != meta) return true;
            if (legacy.getCount() != count && !(legacy.isEmpty() && item == null)) return true;
            return tagChanged(exact);
        }

        boolean tagChanged(boolean exact) {
            NBTTagCompound t = legacy.getTagCompound();
            if (!exact && t == tagObject && (t == null || t.mcc$writes() == tagWrites)) return false;
            net.minecraft.nbt.CompoundTag now = t == null ? null : t.mcc$modern();
            if (now == null || now.isEmpty()) {
                if (tag != null && !tag.isEmpty()) return true;
            } else {
                WORK.compared++;
                int writes = t.mcc$writes();
                if (!now.equals(tag)) return true;
                tagObject = t;
                tagWrites = writes;
                return false;
            }
            sawTag(t);
            return false;
        }

        boolean onlyCountChanged() {
            Object nowItem = legacy.isEmpty() ? null : legacy.getItem();
            return (nowItem == item || legacy.getCount() <= 0) && legacy.mcc$rawDamage() == meta && !tagChanged(true);
        }

        /** Whether the legacy stack is the live view of what the slot holds now; its written tag is in the modern stack then. */
        boolean live(net.minecraft.world.item.ItemStack now) {
            if (now != modern || !isBound() || now.isEmpty()) return false;
            boolean same = now.getItem() == modernItem && legacy.getItem() == item && now.getComponentsPatch().equals(seen);
            legacy.mcc$commitWrites();
            if (same) {
                seen = now.getComponentsPatch(); // what the tag just wrote changed no metadata
                return true;
            }
            // its components changed: count, damage and tag are read from the modern stack, any other metadata is not
            WORK.made++;
            ItemStack fresh = Stacks1122.fromModern(now);
            if (fresh.isEmpty() || fresh.getItem() != legacy.getItem()) return false;
            if (fresh.getItemDamage() != legacy.getItemDamage()) legacy.setItemDamage(fresh.getItemDamage());
            item = legacy.getItem();
            modernItem = now.getItem();
            seen = now.getComponentsPatch();
            return true;
        }
    }

    /**
     * The stacks of one side. The integrated server and the client run on two threads, and each has its own lock: the render thread used to wait
     * while the server thread wrote the stacks of its mobs back. A lock is still needed, because legacy client code also reads server entities.
     */
    private static final class Side {
        final ReentrantLock lock = new ReentrantLock();
        /** Owner (identity) -> slot key -> entry; one entry can have several keys (the main hand is also an inventory slot). */
        final Map<Object, Map<Object, Entry>> owners = new IdentityHashMap<>();
        /** Handed out since the last write-back. */
        ArrayList<Entry> handed = new ArrayList<>();
        int tick;

        /** Takes the lock. False when this thread holds the other side's lock and this one is taken: waiting could last forever then. */
        boolean enter() {
            if (lock.tryLock()) return true;
            if ((this == CLIENT ? SERVER : CLIENT).lock.isHeldByCurrentThread()) return false;
            lock.lock();
            return true;
        }

        ItemStack hand(Entry e) {
            e.used = tick;
            if (!e.handed) {
                e.handed = true;
                handed.add(e);
            }
            return e.legacy;
        }

        void track(Object owner, Object key, Entry e) {
            e.home = owners.computeIfAbsent(owner, o -> new HashMap<>());
            e.home.put(key, e);
            hand(e);
        }
    }

    private static final Side SERVER = new Side();
    private static final Side CLIENT = new Side();
    /** A stack nobody read for this many level ticks is forgotten, and how often is looked. */
    private static final int KEEP = 40;

    private static Side side(Object owner) {
        return owner instanceof Entity e && e.level().isClientSide() ? CLIENT : SERVER;
    }

    private LiveStacks1122() {}

    /** The legacy stack for a modern slot, writing back the changes of the stack handed out for it before. */
    public static ItemStack view(Object owner, Object key, Slot slot) {
        Side side = side(owner);
        if (!side.enter()) return Stacks1122.view(slot.get());
        try {
            Map<Object, Entry> slots = side.owners.get(owner);
            Entry e = slots == null ? null : slots.get(key);
            var current = slot.get();
            if (e != null) {
                if (e.live(current)) return side.hand(e);
                flush(e, false);
                current = slot.get(); // flushing a tag change or consumption can replace the slot's stack
                if (e.untouched(current)) return side.hand(e);
                if (current == e.modern && !e.isBound() && !e.bound && refresh(e, current)) return side.hand(e);
            }
            // the same modern stack reached through another key (the main hand is also inventory slot N, the off hand slot 40, armor 36-39) is the
            // same legacy object: 1.12 mods compare the stacks they iterate with the one they were handed (`if (other == stack) continue;`)
            if (slots != null && !current.isEmpty()) {
                Entry other = holding(slots, e, current);
                if (other != null) {
                    if (!other.live(current)) {
                        flush(other, false);
                        current = slot.get();
                    }
                    if (other.isBound() ? other.live(current) : other.untouched(current)) {
                        slots.put(key, other);
                        return side.hand(other);
                    }
                }
            }
            if (!current.isEmpty()) WORK.made++;
            ItemStack legacy = Stacks1122.fromModern(current);
            if (legacy == ItemStack.EMPTY) {
                // the shared empty stack is never changed in place; an empty slot needs no tracking
                if (e != null) slots.remove(key);
                return legacy;
            }
            side.track(owner, key, live(slot, legacy, current));
            return legacy;
        } finally {
            side.lock.unlock();
        }
    }

    /**
     * A stack handed out for a slot of this owner, as a live view from now on: what the game's part of an old method does to it (a hoe's wear, a block
     * item's count) is seen at once by the mod that took the same stack before it called that method, as with 1.12.2's one object.
     */
    public static ItemStack live(Object owner, ItemStack stack) {
        if (stack.isEmpty() || stack.mcc$backing() != null) return stack;
        Side side = side(owner);
        if (!side.enter()) return stack;
        try {
            Map<Object, Entry> slots = side.owners.get(owner);
            if (slots == null) return stack;
            for (Entry e : slots.values()) {
                if (e.legacy != stack) continue;
                flush(e, true);
                keepLive(e);
                break;
            }
            return stack;
        } finally {
            side.lock.unlock();
        }
    }

    /** A slot's stack that is handed out or was put there: the view of the modern stack the slot holds from the start, where it can be one. */
    private static Entry live(Slot slot, ItemStack legacy, net.minecraft.world.item.ItemStack modern) {
        boolean can = canBeView(legacy, modern);
        if (can) Stacks1122.bind(legacy, modern);
        Entry e = new Entry(slot, legacy, modern);
        if (can) seen(e, modern);
        return e;
    }

    private static boolean canBeView(ItemStack legacy, net.minecraft.world.item.ItemStack modern) {
        return !modern.isEmpty() && legacy != ItemStack.EMPTY && legacy.mcc$backing() == null && !legacy.isEmpty();
    }

    private static void seen(Entry e, net.minecraft.world.item.ItemStack now) {
        e.modernItem = now.getItem();
        e.seen = now.getComponentsPatch();
    }

    private static Entry holding(Map<Object, Entry> slots, Entry not, net.minecraft.world.item.ItemStack modern) {
        WORK.searched++;
        for (Entry o : slots.values()) if (o != not && o.modern == modern) return o;
        return null;
    }

    /**
     * The same modern stack changed in place: the stack handed out before takes its new count, damage and tag, so it stays the slot's stack
     * (Techguns tells the offhand gun from the main hand one by getHeldItemOffhand() == stack: a fresh object each time the gun's tag changed
     * moved its ammo display from one side of the screen to the other).
     */
    private static boolean refresh(Entry e, net.minecraft.world.item.ItemStack now) {
        if (now.isEmpty()) return false;
        WORK.made++;
        ItemStack fresh = Stacks1122.fromModern(now);
        if (fresh.isEmpty() || fresh.getItem() != e.legacy.getItem()) return false;
        e.legacy.setCount(fresh.getCount());
        e.legacy.setItemDamage(fresh.getItemDamage());
        e.legacy.setTagCompound(fresh.getTagCompound());
        e.legacy.mcc$modernExtra = fresh.mcc$modernExtra;
        e.snapshot(now);
        return true;
    }

    /** Puts a legacy stack into a modern slot and keeps it bound, so later changes to the same object reach the slot too. */
    public static void put(Object owner, Object key, Slot slot, ItemStack stack) {
        boolean empty = stack == null || stack == ItemStack.EMPTY || stack.isEmpty();
        var backing = empty ? null : stack.mcc$backing();
        // the slot's own stack put back into it (player.setHeldItem(hand, stack) after changing it) stays that stack
        var modern = backing != null && slot.get() == backing ? Stacks1122.toModernLive(stack) : Stacks1122.toModern(stack);
        Side side = side(owner);
        if (!side.enter()) {
            slot.set(modern);
            if (!empty) follow(stack, slot.get());
            return;
        }
        try {
            slot.set(modern);
            if (empty) {
                Map<Object, Entry> slots = side.owners.get(owner);
                if (slots != null) slots.remove(key);
                return;
            }
            var now = slot.get();
            follow(stack, now); // what the game does to the slot's stack shows on the one the mod holds
            side.track(owner, key, live(slot, stack, now));
            stack.mcc$shareCaps(now);
        } finally {
            side.lock.unlock();
        }
    }

    /**
     * The slot holds {@code modern} for a while, and {@code stack}, a view of it, is the object the slot answers meanwhile. A stack of its own made on
     * reading would be written back as another modern stack, and nobody could tell any more that the slot still holds the one lent to it.
     *
     * @return ends it: the stack that stood for the slot before is the slot's again, should the slot get that one back
     */
    public static Runnable lend(Object owner, Object key, Slot slot, ItemStack stack, net.minecraft.world.item.ItemStack modern) {
        Side side = side(owner);
        if (modern.isEmpty() || stack.mcc$backing() != modern || !side.enter()) return () -> {};
        try {
            Map<Object, Entry> slots = side.owners.get(owner);
            Entry before = slots == null ? null : slots.get(key);
            Entry lent = new Entry(slot, stack, modern);
            side.track(owner, key, lent);
            stack.mcc$shareCaps(modern);
            return () -> {
                if (!side.enter()) return;
                try {
                    lent.home.values().removeIf(e -> e == lent);
                    if (before != null && before.isBound()) side.track(owner, key, before);
                } finally {
                    side.lock.unlock();
                }
            };
        } finally {
            side.lock.unlock();
        }
    }

    /** A stack that was the view of another modern stack is the view of the one in the slot it was put into. */
    private static void follow(ItemStack stack, net.minecraft.world.item.ItemStack now) {
        if (now.isEmpty() || stack.mcc$backing() == now) return;
        Stacks1122.bind(stack, now);
    }

    /** Forgets the stack handed out for a slot (after the slot was set by other means). */
    public static void forget(Object owner, Object key) {
        Side side = side(owner);
        if (!side.enter()) return;
        try {
            Map<Object, Entry> slots = side.owners.get(owner);
            if (slots != null) slots.remove(key);
        } finally {
            side.lock.unlock();
        }
    }

    /** @param exact compares the tag even when nothing was seen written to it */
    private static void flush(Entry e, boolean exact) {
        if (e.isBound()) {
            if (exact) e.legacy.mcc$commit();
            else e.legacy.mcc$commitWrites();
            return;
        }
        // it is the view of another stack now (put into another slot): its changes are that stack's
        if (e.bound) return;
        if (!e.legacyChanged(exact)) return;
        var current = e.slot.get();
        if (e.legacy.mcc$backing() == current && !current.isEmpty() && e.legacy.getItem() == e.item) {
            // live meanwhile (its capabilities were asked for): the count and damage are written already
            e.legacy.mcc$commit();
            e.snapshot(current);
            return;
        }
        boolean untouched = e.untouched(current);
        try {
            if (e.onlyCountChanged() && !current.isEmpty()) {
                int target = Math.max(0, e.legacy.getCount());
                int now = untouched ? target : current.getCount() + (target - e.count);
                if (now <= 0) e.slot.set(net.minecraft.world.item.ItemStack.EMPTY);
                else current.setCount(now); // also above a full stack: 1.12.2 kept what a click or a mod put there (the saved form takes it too)
                // both changed it: the legacy stack shows the sum as well, not only its own part
                var backing = e.legacy.mcc$backing();
                if (now > 0 && !untouched && (backing == null || backing == current) && refresh(e, current)) return;
            } else if (untouched) {
                var replacement = Stacks1122.toModern(e.legacy);
                e.slot.set(replacement);
                // Forge kept one ItemStack object (and its capability data) while a mod changed its tag in place; the replacement stack
                // takes over the capability providers of the one it replaces (a mob's weapon forgot that it was held after every tick)
                legacyconnector.v1_12_2.net.minecraft.item.ItemStack.mcc$moveCaps(current, replacement);
                e.legacy.mcc$shareCaps(replacement);
                if (e.legacy.mcc$backing() != null && !replacement.isEmpty()) e.legacy.mcc$bind(replacement);
            }
        } catch (RuntimeException | LinkageError ex) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Stacks").debug("Writing a legacy stack back failed: {}", ex.toString());
        }
        e.snapshot(e.slot.get());
    }

    /**
     * Writes every stack handed out on the calling side since the last time back to its slot (after legacy code ran). Only that side: the server
     * thread forgetting the client's stacks while the render thread compared two of them made drawn bows flicker to their standby model.
     */
    public static void flushAll() {
        flushAll(net.neoforged.fml.util.thread.EffectiveSide.get().isClient() ? CLIENT : SERVER);
    }

    private static void flushAll(Side side) {
        if (!side.enter()) return;
        try {
            if (side.handed.isEmpty()) return;
            var all = side.handed;
            side.handed = new ArrayList<>();
            for (Entry e : all) {
                e.handed = false;
                try {
                    boolean remembered = e.home.containsValue(e);
                    // the slot got another stack since: what a detached copy says is nobody's any more
                    if (remembered || e.isBound()) flush(e, true);
                    if (!remembered) continue;
                    if (keepLive(e)) tell(e);
                    else e.home.values().removeIf(v -> v == e);
                } catch (RuntimeException | LinkageError ex) {
                    e.home.values().removeIf(v -> v == e);
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Stacks").debug("Writing a legacy stack back failed: {}", ex.toString());
                }
            }
        } finally {
            side.lock.unlock();
        }
    }

    private static void tell(Entry e) {
        var patch = e.modern.getComponentsPatch();
        int count = e.modern.getCount();
        if (count == e.toldCount && patch.equals(e.toldPatch)) return;
        e.toldCount = count;
        e.toldPatch = patch;
        e.slot.changed();
    }

    /**
     * A stack written back is a live view of the modern stack its slot still holds, also one that was a copy until now. Legacy code may hold it for long (a container made when
     * its GUI opened keeps {@code player.getHeldItemMainhand()} and writes its contents into that stack's tag on every later click, as 1.12's
     * slot held that very object): later changes to it reach that stack ({@link Stacks1122#flushViews()}) instead of a detached copy.
     *
     * @return whether it is one, and can stay the slot's stack
     */
    private static boolean keepLive(Entry e) {
        if (e.isBound()) return !e.modern.isEmpty();
        var now = e.slot.get();
        if (now != e.modern || !canBeView(e.legacy, now)) return false;
        Stacks1122.bind(e.legacy, now);
        if (!e.isBound()) return false;
        seen(e, now);
        return true;
    }

    /** The end of a level's tick: writes back, and forgets what nobody reads any more. */
    private static void endTick(Side side) {
        flushAll(side);
        if (!side.enter()) return;
        try {
            if (++side.tick % KEEP != 0) return;
            forget(side, (owner, e) -> side.tick - e.used >= KEEP || owner instanceof Entity en && en.isRemoved());
        } finally {
            side.lock.unlock();
        }
    }

    private static void forget(Side side, java.util.function.BiPredicate<Object, Entry> which) {
        for (var it = side.owners.entrySet().iterator(); it.hasNext(); ) {
            var owner = it.next();
            owner.getValue().values().removeIf(e -> which.test(owner.getKey(), e));
            if (owner.getValue().isEmpty()) it.remove();
        }
    }

    /** A level that is closed: its entities are not held on to. */
    private static void close(net.minecraft.world.level.LevelAccessor level) {
        Side side = level.isClientSide() ? CLIENT : SERVER;
        flushAll(side);
        if (!side.enter()) return;
        try {
            forget(side, (owner, e) -> owner instanceof Entity en && en.level() == level);
        } finally {
            side.lock.unlock();
        }
    }

    /** How many slots of an owner are remembered, for the tests. */
    static int remembered(Object owner) {
        var slots = side(owner).owners.get(owner);
        return slots == null ? 0 : slots.size();
    }

    /** What a level tick's end does on the server side, for the tests. */
    static void endServerTick() {
        endTick(SERVER);
    }

    private static void release(Side side) {
        side.lock.lock();
        try {
            side.handed.clear();
            side.owners.clear();
            side.tick = 0;
        } finally {
            side.lock.unlock();
        }
    }

    /** Flushes each side at the end of each of its level ticks. */
    public static void register(net.neoforged.bus.api.IEventBus game) {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> release(SERVER));
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> release(CLIENT));
        game.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> {
            endTick(e.getLevel().isClientSide() ? CLIENT : SERVER);
            Stacks1122.flushTick();
        });
        game.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> close(e.getLevel()));
    }
}
