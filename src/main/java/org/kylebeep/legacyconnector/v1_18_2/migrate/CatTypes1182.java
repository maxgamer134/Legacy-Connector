package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatVariant;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * 1.18.2's numbered cat types. {@code Cat.TEXTURE_BY_TYPE} named a texture for 0 to 10, and a mod could add its own number there (in {@code Cat}'s static
 * initializer); each added number becomes a cat variant of its own, named {@code <namespace of the texture>:cat_type_<number>}, registered with the others.
 */
public final class CatTypes1182 {
    private static Map<Integer, Identifier> textures;
    private static final Map<Integer, ResourceKey<CatVariant>> ADDED = new TreeMap<>();

    private CatTypes1182() {
    }

    /** The eleven variants in the order of the old numbers (the {@code TYPE_} constants of 1.18.2's {@code Cat}: tabby 0 to all black 10). */
    static List<ResourceKey<CatVariant>> vanilla() {
        return List.of(CatVariant.TABBY, CatVariant.BLACK, CatVariant.RED, CatVariant.SIAMESE, CatVariant.BRITISH_SHORTHAIR, CatVariant.CALICO,
                CatVariant.PERSIAN, CatVariant.RAGDOLL, CatVariant.WHITE, CatVariant.JELLIE, CatVariant.ALL_BLACK);
    }

    /** {@code Cat.TEXTURE_BY_TYPE}: a map mods may add to. */
    public static synchronized Map<Integer, Identifier> textures() {
        if (textures == null) {
            Map<Integer, Identifier> map = new TreeMap<>();
            List<ResourceKey<CatVariant>> vanilla = vanilla();
            for (int i = 0; i < vanilla.size(); i++) {
                CatVariant variant = BuiltInRegistries.CAT_VARIANT.get(vanilla.get(i));
                if (variant != null) map.put(i, variant.texture());
            }
            textures = map;
        }
        return textures;
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterEvent e) -> {
            if (!e.getRegistryKey().equals(Registries.CAT_VARIANT)) return;
            try {
                // the mods' additions are part of Cat's static initializer
                Class.forName(Cat.class.getName(), true, Cat.class.getClassLoader());
            } catch (ClassNotFoundException missing) {
                return;
            }
            int vanilla = vanilla().size();
            for (Map.Entry<Integer, Identifier> type : textures().entrySet()) {
                if (type.getKey() < vanilla) continue;
                ResourceKey<CatVariant> key = ResourceKey.create(Registries.CAT_VARIANT,
                        Identifier.fromNamespaceAndPath(type.getValue().getNamespace(), "cat_type_" + type.getKey()));
                e.register(Registries.CAT_VARIANT, helper -> helper.register(key, new CatVariant(type.getValue())));
                ADDED.put(type.getKey(), key);
            }
        });
    }

    /** Whether a mod added a type. */
    public static boolean anyAdded() {
        return !ADDED.isEmpty();
    }

    /** The old number of a variant; 0 (tabby, as 1.18.2 drew an unknown number) for one that has none. */
    public static int typeOf(ResourceKey<CatVariant> key) {
        int index = vanilla().indexOf(key);
        if (index >= 0) return index;
        for (Map.Entry<Integer, ResourceKey<CatVariant>> e : ADDED.entrySet()) if (e.getValue().equals(key)) return e.getKey();
        return 0;
    }

    /** The variant of an old number, vanilla's or a mod's; tabby for any other number. */
    public static Holder<CatVariant> variant(int type) {
        List<ResourceKey<CatVariant>> vanilla = vanilla();
        ResourceKey<CatVariant> key = type >= 0 && type < vanilla.size() ? vanilla.get(type) : ADDED.getOrDefault(type, CatVariant.TABBY);
        return BuiltInRegistries.CAT_VARIANT.getHolderOrThrow(key);
    }

    /** What the layer's mixin adds to the cat. */
    public interface Numbered {
        /** 1.18.2's {@code setCatType}. */
        void setCatType(int type);
    }
}
