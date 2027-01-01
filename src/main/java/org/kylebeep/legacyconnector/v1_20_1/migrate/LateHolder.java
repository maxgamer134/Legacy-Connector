package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Either;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

/**
 * The registry holder of what a mod's plain supplier answers, looked up at the first use: a weapon tier or a school made in a static initialiser names its
 * attributes with {@code () -> X.get()} before they are registered, a flower names the effect of its stew while blocks are registered. Equal to the registry's own holder, so attribute maps find it. A supplier that answers
 * nothing (a school without a resistance: {@code LazyOptional.empty()}) makes a holder of no entry: it is in no map, has no key or tag, and its value is null.
 */
public final class LateHolder<T> implements Holder<T> {
    private final Registry<T> registry;
    private final Supplier<? extends T> supplier;
    private Holder<T> found;

    public LateHolder(Registry<T> registry, Supplier<? extends T> supplier) {
        this.registry = registry;
        this.supplier = supplier;
    }

    /** Null while the supplier answers nothing. */
    private Holder<T> holder() {
        Holder<T> h = found;
        if (h == null) {
            T value = supplier.get();
            if (value == null) return null;
            h = registry.wrapAsHolder(value);
            if (h.kind() == Kind.REFERENCE) found = h; // not registered yet: asked again at the next use
        }
        return h;
    }

    @Override
    public T value() {
        Holder<T> h = holder();
        return h == null ? null : h.value();
    }

    @Override
    public boolean isBound() {
        Holder<T> h = holder();
        return h != null && h.isBound();
    }

    @Override
    public boolean is(ResourceLocation id) {
        Holder<T> h = holder();
        return h != null && h.is(id);
    }

    @Override
    public boolean is(ResourceKey<T> key) {
        Holder<T> h = holder();
        return h != null && h.is(key);
    }

    @Override
    public boolean is(Predicate<ResourceKey<T>> test) {
        Holder<T> h = holder();
        return h != null && h.is(test);
    }

    @Override
    public boolean is(TagKey<T> tag) {
        Holder<T> h = holder();
        return h != null && h.is(tag);
    }

    @Override
    @Deprecated
    public boolean is(Holder<T> other) {
        Holder<T> h = holder();
        return h == null ? other == this : h.is(other);
    }

    @Override
    public Stream<TagKey<T>> tags() {
        Holder<T> h = holder();
        return h == null ? Stream.empty() : h.tags();
    }

    @Override
    public Either<ResourceKey<T>, T> unwrap() {
        Holder<T> h = holder();
        return h == null ? Either.right(null) : h.unwrap();
    }

    @Override
    public Optional<ResourceKey<T>> unwrapKey() {
        Holder<T> h = holder();
        return h == null ? Optional.empty() : h.unwrapKey();
    }

    @Override
    public Kind kind() {
        Holder<T> h = holder();
        return h == null ? Kind.DIRECT : h.kind();
    }

    @Override
    public boolean canSerializeIn(HolderOwner<T> owner) {
        Holder<T> h = holder();
        return h != null && h.canSerializeIn(owner);
    }

    @Override
    public Holder<T> getDelegate() {
        Holder<T> h = holder();
        return h == null ? this : h.getDelegate();
    }

    @Override
    public ResourceKey<T> getKey() {
        Holder<T> h = holder();
        return h == null ? null : h.getKey();
    }

    @Override
    public boolean equals(Object other) {
        if (other == this) return true;
        Holder<T> h = holder();
        return h != null && h.equals(other instanceof LateHolder<?> late ? late.holder() : other);
    }

    @Override
    public int hashCode() {
        Holder<T> h = holder();
        return h == null ? System.identityHashCode(this) : h.hashCode();
    }

    @Override
    public String toString() {
        return found == null ? "LateHolder[" + registry.key().location() + "]" : found.toString();
    }
}
