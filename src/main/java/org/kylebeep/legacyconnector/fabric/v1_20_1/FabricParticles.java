package org.kylebeep.legacyconnector.fabric.v1_20_1;

import it.unimi.dsi.fastutil.ints.AbstractInt2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.AbstractObjectSet;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import java.util.Map;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * The two getters Fabric API's {@code ParticleManagerAccessor} had before 1.21, on the particle engine's own maps: mods put their sprite set and
 * factory into them by hand. Client only.
 */
public final class FabricParticles {
    private FabricParticles() {
    }

    /** The engine's sprite sets by particle id: the live map, as the resource reload reads it. */
    public static Map<?, ?> spriteSets(Object engine) {
        return ((ParticleEngine) engine).spriteSets;
    }

    /** The factories by the particle type's number; 1.21.1 keys them by id. */
    public static Int2ObjectMap<Object> factories(Object engine) {
        return new ById(((ParticleEngine) engine).providers);
    }

    private static final class ById extends AbstractInt2ObjectMap<Object> {
        private final Map<ResourceLocation, ParticleProvider<?>> providers;

        ById(Map<ResourceLocation, ParticleProvider<?>> providers) {
            this.providers = providers;
        }

        private static ResourceLocation key(int id) {
            ParticleType<?> type = BuiltInRegistries.PARTICLE_TYPE.byId(id);
            return type == null ? null : BuiltInRegistries.PARTICLE_TYPE.getKey(type);
        }

        @Override
        public Object get(int id) {
            Object found = providers.get(key(id));
            return found == null ? defaultReturnValue() : found;
        }

        @Override
        public boolean containsKey(int id) {
            return providers.containsKey(key(id));
        }

        @Override
        public Object put(int id, Object provider) {
            ResourceLocation key = key(id);
            if (key == null) throw new IllegalArgumentException("no particle type with number " + id);
            Object old = providers.put(key, (ParticleProvider<?>) provider);
            return old == null ? defaultReturnValue() : old;
        }

        @Override
        public Object remove(int id) {
            Object old = providers.remove(key(id));
            return old == null ? defaultReturnValue() : old;
        }

        @Override
        public int size() {
            return int2ObjectEntrySet().size();
        }

        @Override
        public ObjectSet<Int2ObjectMap.Entry<Object>> int2ObjectEntrySet() {
            ObjectArrayList<Int2ObjectMap.Entry<Object>> entries = new ObjectArrayList<>();
            providers.forEach((key, provider) -> BuiltInRegistries.PARTICLE_TYPE.getOptional(key).ifPresent(
                    type -> entries.add(new BasicEntry<Object>(BuiltInRegistries.PARTICLE_TYPE.getId(type), provider))));
            return new AbstractObjectSet<>() {
                @Override
                public ObjectIterator<Int2ObjectMap.Entry<Object>> iterator() {
                    return entries.iterator();
                }

                @Override
                public int size() {
                    return entries.size();
                }
            };
        }
    }
}
