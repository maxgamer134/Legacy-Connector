package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.MapMaker;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The superclass of a mod's subclass of the attribute modifier (1.16 to 1.20.1; the loader's {@code ModifierSubclasses1201} puts it in place). Up to
 * 1.20.1 the modifier was a class and a mod could compute its amount ({@code getAmount()} overridden, by a mob's growth stage or a
 * skill level); 1.21.1's modifier is a final record. The subclass keeps its methods on this class, and each {@code new Sub(...)}
 * becomes a 1.21.1 modifier through {@link #record(Object)}, which remembers the object it came from. As in 1.16, where an attribute read a
 * modifier's amount when it recalculated after a modifier was added, the amount is read again when the modifier is added to an attribute
 * ({@link #addTransient}, {@link #addPermanent}) and when the mod reads it ({@link #amount(AttributeModifier)}).
 */
public abstract class LegacyAttributeModifier1201 {
    /** The record each subclass instance became, by record identity (weak: a modifier the mod dropped goes). */
    private static final Map<AttributeModifier, LegacyAttributeModifier1201> SOURCES = new MapMaker().weakKeys().makeMap();

    private final UUID id;
    private final Supplier<String> name;
    private final double amount;
    private final AttributeModifier.Operation operation;
    /** Up to 1.15: whether the entity's save keeps the modifier ({@code Modifiers1152}). */
    private boolean serialize = true;
    /** The 1.21.1 modifier made from this object last (weak: {@link #SOURCES} holds this object for as long as the modifier lives). */
    private WeakReference<AttributeModifier> made = new WeakReference<>(null);

    protected LegacyAttributeModifier1201(UUID id, String name, double amount, AttributeModifier.Operation operation) {
        this(id, () -> name, amount, operation);
    }

    protected LegacyAttributeModifier1201(UUID id, Supplier<String> name, double amount, AttributeModifier.Operation operation) {
        this.id = id;
        this.name = name;
        this.amount = amount;
        this.operation = operation;
    }

    /** 1.20.1's name-only constructor: a random id, as {@code HolderCompat.newModifier(String, ...)} gives it. */
    protected LegacyAttributeModifier1201(String name, double amount, AttributeModifier.Operation operation) {
        this(UUID.randomUUID(), name, amount, operation);
    }

    /** The amount; a subclass overrides this or {@link #amount()} to compute it. */
    public double getAmount() {
        return amount;
    }

    public double amount() {
        return getAmount();
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name.get();
    }

    public AttributeModifier.Operation getOperation() {
        return operation;
    }

    public AttributeModifier.Operation operation() {
        return getOperation();
    }

    /** {@code isSerializable()} of 1.13 to 1.15; a subclass may answer itself. */
    public boolean isSerializable() {
        return serialize;
    }

    /** Behind {@code setSerialize(save)} of 1.13 to 1.15, which returned the modifier itself (the rows' helper does). */
    public void legacyconnector$setSerialize(boolean save) {
        serialize = save;
    }

    /** 1.20.1's {@code save()}, with its keys; a subclass that keeps data of its own calls it and adds to the tag. */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Name", getName());
        tag.putDouble("Amount", amount);
        tag.putInt("Operation", operation.id());
        tag.putUUID("UUID", id);
        return tag;
    }

    /**
     * What an attribute saves for a modifier: the game's tag, and beside it what the mod's own class writes when it writes more than 1.20.1's class
     * did (1.20.1's keys are spelled differently, so both forms stand in one tag and the mod's own reader finds its keys again).
     */
    public static CompoundTag withOwnData(AttributeModifier m, CompoundTag saved) {
        LegacyAttributeModifier1201 s = source(m);
        CompoundTag own = s == null ? null : s.save();
        if (own == null || saved == null || java.util.Set.of("Name", "Amount", "Operation", "UUID").containsAll(own.getAllKeys())) return saved;
        for (String key : own.getAllKeys()) if (!saved.contains(key)) saved.put(key, own.get(key).copy());
        return saved;
    }

    /** The mod's object a modifier was made from, or null for a modifier not made from a subclass. */
    public static LegacyAttributeModifier1201 source(AttributeModifier m) {
        return m == null ? null : SOURCES.get(m);
    }

    /** The 1.21.1 id of the modifier, as for a modifier made with the same UUID. */
    public ResourceLocation id() {
        return HolderCompat.newModifier(id, getName(), 0, operation).id();
    }

    /** {@code new Sub(...)}: the 1.21.1 modifier for a subclass instance, its amount read now and again when it is added or read. */
    public static AttributeModifier record(Object source) {
        LegacyAttributeModifier1201 s = (LegacyAttributeModifier1201) source;
        AttributeModifier m = HolderCompat.newModifier(s.getId(), s.getName(), s.amount(), s.operation());
        SOURCES.put(m, s);
        s.made = new WeakReference<>(m);
        return m;
    }

    /** A mod's object where the modifier is asked for: the 1.21.1 modifier made from it, the same one each time; a modifier stays as it is. */
    public static AttributeModifier modifier(Object of) {
        if (!(of instanceof LegacyAttributeModifier1201 s)) return (AttributeModifier) of;
        AttributeModifier m = s.made.get();
        return m != null ? m : record(s);
    }

    /** A modifier where the mod's own class is meant (its method, a cast, {@code instanceof}): the mod's object; anything else as it is. */
    public static Object own(Object of) {
        LegacyAttributeModifier1201 s = of instanceof AttributeModifier m ? SOURCES.get(m) : null;
        return s != null ? s : of;
    }

    /** The modifier with its amount as its source computes it now (itself for a modifier not made from a subclass). */
    public static AttributeModifier current(AttributeModifier m) {
        LegacyAttributeModifier1201 s = m == null ? null : SOURCES.get(m);
        if (s == null) return m;
        double now = s.amount();
        if (now == m.amount()) return m;
        AttributeModifier fresh = new AttributeModifier(m.id(), now, m.operation());
        SOURCES.put(fresh, s);
        return fresh;
    }

    /** {@code modifier.getAmount()}: the amount its source computes now, for a modifier made from a subclass. */
    public static double amount(AttributeModifier m) {
        LegacyAttributeModifier1201 s = SOURCES.get(m);
        return s == null ? m.amount() : s.amount();
    }

    /** {@code instance.addTransientModifier(modifier)} with the amount read now. */
    public static void addTransient(AttributeInstance instance, AttributeModifier m) {
        instance.addTransientModifier(current(m));
    }

    /** {@code instance.addPermanentModifier(modifier)} with the amount read now. */
    public static void addPermanent(AttributeInstance instance, AttributeModifier m) {
        instance.addPermanentModifier(current(m));
    }
}
