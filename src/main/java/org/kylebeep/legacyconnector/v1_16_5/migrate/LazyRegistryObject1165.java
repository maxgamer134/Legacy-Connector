package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Registries1182;

/**
 * Forge 36's {@code RegistryObject.of(name, () -> EntryClass.class)}: Forge asked the supplier only when the object was resolved, not when the call
 * was made (mods build these in static fields, before the class or registry the supplier answers exists). The holder starts under a provisional
 * registry key; the first time it is asked for its registry (on every bind attempt until then) it asks the supplier once and moves into the registry of
 * that entry class ({@link Registries1182#place}, which also lets it wait for a registry not named yet). A supplier that throws leaves it unbound and
 * is asked again on the next attempt; once it has answered, its answer is kept.
 */
public final class LazyRegistryObject1165<R, T extends R> extends DeferredHolder<R, T> {
    private final Supplier<?> type;
    private volatile boolean placed;

    @SuppressWarnings({"unchecked", "rawtypes"})
    LazyRegistryObject1165(Identifier name, Supplier<?> type) {
        super((ResourceKey) ResourceKey.create(ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("legacyconnector", "lazy")), name));
        this.type = type;
    }

    /** True once the supplier answered and the holder took the registry of that class (or waits for it). */
    public boolean isPlaced() {
        return placed;
    }

    /**
     * Forge 36's {@code RegistryObject.equals}: the same name is the same object. Mods key maps by these objects and look up with another one
     * (touhoulittlemaid binds its baubles under the DeferredRegister's objects and looks them up with {@code RegistryObject.of(item.getRegistryName(),
     * item::getRegistryType)}). The holder is placed first (its supplier asked, as a Forge lookup would have resolved it), so it carries the entry's
     * real key and compares and hashes like the register's holder of that entry; one that cannot be placed yet keeps its provisional key.
     */
    @Override
    public boolean equals(Object o) {
        getRegistry();
        if (o instanceof LazyRegistryObject1165<?, ?> other) other.getRegistry();
        return super.equals(o);
    }

    @Override
    public int hashCode() {
        getRegistry();
        return super.hashCode();
    }

    @Override
    protected Registry<R> getRegistry() {
        if (type == null) return null; // DeferredHolder's constructor binds before this class's fields are set
        if (!placed) {
            synchronized (this) {
                if (!placed) {
                    Object answer;
                    try {
                        answer = type.get();
                    } catch (RuntimeException | LinkageError e) {
                        return null; // not resolvable yet: asked again on the next bind
                    }
                    if (!(answer instanceof Class<?> c)) return null;
                    Registries1182.place(this, c);
                    placed = true;
                }
            }
        }
        return super.getRegistry();
    }
}
