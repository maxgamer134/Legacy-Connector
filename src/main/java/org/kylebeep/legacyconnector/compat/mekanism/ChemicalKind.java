package org.kylebeep.legacyconnector.compat.mekanism;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.resources.ResourceLocation;

/**
 * The four chemical classes of Mekanism 10.4 (1.20.1), which 10.7 (1.21.1) merged into one class without a field that tells them apart. What is left of
 * them is how the merged builder makes them: a slurry has its ore tag or a texture below {@code slurry/}, an infuse type one below
 * {@code infuse_type/}, a pigment one below {@code pigment/}; any other chemical was a gas. What a 1.20.1 mod makes is known by its builder, which was one of
 * four: a chemical keeps the very texture name its builder had ({@link #texture}).
 */
public enum ChemicalKind {
    // the order of Mekanism 10.4's ChemicalType: its number travels in packets
    GAS("gasName"), INFUSION("infuseTypeName"), PIGMENT("pigmentName"), SLURRY("slurryName");

    /** The texture names given to builders of a known kind, by identity: mods make a few, once. */
    private static final Map<ResourceLocation, ChemicalKind> MADE = Collections.synchronizedMap(new IdentityHashMap<>());

    /** The NBT key a chemical of this kind was saved under. */
    final String nbtKey;

    ChemicalKind(String nbtKey) {
        this.nbtKey = nbtKey;
    }

    /** The same texture as a name of its own, by which a chemical made with it is of this kind wherever the picture lies. */
    ResourceLocation texture(ResourceLocation texture) {
        ResourceLocation own = ResourceLocation.fromNamespaceAndPath(texture.getNamespace(), texture.getPath());
        MADE.put(own, this);
        return own;
    }

    /** The kind of a chemical; the empty one, which each of the four registries had, counts as a gas ({@link #matches} takes it for every kind). */
    public static ChemicalKind of(Chemical chemical) {
        ResourceLocation texture = chemical.getIcon();
        ChemicalKind made = texture == null ? null : MADE.get(texture);
        return made != null ? made : of(texture == null ? "" : texture.getPath(), chemical.getOreTag() != null);
    }

    static ChemicalKind of(String texture, boolean oreTag) {
        if (oreTag || texture.startsWith("slurry/")) return SLURRY;
        if (texture.startsWith("infuse_type/")) return INFUSION;
        return texture.startsWith("pigment/") ? PIGMENT : GAS;
    }

    /** Whether the chemical would have been of this kind's class: the empty one is, as each kind had its own. */
    public boolean matches(Chemical chemical) {
        return chemical.isEmptyType() || of(chemical) == this;
    }

    public boolean matches(ChemicalStack stack) {
        return stack.isEmpty() || matches(stack.getChemical());
    }

    // ---- x instanceof Gas / GasStack, ... of the 1.20.1 classes (the loader's MergedTypeTests1201)

    private boolean test(Object o) {
        return o instanceof Chemical c ? matches(c) : o instanceof ChemicalStack s && matches(s);
    }

    public static boolean isGas(Object o) {
        return o instanceof Chemical && GAS.test(o);
    }

    public static boolean isInfusion(Object o) {
        return o instanceof Chemical && INFUSION.test(o);
    }

    public static boolean isPigment(Object o) {
        return o instanceof Chemical && PIGMENT.test(o);
    }

    public static boolean isSlurry(Object o) {
        return o instanceof Chemical && SLURRY.test(o);
    }

    public static boolean isGasStack(Object o) {
        return o instanceof ChemicalStack && GAS.test(o);
    }

    public static boolean isInfusionStack(Object o) {
        return o instanceof ChemicalStack && INFUSION.test(o);
    }

    public static boolean isPigmentStack(Object o) {
        return o instanceof ChemicalStack && PIGMENT.test(o);
    }

    public static boolean isSlurryStack(Object o) {
        return o instanceof ChemicalStack && SLURRY.test(o);
    }
}
