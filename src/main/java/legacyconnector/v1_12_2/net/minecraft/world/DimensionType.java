package legacyconnector.v1_12_2.net.minecraft.world;

/**
 * A dimension kind: id, name, save-folder suffix and provider class; {@link #register} adds constants the way
 * Forge's EnumHelper did.
 */
public enum DimensionType {
    OVERWORLD(0, "overworld", "", null),
    NETHER(-1, "the_nether", "_nether", null),
    THE_END(1, "the_end", "_end", null);

    private final int id;
    private final String name;
    private final String suffix;
    private final Class<?> providerClass;
    private boolean shouldLoadSpawn;

    DimensionType(int id, String name, String suffix, Class<?> providerClass) {
        this.id = id;
        this.name = name;
        this.suffix = suffix;
        this.providerClass = providerClass;
        this.shouldLoadSpawn = id == 0;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSuffix() {
        return suffix;
    }

    public boolean shouldLoadSpawn() {
        return shouldLoadSpawn;
    }

    public DimensionType setLoadSpawn(boolean value) {
        this.shouldLoadSpawn = value;
        return this;
    }

    /** The mod's WorldProvider class (null for the vanilla dimensions, which the modern game provides). */
    public Class<?> mcc$providerClass() {
        return providerClass;
    }

    /** A new provider of this kind (its dimension id is set by whoever binds it to a dimension). */
    public WorldProvider createDimension() {
        try {
            if (providerClass == null) {
                return id == -1 ? new WorldProviderHell() : id == 1 ? new WorldProviderEnd() : new WorldProviderSurface();
            }
            var ctor = providerClass.getDeclaredConstructor();
            ctor.setAccessible(true);
            return (WorldProvider) ctor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException("Could not create a world provider of " + name, e);
        }
    }

    public static DimensionType getById(int id) {
        for (DimensionType t : values()) if (t.id == id) return t;
        throw new IllegalArgumentException("Invalid dimension id " + id);
    }

    public static DimensionType byName(String name) {
        for (DimensionType t : values()) if (t.name.equals(name)) return t;
        throw new IllegalArgumentException("Invalid dimension " + name);
    }

    /** Forge's way to add a dimension type: a new constant named after {@code name}. */
    public static DimensionType register(String name, String suffix, int id, Class<?> provider, boolean keepLoaded) {
        String constant = name.replace(' ', '_').toLowerCase(java.util.Locale.ROOT);
        return org.kylebeep.legacyconnector.core.LegacyEnums.add(DimensionType.class, constant, new Class<?>[] {int.class, String.class, String.class, Class.class},
                new Object[] {id, name, suffix, provider}).setLoadSpawn(keepLoaded);
    }

    /** Phantom: redirected to {@link #mcc$get$clazz} (the provider class). */
    @Deprecated
    public Class<?> clazz;

    public static Class<?> mcc$get$clazz(DimensionType t) {
        return t.providerClass;
    }
}
