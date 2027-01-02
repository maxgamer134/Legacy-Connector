package legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry;
import org.kylebeep.legacyconnector.util.Declared;

/** A registered entity type: its class and name (spawning legacy entities needs the entity bridge). */
public class EntityEntry extends IForgeRegistryEntry.Impl<EntityEntry> {
    private final Class<? extends Entity> cls;
    private final String name;
    /** True only when this vanilla entry names its own concrete 1.12 class. */
    private boolean mcc$concreteVanillaClass;
    /** A mob of the game without a class in the shim, registered under the class it extends (EntityLiving, Entity), which it does not own. */
    private boolean mcc$standInClass;
    private legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo egg;
    /** The builder's factory ({@code EntityEntryBuilder.factory}); null makes instances through the World constructor. */
    public java.util.function.Function<World, ? extends Entity> mcc$factory;
    /** Tracking settings given when the entry was built. */
    public int trackingRange;
    public int updateFrequency;
    public boolean sendsVelocityUpdates;
    /** The mod's own network id given to the builder (EntityRegistry.lookupModSpawn finds entries by it). */
    public int mcc$networkId = -1;

    public EntityEntry(Class<? extends Entity> cls, String name) {
        this.cls = cls;
        this.name = name;
        init();
    }

    /** Forge's hook in the constructor, where it set up how instances are made; without {@code mcc$factory} the World constructor is used. */
    protected void init() {
    }

    /** Called once the entry is in the entity registry. */
    public void mcc$registered() {
    }

    public void mcc$setConcreteVanillaClass(boolean concrete) {
        mcc$concreteVanillaClass = concrete;
        mcc$standInClass = !concrete;
    }

    public boolean mcc$hasConcreteVanillaClass() {
        return mcc$concreteVanillaClass;
    }

    /** Whether a mod registered this entry: under its own namespace, or under a name without one, which is {@code minecraft:} (#785). */
    public boolean mcc$ofMod() {
        return getRegistryName() != null && !"minecraft".equals(getRegistryName().getNamespace()) || !mcc$concreteVanillaClass && !mcc$standInClass;
    }

    public boolean mcc$hasStandInClass() {
        return mcc$standInClass;
    }

    public Class<? extends Entity> getEntityClass() {
        return cls;
    }

    public String getName() {
        return name;
    }

    public void setEgg(legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo egg) {
        this.egg = egg;
        if (egg != null && egg.spawnedID != null) legacyconnector.v1_12_2.net.minecraft.entity.EntityList.ENTITY_EGGS.put(egg.spawnedID, egg);
    }

    public legacyconnector.v1_12_2.net.minecraft.entity.EntityList.EntityEggInfo getEgg() {
        // the game's own entries got theirs in EntityList.init
        if (egg == null && (mcc$concreteVanillaClass || mcc$standInClass) && getRegistryName() != null) {
            return legacyconnector.v1_12_2.net.minecraft.entity.EntityList.ENTITY_EGGS.get(getRegistryName());
        }
        return egg;
    }

    public boolean hasEgg() {
        return getEgg() != null;
    }

    public Entity newInstance(World world) {
        if (mcc$factory != null) return mcc$factory.apply(world);
        try {
            var ctor = Declared.publicConstructor(cls, World.class);
            return ctor.newInstance(world);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.FailedCalls.report(cls, "the entity could not be made", e);
            return null;
        }
    }
}
