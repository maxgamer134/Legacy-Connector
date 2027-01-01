package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 1.7.10's {@code EntityPlayerMP.destroyedItemsNetCache}: a list of entity ids that the player's next update sent to the client and emptied. The modern
 * player's update does not know it, so the first id added asks for the sending after this tick.
 */
public final class ForgottenEntities1710 extends AbstractList<Object> {
    private final List<Object> ids = new ArrayList<>();
    private final Predicate<Runnable> later;
    private final Consumer<int[]> send;
    private boolean asked;

    /** @param later runs a task after this tick; false when it cannot (the player has no connection yet), then the ids wait for the next one added */
    public ForgottenEntities1710(Predicate<Runnable> later, Consumer<int[]> send) {
        this.later = later;
        this.send = send;
    }

    private void flush() {
        int[] out;
        synchronized (this) {
            asked = false;
            out = ids.stream().filter(Integer.class::isInstance).mapToInt(id -> (Integer) id).toArray();
            ids.clear();
        }
        if (out.length > 0) send.accept(out);
    }

    @Override
    public synchronized void add(int index, Object id) {
        ids.add(index, id);
        if (!asked) asked = later.test(this::flush);
    }

    @Override
    public synchronized Object set(int index, Object id) {
        return ids.set(index, id);
    }

    @Override
    public synchronized Object remove(int index) {
        return ids.remove(index);
    }

    @Override
    public synchronized Object get(int index) {
        return ids.get(index);
    }

    @Override
    public synchronized int size() {
        return ids.size();
    }
}
