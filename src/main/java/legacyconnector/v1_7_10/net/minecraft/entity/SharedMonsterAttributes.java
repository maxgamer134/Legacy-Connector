package legacyconnector.v1_7_10.net.minecraft.entity;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.BaseAttributeMap;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttribute;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.IAttributeInstance;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.RangedAttribute;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** The 1.7.10 shared attributes, each backed by its modern counterpart on modern living entities. */
public class SharedMonsterAttributes {
    public static final IAttribute maxHealth = new RangedAttribute("generic.maxHealth", 20.0, 0.0, Double.MAX_VALUE).setDescription("Max Health").setShouldWatch(true);
    public static final IAttribute followRange = new RangedAttribute("generic.followRange", 32.0, 0.0, 2048.0).setDescription("Follow Range");
    public static final IAttribute knockbackResistance = new RangedAttribute("generic.knockbackResistance", 0.0, 0.0, 1.0).setDescription("Knockback Resistance");
    public static final IAttribute movementSpeed = new RangedAttribute("generic.movementSpeed", 0.699999988079071, 0.0, Double.MAX_VALUE).setDescription("Movement Speed").setShouldWatch(true);
    public static final IAttribute attackDamage = new RangedAttribute("generic.attackDamage", 2.0, 0.0, Double.MAX_VALUE);

    public static NBTTagList writeBaseAttributeMapToNBT(BaseAttributeMap map) {
        NBTTagList list = new NBTTagList();
        for (IAttributeInstance i : map.getAllAttributes()) list.appendTag(writeAttributeInstanceToNBT(i));
        return list;
    }

    /** The same for some of them. */
    static NBTTagList mcc$write(Collection<IAttributeInstance> instances) {
        NBTTagList list = new NBTTagList();
        for (IAttributeInstance i : instances) list.appendTag(writeAttributeInstanceToNBT(i));
        return list;
    }

