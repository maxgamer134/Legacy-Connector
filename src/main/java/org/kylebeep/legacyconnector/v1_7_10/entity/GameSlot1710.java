package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.Objects;
import legacyconnector.v1_7_10.net.minecraft.entity.DataWatcher;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;

/**
 * A data watcher slot 1.7.10's own class of an entity registered, on the view of one of the game's entities: the value is what the game's entity says now, and
 * a write reaches it ({@link GameSlots1710}). What the game's entity cannot hold (a bit 1.7.10 never used, a skeleton type of a mod's) is kept here beside it,
 * as the old watcher kept any value, and goes to the clients with the values mods add.
 */
public final class GameSlot1710 extends DataWatcher.WatchableObject {
    private final Entity view;
    private final GameSlots1710.Row row;
    /** What was written last and the game's entity does not say. */
    private Object kept;
    private boolean keeps;
    /** What the game's entity said then: as soon as it says something else, its own value counts. */
    private Object look;
    private boolean told;

    public GameSlot1710(Entity view, GameSlots1710.Row row) {
        super(row.type(), row.id(), row.start());
        this.view = view;
        this.row = row;
    }

    private boolean held() {
        return view.mcc$entity != null && row.holds().test(view.mcc$entity);
    }

    private Object now() {
        return row.read().of(view, view.mcc$entity);
    }

    @Override
    public Object getObject() {
        if (!held()) return keeps ? kept : row.start();
        Object now = now();
        if (!keeps) return now;
        if (row.known() != 0) return GameSlots1710.number(row.type(), number(kept) & ~row.known() | number(now) & row.known());
        return Objects.equals(now, look) ? kept : now;
    }

    /** Whether the slot takes such a value; the old game's packet failed on any other. */
    public boolean takes(Object value) {
        return switch (row.type()) {
            case 4 -> value instanceof String;
            case 5 -> value == null || value instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
            default -> value instanceof Number;
        };
    }

    @Override
    public void setObject(Object value) {
        if (!takes(value)) return;
        if (value instanceof Number n) value = GameSlots1710.number(row.type(), row.type() == 3 ? (Number) n.floatValue() : (Number) n.intValue());
        if (held() && !says(value)) row.write().of(view, view.mcc$entity, value);
        if (!held()) { // also a mob that became one of another kind by this write
            keep(value, null);
            return;
        }
        if (row.known() != 0) {
            if ((number(value) & ~row.known()) != 0) keep(value, null);
            else keeps = false;
        } else if (row.type() != 5) {
            Object now = now();
            if (now.equals(value) || row.fleeting()) keeps = false;
            else keep(value, now);
        }
    }

    /**
     * Whether the game's entity says this already: 1.7.10's updateObject left a slot alone that had the value. What a number stands for can be more than the
     * number tells (a villager without work reads as a farmer), so writing back what was read must not reach the entity.
     */
    private boolean says(Object value) {
        if (row.type() == 5) return false; // stacks are the same object or not: the rows compare them
        return row.known() != 0 ? ((number(value) ^ number(now())) & row.known()) == 0 : now().equals(value);
    }

    private void keep(Object value, Object now) {
        kept = value;
        look = now;
        keeps = told = true;
    }

    /** Whether the slot says something the game's entity does not. */
    public boolean keeps() {
        return keeps;
    }

    /** Whether it ever did, so that taking it back reaches the clients too. */
    public boolean told() {
        return told;
    }

    /** What the game's entity said when the kept value was written; null when that does not matter. */
    public Object look() {
        return keeps ? look : null;
    }

    /** Client: what the server keeps here. The game's entity gets its own value from the server the usual way, sooner or later than this. */
    public void receive(Object value, Object look) {
        if (!takes(value)) return;
        if (!held()) keep(value, null);
        else if (row.known() != 0 ? (number(value) & ~row.known()) != 0 : look != null) keep(value, look);
        else keeps = false;
    }

    private static int number(Object value) {
        return ((Number) value).intValue();
    }
}
