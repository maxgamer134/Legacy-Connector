package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import com.mojang.serialization.Lifecycle;

import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

/**
 * The class a 1.19.2 mod class that extended {@code WritableRegistry} (an abstract class until 1.19.3, an interface since) extends instead
 * ({@code mc-interfaces.txt}, successor column): a working 1.21.1 registry with 1.19.2's {@code (key, lifecycle)} constructor. A mod's own registry
 * (Repurposed Structures' non-freezing map registry) overrides most of what it needs under the 1.21.1 names; the one call that changed shape,
 * {@code register}, still reaches the mod's own 1.19.2 {@code register(key, value, lifecycle)} when 1.21.1 code (or a translated call) registers
 * with registration info.
 */
public class LegacyWritableRegistry1192<T> extends MappedRegistry<T> {
    public LegacyWritableRegistry1192(ResourceKey<? extends Registry<T>> key, Lifecycle lifecycle) {
        super(key, lifecycle);
    }

    /** 1.19.2's register; a mod class overrides it with its own. */
    public Holder<T> register(ResourceKey<T> key, T value, Lifecycle lifecycle) {
        return super.register(key, value, new RegistrationInfo(java.util.Optional.empty(), lifecycle));
    }

    @Override
    public Holder.Reference<T> register(ResourceKey<T> key, T value, RegistrationInfo info) {
        if (!overridesOldRegister()) return super.register(key, value, info);
        Holder<T> holder = register(key, value, info.lifecycle());
        if (holder instanceof Holder.Reference<T> reference) return reference;
        return Holder.Reference.createStandAlone(holderOwner(), key);
    }

    private Boolean overrides;

    private boolean overridesOldRegister() {
        Boolean o = overrides;
        if (o == null) {
            try {
                o = getClass().getMethod("register", ResourceKey.class, Object.class, Lifecycle.class).getDeclaringClass() != LegacyWritableRegistry1192.class;
            } catch (NoSuchMethodException | RuntimeException e) {
                o = false;
            }
            overrides = o;
        }
        return o;
    }
}