    private static NBTTagCompound writeAttributeInstanceToNBT(IAttributeInstance instance) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Name", instance.getAttribute().getAttributeUnlocalizedName());
        tag.setDouble("Base", instance.getBaseValue());
        NBTTagList mods = new NBTTagList();
        for (AttributeModifier m : instance.func_111122_c()) if (m.isSaved()) mods.appendTag(writeAttributeModifierToNBT(m));
        if (mods.tagCount() > 0) tag.setTag("Modifiers", mods);
        return tag;
    }

    private static NBTTagCompound writeAttributeModifierToNBT(AttributeModifier m) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("Name", m.getName());
        tag.setDouble("Amount", m.getAmount());
        tag.setInteger("Operation", m.getOperation());
        tag.setLong("UUIDMost", m.getID().getMostSignificantBits());
        tag.setLong("UUIDLeast", m.getID().getLeastSignificantBits());
        return tag;
    }

    public static void func_151475_a(BaseAttributeMap map, NBTTagList list) {
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            IAttributeInstance instance = map.getAttributeInstanceByName(tag.getString("Name"));
            if (instance == null) continue;
            instance.setBaseValue(tag.getDouble("Base"));
            if (tag.hasKey("Modifiers")) {
                NBTTagList mods = tag.getTagList("Modifiers", 10);
                for (int j = 0; j < mods.tagCount(); j++) {
                    AttributeModifier m = readAttributeModifierFromNBT(mods.getCompoundTagAt(j));
                    AttributeModifier old = instance.getModifier(m.getID());
                    if (old != null) instance.removeModifier(old);
                    instance.applyModifier(m);
                }
            }
        }
    }

    public static AttributeModifier readAttributeModifierFromNBT(NBTTagCompound tag) {
        UUID id = new UUID(tag.getLong("UUIDMost"), tag.getLong("UUIDLeast"));
        return new AttributeModifier(id, tag.getString("Name"), tag.getDouble("Amount"), tag.getInteger("Operation"))
                .mcc$readFrom(org.kylebeep.legacyconnector.core.SavedLiving.modifier(id, tag.getString("Name")));
    }

    // ------------------------------------------------------------------ modern backing

    public static List<IAttribute> mcc$vanilla() {
        return List.of(maxHealth, followRange, knockbackResistance, movementSpeed, attackDamage);
    }

    /** After the mods have loaded: the limits they changed, before the first mob is made. */
    public static void mcc$carryLimits() {
        for (IAttribute a : mcc$vanilla()) if (a instanceof RangedAttribute ranged) ranged.mcc$carryLimits();
    }

    public static IAttribute mcc$byName(String name) {
        for (IAttribute a : mcc$vanilla()) if (a.getAttributeUnlocalizedName().equals(name)) return a;
        return null;
    }

    public static Holder<Attribute> mcc$modern(IAttribute attribute) {
        return mcc$named(attribute.getAttributeUnlocalizedName());
    }

    /** The game's attribute of an old name, or null (a mod's own). */
    public static Holder<Attribute> mcc$named(String name) {
        if (name == null) return null;
        return switch (name) {
            case "generic.maxHealth" -> Attributes.MAX_HEALTH;
            case "generic.followRange" -> Attributes.FOLLOW_RANGE;
            case "generic.knockbackResistance" -> Attributes.KNOCKBACK_RESISTANCE;
            case "generic.movementSpeed" -> Attributes.MOVEMENT_SPEED;
            case "generic.attackDamage" -> Attributes.ATTACK_DAMAGE;
            case "horse.jumpStrength" -> Attributes.JUMP_STRENGTH;
            case "zombie.spawnReinforcements" -> Attributes.SPAWN_REINFORCEMENTS_CHANCE;
            default -> null;
        };
    }

    /** Legacy view of the modern instance of a vanilla attribute, or null. */
    public static IAttributeInstance mcc$instance(LivingEntity entity, IAttribute attribute) {
        if (entity == null) return null;
        Holder<Attribute> holder = mcc$modern(attribute);
        if (holder == null) return null;
        if (attribute instanceof RangedAttribute ranged) ranged.mcc$carryLimits();
        AttributeInstance instance = entity.getAttribute(holder);
        if (instance == null) return null;
        if (entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyLivingHost && (holder == Attributes.MAX_HEALTH || holder == Attributes.ATTACK_DAMAGE)
                && (Object) instance instanceof org.kylebeep.legacyconnector.core.UncappedAttribute uncapped) { // unit tests run without the mixin
            uncapped.legacyconnector$uncap(); // 1.7.10 had no upper limit here
        }
        return new ModernInstance(attribute, instance);
    }

    private record ModernInstance(IAttribute attribute, AttributeInstance modern) implements IAttributeInstance {
        @Override
        public IAttribute getAttribute() {
            return attribute;
        }

        @Override
        public double getBaseValue() {
            return modern.getBaseValue();
        }

        @Override
        public void setBaseValue(double value) {
            org.kylebeep.legacyconnector.core.ModBaseValues.set(modern, value);
        }

        @Override
        public Collection<AttributeModifier> getModifiersByOperation(int operation) {
            if (operation < 0 || operation > 2) return null;
            // a live set, as 1.7.10's stored one: a mod that changes it changes the modifiers
            return new java.util.AbstractSet<>() {
                private java.util.List<net.minecraft.world.entity.ai.attributes.AttributeModifier> now() {
                    return modern.getModifiers().stream().filter(m -> m.operation().id() == operation).toList();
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
                            return wrap(last);
                        }

                        @Override
                        public void remove() {
                            if (last == null) throw new IllegalStateException();
                            modern.removeModifier(last.id());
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
                    if (modifier.getOperation() != operation || find(modifier.getID()) != null) return false;
                    applyModifier(modifier);
                    return true;
                }
            };
        }

        @Override
        public Collection<AttributeModifier> func_111122_c() {
            Collection<AttributeModifier> out = new java.util.LinkedHashSet<>();
            for (var m : modern.getModifiers()) out.add(wrap(m));
            return out;
        }

        @Override
        public AttributeModifier getModifier(UUID id) {
            var m = find(id);
            return m == null ? null : wrap(m);
        }

        /** Unsaved ones (equipment) say so: they are not written to an entity's tag. */
        private AttributeModifier wrap(net.minecraft.world.entity.ai.attributes.AttributeModifier m) {
            return AttributeModifier.mcc$wrap(m).setSaved(org.kylebeep.legacyconnector.v1_12_2.entity.ModernAccess1122.isPermanent(modern, m.id()));
        }

        /** By the id of a mod's modifier, else the game's own one that this id was made up for. */
        private net.minecraft.world.entity.ai.attributes.AttributeModifier find(UUID id) {
            var own = modern.getModifier(AttributeModifier.mcc$id(id));
            if (own != null) return own;
            for (var m : modern.getModifiers()) if (AttributeModifier.mcc$wrap(m).getID().equals(id)) return m;
            return null;
        }

        @Override
        public void applyModifier(AttributeModifier modifier) {
            if (find(modifier.getID()) != null)
                throw new IllegalArgumentException("Modifier is already applied on this attribute!");
            if (modifier.isSaved()) modern.addPermanentModifier(modifier.mcc$modern());
            else modern.addTransientModifier(modifier.mcc$modern());
        }

        @Override
        public void removeModifier(AttributeModifier modifier) {
            var m = find(modifier.getID());
            if (m != null) modern.removeModifier(m.id());
        }

        @Override
        public void removeAllModifiers() {
            modern.removeModifiers();
        }

        @Override
        public double getAttributeValue() {
            return modern.getValue();
        }
    }
}
