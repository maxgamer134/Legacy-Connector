package legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;

/** An attribute instance the legacy entity holds itself (mod attributes with no modern counterpart). */
public class ModifiableAttributeInstance implements IAttributeInstance {
    private final AbstractAttributeMap attributeMap;
    private final IAttribute genericAttribute;
    private final Map<UUID, AttributeModifier> modifiers = new LinkedHashMap<>();
    /** The sets {@link #getModifiersByOperation} hands out: mods write to them, and the value is made of what they hold. */
    private final java.util.List<java.util.Set<AttributeModifier>> byOperation = java.util.List.of(new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>());
    private double baseValue;
    /** Whether anyone has said what the base is; otherwise it is the attribute's own. */
    private boolean mcc$given;
    private boolean needsUpdate = true;
    private double cachedValue;

    public ModifiableAttributeInstance(AbstractAttributeMap map, IAttribute attribute) {
        this.attributeMap = map;
        this.genericAttribute = attribute;
        this.baseValue = attribute.getDefaultValue();
    }

    /** The game's entity has come: what was said of this attribute before goes over, but for the modifiers in {@code not}. */
    void mcc$carryTo(IAttributeInstance modern, java.util.Set<UUID> not) {
        if (mcc$given) modern.setBaseValue(baseValue);
        for (AttributeModifier modifier : getModifiers())
            if (!not.contains(modifier.getID()) && modern.getModifier(modifier.getID()) == null) modern.applyModifier(modifier);
    }

    @Override
    public IAttribute getAttribute() {
        return genericAttribute;
    }

    @Override
    public double getBaseValue() {
        return baseValue;
    }

    @Override
    public void setBaseValue(double value) {
        mcc$given = true;
        if (value == baseValue) return;
        this.baseValue = value;
        flagForUpdate();
    }

    @Override
    public Collection<AttributeModifier> getModifiersByOperation(int operation) {
        return operation < 0 || operation > 2 ? null : byOperation.get(operation);
    }

    @Override
    public Collection<AttributeModifier> getModifiers() {
        Collection<AttributeModifier> out = new LinkedHashSet<>();
        for (var set : byOperation) out.addAll(set);
        return out;
    }

    @Override
    public boolean hasModifier(AttributeModifier modifier) {
        return modifier != null && modifiers.containsKey(modifier.getID());
    }

    @Override
    public AttributeModifier getModifier(UUID id) {
        return modifiers.get(id);
    }

    @Override
    public void applyModifier(AttributeModifier modifier) {
        if (modifier == null) return;
        if (modifiers.containsKey(modifier.getID())) throw new IllegalArgumentException("Modifier is already applied on this attribute!");
        modifiers.put(modifier.getID(), modifier);
        byOperation.get(modifier.getOperation()).add(modifier);
        flagForUpdate();
    }

    @Override
    public void removeModifier(AttributeModifier modifier) {
        if (modifier == null) return;
        boolean removed = modifiers.remove(modifier.getID()) != null;
        for (var set : byOperation) removed |= set.remove(modifier);
        if (removed) flagForUpdate();
    }

    @Override
    public void removeModifier(UUID id) {
        removeModifier(modifiers.get(id));
    }

    @Override
    public void removeAllModifiers() {
        for (AttributeModifier modifier : getModifiers()) removeModifier(modifier);
        flagForUpdate();
    }

    protected void flagForUpdate() {
        needsUpdate = true;
        attributeMap.onAttributeModified(this);
    }

    /** 1.12 order: additions, then multiples of the base, then multiples of the running total; then clamped. */
    @Override
    public double getAttributeValue() {
        if (needsUpdate) {
            double v = baseValue;
            for (AttributeModifier m : getModifiersByOperation(0)) v += m.getAmount();
            double total = v;
            for (AttributeModifier m : getModifiersByOperation(1)) total += v * m.getAmount();
            for (AttributeModifier m : getModifiersByOperation(2)) total *= 1.0D + m.getAmount();
            cachedValue = genericAttribute.clampValue(total);
            needsUpdate = false;
        }
        return cachedValue;
    }
}
