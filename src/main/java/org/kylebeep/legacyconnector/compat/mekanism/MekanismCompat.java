package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;

/**
 * Mekanism 10.4 (1.20.1) chemical API over the native 10.7 (1.21.1) build: the four chemical types merged into one
 * {@code Chemical} registry, so the old registry-name fields ({@code GAS_REGISTRY_NAME} and friends, read by mods to create
 * their {@code DeferredRegister}) are answered with {@code CHEMICAL_REGISTRY_NAME}. The type and builder classes are renamed
 * by {@code lib-classes.tsv}; Mekanism is no compile dependency of the layer, so the field is read reflectively. When the pack
 * carries the 1.20.1 Mekanism jar instead of the native build, the field of the old name is the right answer and is returned
 * as it stands.
 */
public final class MekanismCompat {
    private static final Map<String, ResourceKey<?>> REGISTRY_NAMES = new ConcurrentHashMap<>();

    private MekanismCompat() {}

    private static final Object[] REGISTRIES = new Object[4];

    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<?> gasRegistry() {
        return registry(0, "gasRegistry");
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<?> infuseTypeRegistry() {
        return registry(1, "infuseTypeRegistry");
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<?> pigmentRegistry() {
        return registry(2, "pigmentRegistry");
    }

    public static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<?> slurryRegistry() {
        return registry(3, "slurryRegistry");
    }

    /**
     * {@code MekanismAPI.gasRegistry()} and the three others: 10.4's own answer when the pack carries that build (these rows stay on there), else the
     * merged registry's entries of the kind. Kept once there is one: 10.4 asks for every stack it makes.
     */
    private static legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<?> registry(int kind, String oldMethod) {
        Object known = REGISTRIES[kind];
        if (known == null) {
            java.lang.reflect.Method own = null;
            try {
                own = Class.forName("mekanism.api.MekanismAPI", true, MekanismCompat.class.getClassLoader()).getMethod(oldMethod);
            } catch (NoSuchMethodException merged) {
                // 10.7
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
            try {
                known = own != null ? own.invoke(null) : ChemicalCompat.registry(ChemicalKind.values()[kind]);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("MekanismAPI." + oldMethod, e);
            }
            REGISTRIES[kind] = known;
        }
        return (legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<?>) known;
    }

    /** {@code MekanismAPI.<oldName>}: the merged chemical registry name on 10.7, the field itself on the 1.20.1 build. */
    public static ResourceKey<?> registryName(String oldName) {
        return REGISTRY_NAMES.computeIfAbsent(oldName, MekanismCompat::readRegistryName);
    }

    private static ResourceKey<?> readRegistryName(String oldName) {
        try {
            Class<?> api = Class.forName("mekanism.api.MekanismAPI", true, MekanismCompat.class.getClassLoader());
            try {
                return (ResourceKey<?>) api.getField("CHEMICAL_REGISTRY_NAME").get(null);
            } catch (NoSuchFieldException merged) {
                return (ResourceKey<?>) api.getField(oldName).get(null);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("MekanismAPI." + oldName + " cannot be read; is Mekanism installed?", e);
        }
    }
}
