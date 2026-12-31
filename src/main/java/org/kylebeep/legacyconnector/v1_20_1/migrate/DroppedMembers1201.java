package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.serialization.Lifecycle;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.advancements.critereon.DamagePredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Members of 1.20.1 (and of Forge's patches to it) that 1.21.1 dropped and mods still call; each does what the old body did. */
public final class DroppedMembers1201 {
    private DroppedMembers1201() {}

    // ---- advancement triggers

    /**
     * {@code super.createInstance(json, context)} of a trigger made from one of the game's: the conditions as that trigger reads them. Malformed conditions
     * failed the advancement with a JsonSyntaxException, as here.
     */
    public static CriterionTriggerInstance superCreateInstance(Object trigger, JsonObject json, LegacyDeserializationContext context) {
        SimpleCriterionTrigger.SimpleInstance read = CritCompat.decode(((SimpleCriterionTrigger<?>) trigger).codec(), json);
        if (read == null) throw new JsonSyntaxException("Cannot read the conditions of " + trigger.getClass().getName() + ": " + json);
        return read;
    }

    /** {@code DamagePredicate.fromJson(element)}: nothing (or null) is the predicate that matches everything. */
    public static DamagePredicate damageFromJson(JsonElement json) {
        DamagePredicate read = CritCompat.decode(DamagePredicate.CODEC, json);
        return read == null ? RemovedMembers1201.damageAny() : read;
    }

    /** {@code DamagePredicate.serializeToJson()}: the match-everything predicate wrote JSON null. */
    public static JsonElement damageToJson(DamagePredicate predicate) {
        return predicate.equals(RemovedMembers1201.damageAny()) ? com.google.gson.JsonNull.INSTANCE : CritCompat.encode(DamagePredicate.CODEC, predicate);
    }

    // ---- fireworks

    /** The int[] colours of 1.20.1's firework particles as 1.21.1's list. */
    public static IntList colours(int[] colours) {
        return new IntArrayList(colours);
    }

    /** {@code FireworkRocketItem.setDuration(stack, flight)}: wrote {@code Fireworks.Flight} and left the explosions alone. */
    public static void setFireworkDuration(ItemStack stack, byte flight) {
        Fireworks old = stack.get(DataComponents.FIREWORKS);
        stack.set(DataComponents.FIREWORKS, new Fireworks(flight & 255, old == null ? java.util.List.of() : old.explosions()));
    }

    /** Forge's {@code FireworkRocketItem.Shape.create(name, id, shapeName)}: the constant the loader declared, with the mod's own shape name (its translation key's end). */
    public static FireworkExplosion.Shape createFireworkShape(String name, int id, String shapeName) {
        FireworkExplosion.Shape declared = EnumBind.declared(FireworkExplosion.Shape.class, name);
        if (declared == null) return EnumBind.undeclared(FireworkExplosion.Shape.class, name, FireworkExplosion.Shape.SMALL_BALL);
        // the id stays NeoForge's: 1.21.1 looks shapes up by their place in the list, and two mods may have asked for the same number
        EnumBind.set(declared, "name", shapeName);
        return declared;
    }

    private static final String SHAPE_TYPE = "forge:shape_type";

    /** Forge's {@code Shape.save(explosionTag)}: the id, and the constant's name for the shapes of mods. */
    public static void saveFireworkShape(FireworkExplosion.Shape shape, CompoundTag explosion) {
        explosion.putByte("Type", (byte) shape.getId());
        explosion.putString(SHAPE_TYPE, shape.name());
    }

    /** Forge's {@code Shape.getShape(explosionTag)}: by the name when the tag has one (an unknown name is a small ball), else by the id. */
    public static FireworkExplosion.Shape fireworkShape(CompoundTag explosion) {
        if (!explosion.contains(SHAPE_TYPE, Tag.TAG_STRING)) return FireworkExplosion.Shape.byId(explosion.getByte("Type"));
        String name = explosion.getString(SHAPE_TYPE);
        for (FireworkExplosion.Shape shape : FireworkExplosion.Shape.values()) {
            if (shape.name().equals(name)) return shape;
        }
        // written on Forge, where the constant had the name the mod gave it
        for (FireworkExplosion.Shape shape : FireworkExplosion.Shape.values()) {
            if (name.equals(EnumBind.originalName(FireworkExplosion.Shape.class, shape.name()))) return shape;
        }
        return FireworkExplosion.Shape.SMALL_BALL;
    }

    /** The shape of a component in an old explosion tag: a mod's shape by name too, its id may be another one in the next session. */
    public static void writeFireworkShape(FireworkExplosion.Shape shape, CompoundTag explosion) {
        if (shape.getId() > FireworkExplosion.Shape.BURST.getId()) saveFireworkShape(shape, explosion);
        else explosion.putByte("Type", (byte) shape.getId());
    }

    // ---- registries

    /** {@code BuiltInRegistries.registerSimple(key, lifecycle, bootstrap)}: a new root registry. As then, a bootstrap added after the game's own start is not run. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Registry registerSimple(ResourceKey key, Lifecycle lifecycle, Object bootstrap) {
        MappedRegistry registry = new MappedRegistry(key, lifecycle, false);
        ((WritableRegistry) BuiltInRegistries.REGISTRY).register(key, registry, RegistrationInfo.BUILT_IN);
        return registry;
    }

    // ---- constructors a mod's subclass calls

    private static final ThreadLocal<BlockEntityType<?>> SIGN_TYPE = new ThreadLocal<>();

    /** Forge's {@code HangingSignBlockEntity(type, pos, state)}: 1.21.1's constructor takes no type; it asks {@link #hangingSignType} for the one kept here. */
    public static BlockPos keepSignType(BlockPos pos, BlockEntityType<?> type) {
        SIGN_TYPE.set(type);
        return pos;
    }

    public static BlockEntityType<?> hangingSignType(BlockEntityType<?> vanilla) {
        BlockEntityType<?> own = SIGN_TYPE.get();
        if (own == null) return vanilla;
        SIGN_TYPE.remove();
        return own;
    }

    private static final ThreadLocal<Predicate<PathfinderMob>> SHOULD_PANIC = new ThreadLocal<>();

    /** {@code AnimalPanic(speed, shouldPanic)}: 1.21.1's constructor takes a damage tag; the behaviour asks {@link #takePanic} for the predicate kept here. */
    @SuppressWarnings("unchecked")
    public static Function<PathfinderMob, TagKey<DamageType>> keepPanic(Predicate<?> shouldPanic) {
        SHOULD_PANIC.set((Predicate<PathfinderMob>) shouldPanic);
        return mob -> DamageTypeTags.PANIC_CAUSES;
    }

    public static Predicate<PathfinderMob> takePanic() {
        Predicate<PathfinderMob> kept = SHOULD_PANIC.get();
        if (kept != null) SHOULD_PANIC.remove();
        return kept;
    }

    private static final AtomicInteger PAINTINGS = new AtomicInteger();

    /**
     * The picture id of a mod's own class made from PaintingVariant (it draws its own picture): 1.20.1's variants were compared by identity, 1.21.1's record
     * by value, so each gets an id of its own.
     */
    public static ResourceLocation ownPaintingId() {
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "own_painting/" + PAINTINGS.incrementAndGet());
    }
}
