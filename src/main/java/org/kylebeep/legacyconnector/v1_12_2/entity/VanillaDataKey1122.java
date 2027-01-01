package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.function.BiConsumer;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataParameter;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializer;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import org.kylebeep.legacyconnector.core.entity.GameData;

/**
 * A data key vanilla 1.12.2 declared on its own entity classes (EntityLivingBase.HEALTH, EntityItem.ITEM, ...). Its value lives in the
 * modern entity, so {@code dataManager.get/set} with it read and write the modern state instead of a legacy entry; the id is vanilla's,
 * so mod keys created after it never collide.
 */
public final class VanillaDataKey1122<T> extends DataParameter<T> {
    private final Class<? extends Entity> owner;
    private final Function<Entity, T> getter;
    private final BiConsumer<Entity, T> setter;
    private final T fallback;
    /** The modern class that holds the value; a mod's subclass hosted by another entity keeps it as an ordinary synced entry. */
    private final Class<?> modern;

    /** Whether {@link #getter} answers for one without an entity of the game too. */
    private boolean withoutEntity;
    /** Whether only the game's own entities hold it: a mod's entity keeps it in its data manager. */
    private boolean gamesOnly;
    /** The game's value a change made in place is sent with, null when there is none. */
    private GameData<?> data;

    private VanillaDataKey1122(int id, DataSerializer<T> serializer, Class<? extends Entity> owner, Class<?> modern, T fallback, Function<Entity, T> getter,
            BiConsumer<Entity, T> setter) {
        super(id, serializer);
        this.modern = modern;
        this.owner = owner;
        this.getter = getter;
        this.setter = setter;
        this.fallback = fallback;
    }

    @SuppressWarnings("unchecked")
    public static <E extends Entity, T> DataParameter<T> of(int id, DataSerializer<T> serializer, Class<E> owner, T fallback, Function<E, T> getter,
            BiConsumer<E, T> setter) {
        return of(id, serializer, owner, net.minecraft.world.entity.Entity.class, fallback, getter, setter);
    }

    /** One the legacy class answers itself while no entity of the game stands behind it. */
    public static <E extends Entity, T> DataParameter<T> always(int id, DataSerializer<T> serializer, Class<E> owner, T fallback, Function<E, T> getter,
            BiConsumer<E, T> setter) {
        var key = (VanillaDataKey1122<T>) of(id, serializer, owner, fallback, getter, setter);
        key.withoutEntity = true;
        return key;
    }

    /** A key whose value lives in modern entities of {@code modern} only. */
    @SuppressWarnings("unchecked")
    public static <E extends Entity, T> DataParameter<T> of(int id, DataSerializer<T> serializer, Class<E> owner, Class<?> modern, T fallback,
            Function<E, T> getter, BiConsumer<E, T> setter) {
        return new VanillaDataKey1122<>(id, serializer, owner, modern, fallback, (Function<Entity, T>) getter, (BiConsumer<Entity, T>) setter);
    }

    /** What the game's entity says in the key's terms. */
    public interface Read<E, M, T> {
        T of(E view, M modern);
    }

    public interface Write<E, M, T> {
        void of(E view, M modern, T value);
    }

    /**
     * The next key of one of the game's mobs, carts, ... ({@code EntityBlaze.ON_FIRE}): on a view of one, reading and writing it reaches the game's entity, as
     * it did when the two were one. A mod's own entity of the class keeps the value in its data manager, which its host sends.
     */
    @SuppressWarnings("unchecked")
    public static <E extends Entity, M extends net.minecraft.world.entity.Entity, T> DataParameter<T> game(Class<E> owner, DataSerializer<T> serializer,
            Class<M> modern, Read<E, M, T> read, Write<E, M, T> write) {
        var key = new VanillaDataKey1122<T>(EntityDataManager.createKey(owner, serializer).getId(), serializer, owner, modern, null,
                view -> read.of((E) view, (M) view.mcc$entity), (view, value) -> write.of((E) view, (M) view.mcc$entity, value));
        key.gamesOnly = true;
        return key;
    }

    /** The same for a value the game still keeps as it was, under the name {@code data} in its class {@code modern}. */
    public static <E extends Entity, T> DataParameter<T> same(Class<E> owner, DataSerializer<T> serializer, Class<? extends net.minecraft.world.entity.Entity> modern,
            String data) {
        var value = new GameData<T>(modern, data);
        var key = (VanillaDataKey1122<T>) game(owner, serializer, modern, (view, m) -> value.get(m), (view, m, v) -> value.set(m, v));
        key.data = value;
        return key;
    }

    /** The same for a stack; {@code data} is the game's value, sent again when a mod changed the stack in place. */
    public static <E extends Entity, M extends net.minecraft.world.entity.Entity> DataParameter<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> stack(
            Class<E> owner, Class<M> modern, String data, Function<M, net.minecraft.world.item.ItemStack> read,
            BiConsumer<M, net.minecraft.world.item.ItemStack> write) {
        var key = (VanillaDataKey1122<legacyconnector.v1_12_2.net.minecraft.item.ItemStack>) game(owner,
                legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.ITEM_STACK, modern,
                (view, m) -> org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(read.apply(m)),
                (view, m, stack) -> write.accept(m, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack)));
        if (data != null) key.data = new GameData<>(modern, data);
        return key;
    }

    /** Whether it is a key of one of the game's entities ({@link #game}). */
    public boolean games() {
        return gamesOnly;
    }

    /** Sends the value of the game's entity again. */
    public void resend(Entity entity) {
        if (data != null) data.resend(entity.mcc$entity);
    }

    /** Whether the entity's value comes from the modern state (an entity of the declaring class with a modern counterpart). */
    public boolean handles(Entity entity) {
        if (withoutEntity && entity != null && entity.mcc$entity == null) return owner.isInstance(entity);
        return entity != null && modern.isInstance(entity.mcc$entity) && owner.isInstance(entity) && !(gamesOnly && entity.mcc$entity instanceof Host1122);
    }

    public T read(Entity entity) {
        if (gamesOnly) return getter.apply(entity);
        try {
            T value = getter.apply(entity);
            return value != null ? value : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public void write(Entity entity, T value) {
        if (setter == null) return;
        try {
            setter.accept(entity, value);
        } catch (RuntimeException e) {
            // a value the modern entity cannot take
        }
    }
}
