package legacyconnector.v1_12_2.net.minecraftforge.common.property;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableTable;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;

/** A state container whose states also carry unlisted properties. */
public class ExtendedBlockState extends BlockStateContainer {
    private final ImmutableList<IUnlistedProperty<?>> unlistedProperties;

    public ExtendedBlockState(Block block, IProperty<?>[] properties, IUnlistedProperty<?>[] unlistedProperties) {
        super(block, properties, buildUnlistedMap(unlistedProperties));
        this.unlistedProperties = ImmutableList.copyOf(unlistedProperties);
    }

    public Collection<IUnlistedProperty<?>> getUnlistedProperties() {
        return unlistedProperties;
    }

    private static ImmutableMap<IUnlistedProperty<?>, Optional<?>> buildUnlistedMap(IUnlistedProperty<?>[] unlistedProperties) {
        ImmutableMap.Builder<IUnlistedProperty<?>, Optional<?>> map = ImmutableMap.builder();
        for (IUnlistedProperty<?> property : unlistedProperties) map.put(property, Optional.empty());
        return map.buildKeepingLast();
    }

    @Override
    protected StateImplementation createState(Block block, ImmutableMap<IProperty<?>, Comparable<?>> properties,
            ImmutableMap<IUnlistedProperty<?>, Optional<?>> unlistedProperties) {
        if (unlistedProperties == null || unlistedProperties.isEmpty()) return super.createState(block, properties, unlistedProperties);
        return new ExtendedStateImplementation(block, properties, unlistedProperties, null, null);
    }

    /** True only for the standard states, which nothing can change: not for a state class of a mod. */
    public static boolean mcc$isSafeToCache(IBlockState state) {
        return state instanceof StateImplementation s && s.mcc$standard();
    }

    /** A state with values for the unlisted properties. The container holds one per combination of the listed ones, without any: the clean one. */
    protected static class ExtendedStateImplementation extends StateImplementation implements IExtendedBlockState {
        private final ImmutableMap<IUnlistedProperty<?>, Optional<?>> unlistedProperties;
        private final IBlockState cleanState;

        protected ExtendedStateImplementation(Block block, ImmutableMap<IProperty<?>, Comparable<?>> properties,
                ImmutableMap<IUnlistedProperty<?>, Optional<?>> unlistedProperties, ImmutableTable<IProperty<?>, Comparable<?>, IBlockState> table, IBlockState clean) {
            super(block, properties, table);
            this.unlistedProperties = unlistedProperties;
            this.cleanState = clean == null ? this : clean;
        }

        @Override
        public boolean mcc$standard() {
            return getClass() == ExtendedStateImplementation.class;
        }

        private IExtendedBlockState with(StateImplementation listed, ImmutableMap<IUnlistedProperty<?>, Optional<?>> unlisted, IBlockState clean) {
            var out = new ExtendedStateImplementation(getBlock(), listed.getProperties(), unlisted, null, clean);
            out.mcc$standsAt(listed);
            return out;
        }

        /** Forge gave the new state the clean state of the old values; here it is the one of the new values, which is what a world stores. */
        @Override
        public <T extends Comparable<T>, V extends T> IBlockState withProperty(IProperty<T> property, V value) {
            IBlockState next = super.withProperty(property, value);
            return this == cleanState || next == this || !(next instanceof StateImplementation listed) ? next : with(listed, unlistedProperties, listed);
        }

        @Override
        public <V> IExtendedBlockState withProperty(IUnlistedProperty<V> property, V value) {
            Optional<?> old = unlistedProperties.get(property);
            if (old != null && Objects.equals(old.orElse(null), value)) return this;
            boolean clean = value == null;
            ImmutableMap.Builder<IUnlistedProperty<?>, Optional<?>> next = ImmutableMap.builder();
            for (Map.Entry<IUnlistedProperty<?>, Optional<?>> entry : unlistedProperties.entrySet()) {
                if (entry.getKey().equals(property)) { // at its place
                    next.put(property, Optional.ofNullable(value));
                    continue;
                }
                next.put(entry);
                if (entry.getValue().isPresent()) clean = false;
            }
            if (clean && cleanState instanceof IExtendedBlockState extended) return extended;
            if (old == null) next.put(property, Optional.ofNullable(value));
            return with(this, next.build(), cleanState);
        }

        @Override
        public Collection<IUnlistedProperty<?>> getUnlistedNames() {
            return unlistedProperties.keySet();
        }

        @SuppressWarnings("unchecked")
        @Override
        public <V> V getValue(IUnlistedProperty<V> property) {
            Optional<?> value = unlistedProperties.get(property);
            return value == null ? null : (V) value.orElse(null);
        }

        @Override
        public ImmutableMap<IUnlistedProperty<?>, Optional<?>> getUnlistedProperties() {
            return unlistedProperties;
        }

        @Override
        public IBlockState getClean() {
            return cleanState;
        }
    }
}
