package org.kylepitcock.legacyconnector.v1_18_2.world;

import com.mojang.datafixers.util.Either;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderOwner;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * An entry of Forge's live feature list as older code reads it: 1.18.2 code gets a {@code Holder<PlacedFeature>} (this one, answering for the
 * biome's holder), 1.16 and 1.17 code a {@code Supplier<ConfiguredFeature>} ({@code getFeatures(step).removeIf(s -> s.get() == Features.X)}): its
 * {@link #get()} is the placed feature's configured feature, which is what 1.16's {@code Features} constants are here.
 */
public final class FeatureEntry1182 implements Holder<PlacedFeature>, Supplier<Object> {
    final Holder<PlacedFeature> delegate;

    FeatureEntry1182(Holder<PlacedFeature> delegate) {
        this.delegate = delegate;
    }

    /** The biome's own holder behind an entry (or the object itself). */
    @SuppressWarnings("unchecked")
    static Object unwrap(Object o) {
        return o instanceof FeatureEntry1182 e ? e.delegate : o;
    }

    /** 1.16/1.17: the configured feature (null if unbound). */
    @Override
    public Object get() {
        if (!delegate.isBound()) return null;
        PlacedFeature placed = delegate.value();
        return placed == null || !placed.feature().isBound() ? null : placed.feature().value();
    }

    @Override
    public PlacedFeature value() {
        return delegate.value();
    }

    @Override
    public boolean isBound() {
        return delegate.isBound();
    }

    @Override
    public boolean is(ResourceLocation id) {
        return delegate.is(id);
    }

    @Override
    public boolean is(ResourceKey<PlacedFeature> key) {
        return delegate.is(key);
    }

    @Override
    public boolean is(Predicate<ResourceKey<PlacedFeature>> predicate) {
        return delegate.is(predicate);
    }

    @Override
    public boolean is(TagKey<PlacedFeature> tag) {
        return delegate.is(tag);
    }

    @Override
    public boolean is(Holder<PlacedFeature> other) {
        return delegate.is(other instanceof FeatureEntry1182 e ? e.delegate : other);
    }

    @Override
    public Stream<TagKey<PlacedFeature>> tags() {
        return delegate.tags();
    }

    @Override
    public Either<ResourceKey<PlacedFeature>, PlacedFeature> unwrap() {
        return delegate.unwrap();
    }

    @Override
    public Optional<ResourceKey<PlacedFeature>> unwrapKey() {
        return delegate.unwrapKey();
    }

    @Override
    public Kind kind() {
        return delegate.kind();
    }

    @Override
    public boolean canSerializeIn(HolderOwner<PlacedFeature> owner) {
        return delegate.canSerializeIn(owner);
    }

    @Override
    public Holder<PlacedFeature> getDelegate() {
        return delegate.getDelegate();
    }

    @Override
    public HolderLookup.RegistryLookup<PlacedFeature> unwrapLookup() {
        return delegate.unwrapLookup();
    }

    @Override
    public boolean equals(Object o) {
        return o == this || delegate.equals(unwrap(o));
    }

    @Override
    public int hashCode() {
        return delegate.hashCode();
    }

    @Override
    public String toString() {
        return delegate.toString();
    }
}
