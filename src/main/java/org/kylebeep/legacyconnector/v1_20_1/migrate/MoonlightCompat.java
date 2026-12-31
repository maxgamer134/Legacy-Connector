package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Field;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Moonlight 1.20.1 calls whose 1.21.1 counterpart changed shape ({@code lib-calls.tsv}). The layer does not compile against the library: its objects are
 * passed as {@code Object} and reached reflectively.
 */
public final class MoonlightCompat {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");

    private MoonlightCompat() {}

    /**
     * {@code ConfigBuilder.setSynced()}: 1.20.1 kept a {@code synced} flag beside the config type; 1.21.1 has a {@code COMMON_SYNCED} type instead, read
     * when the config is built. The builder's type becomes {@code COMMON_SYNCED}; as in 1.20.1, a client config cannot be synced.
     */
    public static Object setSynced(Object builder) {
        Field type = typeField(builder.getClass());
        if (type == null) {
            LOG.warn("Moonlight config builder {} has no type field: the config is not synced to clients", builder.getClass().getName());
            return builder;
        }
        Object current;
        try {
            current = type.get(builder);
        } catch (IllegalAccessException e) {
            LOG.warn("Could not read the type of Moonlight config builder {}: the config is not synced to clients ({})", builder.getClass().getName(), e.toString());
            return builder;
        }
        if (current instanceof Enum<?> e && e.name().equals("CLIENT")) {
            throw new UnsupportedOperationException("A client config cannot be synced: clients already have it");
        }
        try {
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object synced = Enum.valueOf((Class) type.getType(), "COMMON_SYNCED");
            type.set(builder, synced);
        } catch (IllegalAccessException | IllegalArgumentException e) {
            LOG.warn("Could not mark Moonlight config builder {} as synced: the config is not synced to clients ({})", builder.getClass().getName(), e.toString());
        }
        return builder;
    }

