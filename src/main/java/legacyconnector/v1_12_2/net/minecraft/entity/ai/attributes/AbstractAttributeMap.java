package legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes;

import com.google.common.collect.Multimap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.entity.LivingEntity;

/**
 * The attributes of one entity. Attributes with a modern counterpart (max health, speed, armor, ...) resolve to the modern entity's
 * real attribute instance; mod attributes are kept here.
 */
public abstract class AbstractAttributeMap {
    protected final Map<IAttribute, IAttributeInstance> attributes = new LinkedHashMap<>();
    protected final Map<String, IAttributeInstance> attributesByName = new LinkedHashMap<>();
    private java.util.function.Supplier<LivingEntity> mcc$entity = () -> null;

    public void mcc$bind(java.util.function.Supplier<LivingEntity> entity) {
        this.mcc$entity = entity;
    }

    /** The modern entity these attributes belong to, or null. */
    public LivingEntity mcc$living() {
        return mcc$entity.get();
    }

    /** The view of the modern instance for a vanilla attribute, or null. */
    protected IAttributeInstance mcc$modernInstance(IAttribute attribute) {
        LivingEntity l = mcc$entity.get();
        if (l == null || attribute == null) return null;
        if (attribute instanceof RangedAttribute ranged) ranged.mcc$carryLimits();
        var holder = attribute.mcc$modern();
        if (holder == null) return null;
        var instance = l.getAttribute(holder);
        return instance == null ? null : new org.kylebeep.legacyconnector.v1_12_2.entity.AttributeView1122(attribute, instance);
    }

    public IAttributeInstance getAttributeInstance(IAttribute attribute) {
        if (attribute == null) return null;
        IAttributeInstance modern = mcc$modernInstance(attribute);
        if (modern != null) return modern;
        IAttributeInstance local = attributes.get(attribute);
        if (local == null) local = attributesByName.get(attribute.getName());
        return local;
    }

    public IAttributeInstance getAttributeInstanceByName(String name) {
        IAttributeInstance local = attributesByName.get(name);
        if (local != null && local.getAttribute().mcc$modern() == null) return local;
        IAttribute vanilla = legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.mcc$byName(name);
        if (vanilla == null && local != null) vanilla = local.getAttribute();
        if (vanilla != null) {
            IAttributeInstance modern = mcc$modernInstance(vanilla);
            if (modern != null) return modern;
        }
        return local;
    }

    public IAttributeInstance registerAttribute(IAttribute attribute) {
        if (attribute == null) return null;
        mcc$hold(attribute);
        IAttributeInstance modern = mcc$modernInstance(attribute);
        return modern != null ? modern : attributesByName.get(attribute.getName());
    }

    /** {@link #registerAttribute} for the game's own classes, which drop its answer: no view is made for it. A map class of a mod is asked as ever. */
    public final void mcc$register(IAttribute attribute) {
        if (getClass() != AttributeMap.class) {
            registerAttribute(attribute);
            return;
        }
        mcc$hold(attribute);
        // the modern entity makes its instance when it is first asked for one
        LivingEntity l = mcc$entity.get();
        if (l != null && attribute.mcc$modern() != null) l.getAttribute(attribute.mcc$modern());
    }

    private void mcc$hold(IAttribute attribute) {
        if (attributesByName.containsKey(attribute.getName())) return;
        IAttributeInstance instance = createInstance(attribute);
        attributes.put(attribute, instance);
        attributesByName.put(attribute.getName(), instance);
        for (IAttribute parent = attribute.getParent(); parent != null; parent = parent.getParent()) {
            attributes.putIfAbsent(parent, instance);
        }
    }

    protected abstract IAttributeInstance createInstance(IAttribute attribute);

    public Collection<IAttributeInstance> getAllAttributes() {
        Collection<IAttributeInstance> out = new ArrayList<>();
        for (IAttributeInstance local : attributesByName.values()) {
            IAttributeInstance modern = mcc$modernInstance(local.getAttribute());
            out.add(modern != null ? modern : local);
        }
        // a view of a vanilla mob registered none itself: those its modern entity has
        for (IAttribute vanilla : legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.mcc$vanilla()) {
            IAttributeInstance modern = attributesByName.containsKey(vanilla.getName()) ? null : mcc$modernInstance(vanilla);
            if (modern != null) out.add(modern);
        }
        return out;
    }

    /** The game's entity has come: the numbers a mod gave before go over to it, but for the modifiers in {@code not}. */
    public final void mcc$carry(java.util.Set<java.util.UUID> not) {
        for (IAttributeInstance local : attributesByName.values()) {
            IAttributeInstance modern = mcc$modernInstance(local.getAttribute());
            if (modern != null && local instanceof ModifiableAttributeInstance own) own.mcc$carryTo(modern, not);
        }
    }

    /** The instances only this map holds, by name: the modern entity has no such attribute and does not save it. */
    public Map<String, IAttributeInstance> mcc$held() {
        Map<String, IAttributeInstance> out = new LinkedHashMap<>();
        attributesByName.forEach((name, i) -> {
            if (mcc$modernInstance(i.getAttribute()) == null) out.put(name, i);
        });
        return out;
    }

    public void onAttributeModified(IAttributeInstance instance) {
    }

    public void removeAttributeModifiers(Multimap<String, AttributeModifier> modifiers) {
        for (var e : modifiers.entries()) {
            IAttributeInstance i = getAttributeInstanceByName(e.getKey());
            if (i != null) i.removeModifier(e.getValue());
        }
    }

    public void applyAttributeModifiers(Multimap<String, AttributeModifier> modifiers) {
        for (var e : modifiers.entries()) {
            IAttributeInstance i = getAttributeInstanceByName(e.getKey());
            if (i != null) {
                i.removeModifier(e.getValue());
                i.applyModifier(e.getValue());
            }
        }
    }
}
