package org.kylebeep.legacyconnector.compat.multipart;

/**
 * Microblocks of Forge Multipart whose material no mod here knows (its mod is missing for a while, or the name is an older one). The mod takes the first material
 * of its list for such a part (stone in 1.12.2, bookshelf in 1.7.10) and forgets the name, so the next save wrote that for good. The loader lets each part keep the name it came with
 * ({@code MultipartUnknownMaterials}): it looks as before, and is the old material again once something knows the name.
 */
public final class UnknownMaterials {
    /** The mod's own lookup by name, renamed ones included; it answers null for a name it does not know. */
    private static final ClassValue<java.util.Optional<java.lang.reflect.Method>> LOOKUP = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.reflect.Method> computeValue(Class<?> part) {
            try {
                return java.util.Optional.of(Class.forName("codechicken.microblock.MicroMaterialRegistry", true, part.getClassLoader()).getMethod("getMaterial", String.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                return java.util.Optional.empty(); // the mod's own way then
            }
        }
    };

    private UnknownMaterials() {}

    /** At the end of the part's {@code load}: the saved name when the mod has no material for it, else null. */
    public static String read(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag, int material, Object part) {
        return material != 0 ? null : unknown(tag.getString("material"), part);
    }

    public static String read(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag, int material, Object part) {
        return material != 0 ? null : unknown(tag.getString("material"), part);
    }

    /** At the end of the part's {@code save}: the name it came with, as long as it is still the one without a material. */
    public static void write(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag, int material, String name) {
        if (name != null && material == 0) tag.setString("material", name);
    }

    public static void write(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag, int material, String name) {
        if (name != null && material == 0) tag.setString("material", name);
    }

    private static String unknown(String name, Object part) {
        var lookup = name == null || name.isEmpty() ? null : LOOKUP.get(part.getClass()).orElse(null);
        if (lookup == null) return null;
        try {
            return lookup.invoke(null, name) == null ? name : null;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
