package org.kylebeep.legacyconnector.v1_12_2.entity;

import java.util.Collection;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttributeInstance;

/** A legacy instance over a modern one; modifiers keep their legacy identity by the UUID inside the modern modifier id. */
public final class AttributeView1122 extends legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.ModifiableAttributeInstance {
    private final IAttribute attribute;
    private final net.minecraft.world.entity.ai.attributes.AttributeInstance modern;
    /** The player's reach, which Forge counted half a block longer. */
    private final boolean reach;

    public AttributeView1122(IAttribute attribute, net.minecraft.world.entity.ai.attributes.AttributeInstance modern) {
        // a ModifiableAttributeInstance (1.12's AttributeMap hands those out) whose state is all the modern instance's
        super(null, attribute);
        this.attribute = attribute;
        this.modern = modern;
        this.reach = org.kylebeep.legacyconnector.core.host.BlockReach.is(modern);
    }

    private static net.minecraft.resources.ResourceLocation id(UUID id) {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "modifier/" + id);
    }

    private static final UUID BASE_ATTACK_DAMAGE = UUID.fromString("CB3F55D3-645C-4F38-A497-9C13A33DB5CF");
    private static final UUID BASE_ATTACK_SPEED = UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3");

    /**
     * The legacy UUID a modern modifier id stands for: the id of a legacy modifier ("modifier/uuid", with a "/slot" suffix when it came from an
     * item's attribute modifiers) and the vanilla base attack damage/speed ids the item adapter maps the legacy weapon UUIDs to. Mods compare it
     * (TF2 skips the weapon's own attack speed modifier by UUID: with another id every rocket launcher's fire rate came out negative).
     */
    static UUID uuidOf(net.minecraft.resources.ResourceLocation id) {
        String path = id.getPath();
        if (id.getNamespace().equals("minecraft")) {
            if (path.equals("base_attack_damage")) return BASE_ATTACK_DAMAGE;
            if (path.equals("base_attack_speed")) return BASE_ATTACK_SPEED;
        }
        try {
            if (path.startsWith("modifier/")) return UUID.fromString(path.substring(9, Math.min(path.length(), 9 + 36)));
        } catch (IllegalArgumentException | StringIndexOutOfBoundsException e) {
            // not a legacy id
        }
        return UUID.nameUUIDFromBytes(id.toString().getBytes());
    }

    /**
     * Remembers the modern modifier and whether it is saved: a mod that takes an item's modifier off for one attack and puts it back gave it
     * a second, permanent id, and the weapon's speed penalty stayed on the player.
     */
    private AttributeModifier legacy(net.minecraft.world.entity.ai.attributes.AttributeModifier m) {
        return new AttributeModifier(uuidOf(m.id()), m.id().toString(), m.amount(), m.operation().ordinal())
                .mcc$readFrom(m, ModernAccess1122.isPermanent(modern, m.id()));
    }

    /**
     * Takes off the copies an older version of this layer left on a saved player. A mod that took the held weapon's modifier off for one attack and put
     * it back got a second, permanent one, under the UUID this layer had shown for the weapon's: made from the modern id's name, later 1.12's own for a
     * weapon. No 1.12.2 mod could have either as its own: 1.12 had no such ids, and the weapon UUIDs belong to whatever is held, which puts its own on.
     */
    public static int removeStrayCopies(net.minecraft.world.entity.LivingEntity entity) {
        int removed = 0;
        for (var attribute : java.util.List.of(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED, net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)) {
            var instance = entity.getAttribute(attribute);
            if (instance == null) continue;
            for (var m : java.util.List.copyOf(instance.getModifiers())) {
                if (!STRAYS.contains(m.id()) || !ModernAccess1122.isPermanent(instance, m.id())) continue;
                instance.removeModifier(m.id());
                removed++;
            }
        }
        return removed;
    }

    private static final java.util.Set<net.minecraft.resources.ResourceLocation> STRAYS = java.util.Set.of(id(BASE_ATTACK_DAMAGE), id(BASE_ATTACK_SPEED),
            id(UUID.nameUUIDFromBytes("minecraft:base_attack_damage".getBytes())), id(UUID.nameUUIDFromBytes("minecraft:base_attack_speed".getBytes())));

    /** The applied modern modifier standing for this legacy UUID (own id first, then item-sourced ids), or null. */
    private net.minecraft.world.entity.ai.attributes.AttributeModifier find(UUID id) {
        var exact = modern.getModifier(id(id));
        if (exact != null) return exact;
        for (var m : modern.getModifiers()) if (uuidOf(m.id()).equals(id)) return m;
        return null;
    }

    @Override
    protected void flagForUpdate() {
    }

    @Override
    public IAttribute getAttribute() {
        return attribute;
    }

    @Override
    public double getBaseValue() {
        return reach ? org.kylebeep.legacyconnector.core.host.BlockReach.base(modern) : modern.getBaseValue();
    }

    @Override
    public void setBaseValue(double value) {
        if (reach) org.kylebeep.legacyconnector.core.host.BlockReach.setBase(modern, value);
        else org.kylebeep.legacyconnector.core.ModBaseValues.set(modern, value);
    }

    /** A live set, as 1.12's stored one: clearing it takes those modifiers off (mods set a base value that way). */
    @Override
    public Collection<AttributeModifier> getModifiersByOperation(int operation) {
        if (operation < 0 || operation > 2) return null;
        var op = net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.values()[operation];
        return new java.util.AbstractSet<>() {
            private java.util.List<net.minecraft.world.entity.ai.attributes.AttributeModifier> now() {
                return modern.getModifiers().stream().filter(m -> m.operation() == op && !(reach && org.kylebeep.legacyconnector.core.host.BlockReach.hidden(m))).toList();
            }

            @Override
            public java.util.Iterator<AttributeModifier> iterator() {
                var walk = now().iterator();
                return new java.util.Iterator<>() {
                    private net.minecraft.world.entity.ai.attributes.AttributeModifier last;

                    @Override
                    public boolean hasNext() {
                        return walk.hasNext();
                    }

                    @Override
                    public AttributeModifier next() {
                        last = walk.next();
                        return legacy(last);
                    }

                    @Override
                    public void remove() {
                        if (last == null) throw new IllegalStateException();
                        take(uuidOf(last.id()), last);
                        last = null;
                    }
                };
            }

            @Override
            public int size() {
                return now().size();
            }

            @Override
            public boolean add(AttributeModifier modifier) {
                if (modifier == null || modifier.getOperation() != operation || hasModifier(modifier)) return false;
                applyModifier(modifier);
                return true;
            }
        };
    }

    @Override
    public Collection<AttributeModifier> getModifiers() {
        Collection<AttributeModifier> out = new java.util.LinkedHashSet<>();
        for (var m : modern.getModifiers()) if (!(reach && org.kylebeep.legacyconnector.core.host.BlockReach.hidden(m))) out.add(legacy(m));
        return out;
    }

    @Override
    public boolean hasModifier(AttributeModifier modifier) {
        return modifier != null && find(modifier.getID()) != null;
    }

    @Override
    public AttributeModifier getModifier(UUID id) {
        var m = find(id);
        return m == null ? null : legacy(m);
    }

    /** 1.12 threw when the modifier was already applied; mods guard with hasModifier, so a repeat is ignored here. */
    @Override
    public void applyModifier(AttributeModifier modifier) {
        if (modifier == null || hasModifier(modifier)) return;
        // a modifier the mod took off that was not its own (the held weapon's attack speed): put the original back, under its own id and as
        // transient as it was, not as a permanent copy that outlives the item (ItemGreatsword removes and re-applies them around a swing)
        var taken = takenOff(modifier.getID());
        if (taken != null && taken.operation().ordinal() == modifier.getOperation() && taken.amount() == modifier.getAmount()) {
            modern.addTransientModifier(taken);
            return;
        }
        if (modifier.isSaved()) modern.addPermanentModifier(modifier.mcc$modern());
        else modern.addTransientModifier(modifier.mcc$modern());
    }

    @Override
    public void removeModifier(AttributeModifier modifier) {
        if (modifier != null) removeModifier(modifier.getID());
    }

    @Override
    public void removeModifier(UUID id) {
        var m = find(id);
        if (m != null) take(id, m);
    }

    private void take(UUID id, net.minecraft.world.entity.ai.attributes.AttributeModifier m) {
        modern.removeModifier(m.id());
        if (!m.id().getNamespace().equals("legacyconnector") && !m.id().getPath().startsWith("modifier/")) {
            synchronized (TAKEN) {
                TAKEN.computeIfAbsent(modern, k -> new java.util.HashMap<>()).put(id, m);
            }
        }
    }

    /** Modifiers of other origin the mod removed, per modern instance, kept to be put back by {@link #applyModifier}. */
    private static final java.util.Map<net.minecraft.world.entity.ai.attributes.AttributeInstance, java.util.Map<UUID, net.minecraft.world.entity.ai.attributes.AttributeModifier>> TAKEN =
            new java.util.WeakHashMap<>();

    private net.minecraft.world.entity.ai.attributes.AttributeModifier takenOff(UUID id) {
        synchronized (TAKEN) {
            var map = TAKEN.get(modern);
            return map == null ? null : map.remove(id);
        }
    }

    @Override
    public void removeAllModifiers() {
        if (reach) org.kylebeep.legacyconnector.core.host.BlockReach.removeModifiers(modern);
        else modern.removeModifiers();
    }

    @Override
    public double getAttributeValue() {
        return reach ? org.kylebeep.legacyconnector.core.host.BlockReach.value(modern) : modern.getValue();
    }
}