    private static Field typeField(Class<?> c) {
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
            try {
                Field f = k.getDeclaredField("type");
                if (!f.getType().isEnum()) continue;
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // declared further up
            } catch (RuntimeException e) {
                LOG.warn("Moonlight config builder field {}.type is not accessible ({})", k.getName(), e.toString());
                return null;
            }
        }
        return null;
    }

    /** {@code ConfigSpec.register()}: the 1.21.1 {@code build()} registers the config itself. */
    public static void register(Object holder) {}

    /** {@code ConfigSpec.hasConfigScreen()}: every 1.21.1 config holder makes its own screen. */
    public static boolean hasConfigScreen(Object holder) {
        return true;
    }

    /**
     * After {@code new WoodBasedItem(properties, woodType, burnTime)} (1.21.1 has no burn time parameter): the item burns for {@code burnTime} ticks when its
     * wood type can burn, as the 1.20.1 constructor decided.
     */
    public static void woodItemBurnTime(Object item, Object woodType, int burnTime) {
        if (!(item instanceof Item it) || burnTime <= 0) return;
        try {
            if ((boolean) Declared.publicMethod(woodType.getClass(), "canBurn").invoke(woodType)) LegacyFuel1201.set(it, burnTime);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not read whether wood type {} burns; {} keeps its burn time ({})", woodType, item, e.toString());
            LegacyFuel1201.set(it, burnTime);
        }
    }

    /**
     * {@code ModFlowingFluid.Properties.copyFluid(fluid)}: in 1.20.1 the fluid took that fluid's whole Forge fluid type (a molten fluid copying lava's, for example);
     * 1.21.1 always builds the fluid type from the properties. The values of the other fluid's type that need no entity or position are copied into the
     * properties instead (light, density, temperature, viscosity, rarity, and swimming, drowning, extinguishing, hydrating, pushing, boating, motion and fall
     * distance where the type answers without an entity); its sounds and path types are not copied.
     */
    public static Object copyFluid(Object properties, net.minecraft.world.level.material.Fluid fluid) {
        if (fluid == null) return properties;
        net.neoforged.neoforge.fluids.FluidType type;
        try {
            type = fluid.getFluidType();
        } catch (RuntimeException e) {
            LOG.warn("Fluid {} has no fluid type to copy ({})", fluid, e.toString());
            return properties;
        }
        Class<?> c = properties.getClass();
        put(c, properties, "lightLevel", type::getLightLevel);
        put(c, properties, "density", type::getDensity);
        put(c, properties, "temperature", type::getTemperature);
        put(c, properties, "viscosity", type::getViscosity);
        put(c, properties, "rarity", type::getRarity);
        put(c, properties, "canSwim", () -> type.canSwim(null));
        put(c, properties, "canDrown", () -> type.canDrownIn(null));
        put(c, properties, "canExtinguish", () -> type.canExtinguish((net.minecraft.world.entity.Entity) null));
        put(c, properties, "canHydrate", () -> type.canHydrate((net.minecraft.world.entity.Entity) null));
        put(c, properties, "canPushEntity", () -> type.canPushEntity(null));
        put(c, properties, "supportsBoating", () -> type.supportsBoating((net.minecraft.world.entity.vehicle.Boat) null));
        put(c, properties, "motionScale", () -> type.motionScale(null));
        put(c, properties, "fallDistanceModifier", () -> type.getFallDistanceModifier(null));
        return properties;
    }

    /** Sets a public field of a Moonlight object to a value of the copied fluid type; a value the type cannot answer without an entity is left as it is. */
    private static void put(Class<?> c, Object target, String field, Supplier<Object> value) {
        Object v;
        try {
            v = value.get();
        } catch (RuntimeException e) {
            return; // the type wants an entity or a level for this one
        }
        try {
            c.getField(field).set(target, v);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("Moonlight fluid properties have no field {} ({})", field, e.toString());
        }
    }

    /** {@code new ModBucketItem(Fluid, Properties)}: 1.21.1 only takes a supplier of the fluid (the 1.20.1 constructor wrapped it the same way). */
    public static Supplier<net.minecraft.world.level.material.Fluid> fluidSupplier(net.minecraft.world.level.material.Fluid fluid) {
        return () -> fluid;
    }

    /** Moonlight 1.20.1's {@code FuelBlockItem} (gone in 1.21.1): a block item whose burn time comes from a supplier. */
    public static class FuelBlockItem extends BlockItem {
        private final Supplier<Integer> burnTime;

        public FuelBlockItem(Block block, Item.Properties properties, Supplier<Integer> burnTime) {
            super(block, properties);
            this.burnTime = burnTime;
        }

        @Override
        public int getBurnTime(ItemStack stack, RecipeType<?> type) {
            return ApiCompat.burnResult(burnTime.get(), stack, type);
        }
    }

    /** Moonlight 1.20.1's and 1.19.2's {@code FuelItem} (gone in 1.21.1): an item whose burn time comes from a supplier. */
    public static class FuelItem extends Item {
        private final Supplier<Integer> burnTime;

        public FuelItem(Item.Properties properties, Supplier<Integer> burnTime) {
            super(properties);
            this.burnTime = burnTime;
        }

        @Override
        public int getBurnTime(ItemStack stack, RecipeType<?> type) {
            return ApiCompat.burnResult(burnTime.get(), stack, type);
        }
    }

    /**
     * {@code Utils.rayTrace(living, level, block, fluid)} (gone in 1.21.1): along the look of the entity, as far as its block reach attribute. The attribute
     * held no creative bonus in 1.20.1; 1.21.1 adds it as a modifier, which is taken off here.
     */
    public static HitResult rayTrace(LivingEntity entity, Level level, ClipContext.Block block, ClipContext.Fluid fluid) {
        AttributeInstance reach = entity.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
        AttributeModifier creative = reach.getModifier(ResourceLocation.withDefaultNamespace("creative_mode_block_range"));
        return rayTrace((Entity) entity, level, block, fluid, reach.getValue() - (creative == null ? 0 : creative.amount()));
    }

    /** {@code Utils.rayTrace(entity, level, block, fluid, range)} (gone in 1.21.1). */
    public static HitResult rayTrace(Entity entity, Level level, ClipContext.Block block, ClipContext.Fluid fluid, double range) {
        Vec3 start = entity.getEyePosition();
        Vec3 end = start.add(entity.getViewVector(1.0F).scale(range));
        return level.clip(new ClipContext(start, end, block, fluid, entity));
    }
}
