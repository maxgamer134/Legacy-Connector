package codechicken.microblock;

/** Test fixture written for UnknownMaterialsTest: the lookup by name of the mod's registry, which answers null for an unknown one. */
public final class MicroMaterialRegistry {
    public static Object getMaterial(String name) {
        return name.equals("minecraft:stone") ? "stone" : null;
    }
}
