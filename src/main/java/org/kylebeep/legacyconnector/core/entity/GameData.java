package org.kylebeep.legacyconnector.core.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * One synced value of the game's own entity class ({@code Creeper.DATA_IS_POWERED}), by the name of its key. The keys are private; what old mods write in a
 * mob's data is that very value, without what the mob's own setters do beside it.
 */
public final class GameData<T> {
    private final Class<? extends Entity> owner;
    private final String name;
    private volatile EntityDataAccessor<T> key;

    public GameData(Class<? extends Entity> owner, String name) {
        this.owner = owner;
        this.name = name;
    }

    /** Looked up when an entity of the class is first asked, which has loaded the class by then. */
    @SuppressWarnings("unchecked")
    public EntityDataAccessor<T> key() {
        EntityDataAccessor<T> found = key;
        if (found != null) return found;
        var field = Declared.openField(owner, name);
        try {
            if (field != null) found = (EntityDataAccessor<T>) field.get(null);
        } catch (IllegalAccessException e) {
            // made accessible above
        }
        if (found == null) throw new IllegalStateException("The game's " + owner.getName() + " has no " + name);
        return key = found;
    }

    public T get(Entity entity) {
        return entity.getEntityData().get(key());
    }

    public void set(Entity entity, T value) {
        entity.getEntityData().set(key(), value);
    }

    /** Sends the value again although it is the same object (a stack changed in place). */
    public void resend(Entity entity) {
        entity.getEntityData().set(key(), get(entity), true);
    }
}
