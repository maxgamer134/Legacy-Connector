package legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Attribute instance held by the legacy object itself (mod-defined attributes with no modern counterpart). Keeps 1.7.10's
 * bookkeeping: modifiers indexed by operation, name and UUID, a cached value, and the "changed since last sync" flag that
 * puts the instance into the owning map's update set.
 */
public class ModifiableAttributeInstance implements IAttributeInstance {
    private final BaseAttributeMap attributeMap;
    private final IAttribute genericAttribute;
    private final Map<Integer, Set<AttributeModifier>> mapByOperation = new HashMap<>();
    private final Map<String, Set<AttributeModifier>> mapByName = new HashMap<>();
    private final Map<UUID, AttributeModifier> mapByUUID = new LinkedHashMap<>();
    private double baseValue;
    private boolean needsUpdate = true;
    private double cachedValue;

    public ModifiableAttributeInstance(BaseAttributeMap map, IAttribute attribute) {
        this.attributeMap = map;
        this.genericAttribute = attribute;
        this.mcc$reach = mcc$isReach(attribute);
        this.baseValue = attribute.getDefaultValue();
        for (int i = 0; i < 3; i++) mapByOperation.put(i, new HashSet<>());
    }

    /** Whether somebody gave it its number, also one that equals the attribute's own. */
    private boolean mcc$given;

    void mcc$carryTo(IAttributeInstance modern) {
        if (mcc$given) modern.setBaseValue(baseValue);
        for (AttributeModifier modifier : func_111122_c()) if (modern.getModifier(modifier.getID()) == null) modern.applyModifier(modifier);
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
        if (value == this.baseValue) return;
        this.baseValue = value;
        flagForUpdate();
    }

    @Override
    /** The SRG name of {@link #getModifiersByOperation} (1.7.10's mappings name it {@code getModifiersByOperation}); shim code still calls this one. */
    public Collection<AttributeModifier> func_111130_a(int operation) {
        return getModifiersByOperation(operation);
    }

    public Collection<AttributeModifier> getModifiersByOperation(int operation) {
        return mapByOperation.get(operation); // the stored set, as in 1.7.10: mods keep and change it
    }

    @Override
    public Collection<AttributeModifier> func_111122_c() {
        Collection<AttributeModifier> out = new LinkedHashSet<>(); // of the three sets, as 1.7.10: what a mod took out of one is gone
        for (int op = 0; op < 3; op++) out.addAll(mapByOperation.get(op));
        return out;
    }

    @Override
    public AttributeModifier getModifier(UUID id) {
        return mapByUUID.get(id);
    }

    @Override
    public void applyModifier(AttributeModifier modifier) {
        if (mapByUUID.containsKey(modifier.getID())) throw new IllegalArgumentException("Modifier is already applied on this attribute!");
        mapByName.computeIfAbsent(modifier.getName(), k -> new HashSet<>()).add(modifier);
        mapByOperation.computeIfAbsent(modifier.getOperation(), k -> new HashSet<>()).add(modifier);
        mapByUUID.put(modifier.getID(), modifier);
        flagForUpdate();
    }

    /** 1.7.10: marks the cached value stale and queues this instance for the next attribute sync. */
    protected void flagForUpdate() {
        this.needsUpdate = true;
        this.attributeMap.addInstanceToUpdate(this);
        if (mcc$reach) mcc$applyReach();
    }

    private static final net.minecraft.resources.ResourceLocation MCC_REACH = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_reach_attribute");
    /** 1.7.10's server-side block reach (Forge's ItemInWorldManager.blockReachDistance default). */
    private static final double MCC_LEGACY_REACH = 5.0D;
    private final boolean mcc$reach;

    /** A mod's own reach attribute ("generic.reachDistance", "&lt;mod&gt;.reachDistance"): its value was the player's block reach. */
    private static boolean mcc$isReach(IAttribute attribute) {
        String name = attribute == null ? null : attribute.getAttributeUnlocalizedName();
        return name != null && name.toLowerCase(java.util.Locale.ROOT).endsWith("reachdistance");
    }

    /**
     * Mods that moved the block reach into an attribute of their own read it back from their hooks in Forge's reach getters; 1.21 reads
     * its own attribute: the difference from 1.7.10's reach becomes a modifier of the player's block interaction range (server side, synced
     * to the client by 1.21).
     */
    private void mcc$applyReach() {
        net.minecraft.world.entity.LivingEntity owner = attributeMap.mcc$owner();
        if (!(owner instanceof net.minecraft.world.entity.player.Player player) || player.level().isClientSide) return;
        var range = player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_INTERACTION_RANGE);
        if (range == null) return;
        double extra = getAttributeValue() - MCC_LEGACY_REACH;
        range.removeModifier(MCC_REACH);
        if (Math.abs(extra) > 1.0E-6D) range.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(MCC_REACH, extra,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
    }

    @Override
    public void removeModifier(AttributeModifier modifier) {
        for (int op = 0; op < 3; op++) {
            Set<AttributeModifier> set = mapByOperation.get(op);
            if (set != null) set.remove(modifier);
        }
        Set<AttributeModifier> named = mapByName.get(modifier.getName());
        if (named != null) {
            named.remove(modifier);
            if (named.isEmpty()) mapByName.remove(modifier.getName());
        }
        mapByUUID.remove(modifier.getID());
        flagForUpdate();
    }

    @Override
    public void removeAllModifiers() {
        for (AttributeModifier m : func_111122_c()) removeModifier(m);
    }

    @Override
    public double getAttributeValue() {
        if (needsUpdate) {
            cachedValue = computeValue();
            needsUpdate = false;
        }
        return cachedValue;
    }

    /** 1.7.10 order: additions, then multiples of the base, then multiples of the running total; then clamped. */
    private double computeValue() {
        double v = baseValue;
        for (AttributeModifier m : func_111130_a(0)) v += m.getAmount();
        double total = v;
        for (AttributeModifier m : func_111130_a(1)) total += v * m.getAmount();
        for (AttributeModifier m : func_111130_a(2)) total *= 1.0 + m.getAmount();
        // Synthesized attribute constants have no range to clamp to.
        return genericAttribute.getAttributeUnlocalizedName() == null ? total : genericAttribute.clampValue(total);
    }
}
