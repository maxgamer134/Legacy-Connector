package legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes;

import com.google.common.collect.Multimap;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.entity.LivingEntity;

/**
 * Legacy attribute map of one entity. Attributes with a modern counterpart (max health, speed, ...) resolve to the
 * modern entity's real attribute instance; others are kept here.
 */
public abstract class BaseAttributeMap {
    protected final Map<IAttribute, IAttributeInstance> attributes = new LinkedHashMap<>();
    /** Asked in any case of letters. */
    @SuppressWarnings("unchecked")
    protected final Map<String, IAttributeInstance> attributesByName = new legacyconnector.v1_7_10.net.minecraft.server.management.LowerStringMap();
    /** Registered attributes that the modern entity holds, by name: a horse's jump strength, which every living entity has today. */
    private final Map<String, IAttribute> mcc$held = new java.util.HashMap<>();
    private java.util.function.Supplier<LivingEntity> mcc$entity = () -> null;

    public void mcc$bind(java.util.function.Supplier<LivingEntity> entity) {
        this.mcc$entity = entity;
    }

    /** The modern entity this map belongs to, or null. */
    public LivingEntity mcc$owner() {
        return mcc$entity.get();
    }

    /** The game's entity has come: the numbers a mod gave before go over to it, and it is asked from now on. */
    public void mcc$carry() {
        for (var it = attributes.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            IAttributeInstance modern = SharedMonsterAttributes.mcc$instance(mcc$entity.get(), e.getKey());
            if (modern == null) continue;
            String name = e.getKey().getAttributeUnlocalizedName();
            if (e.getValue() instanceof ModifiableAttributeInstance own) own.mcc$carryTo(modern);
            it.remove();
            attributesByName.remove(name);
            mcc$held.put(name, e.getKey());
        }
    }

    /** The way back: the game's entity goes, its numbers stay here. */
    public void mcc$back() {
        for (var it = mcc$held.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            IAttributeInstance modern = SharedMonsterAttributes.mcc$instance(mcc$entity.get(), e.getValue());
            if (modern == null || e.getKey() == null) continue;
            var own = new ModifiableAttributeInstance(this, e.getValue());
            own.setBaseValue(modern.getBaseValue());
            for (AttributeModifier modifier : modern.func_111122_c()) if (own.getModifier(modifier.getID()) == null) own.applyModifier(modifier);
            attributes.put(e.getValue(), own);
            attributesByName.put(e.getKey(), own);
            it.remove();
        }
    }

    /** 1.7.10 hook: an instance changed; the server-side map queues it for the next sync. */
    public void addInstanceToUpdate(ModifiableAttributeInstance instance) {
    }

    public IAttributeInstance getAttributeInstance(IAttribute attribute) {
        if (attribute == null) return null;
        IAttributeInstance modern = SharedMonsterAttributes.mcc$instance(mcc$entity.get(), attribute);
        if (modern != null) return modern;
        IAttributeInstance local = attributes.get(attribute);
        // Vanilla attribute constants the shim only synthesizes (no name; e.g. zombie reinforcements) were always
        // registered by their vanilla class: give them an instance instead of null.
        if (local == null && attribute.getAttributeUnlocalizedName() == null) local = registerAttribute(attribute);
        return local;
    }

    public IAttributeInstance getAttributeInstanceByName(String name) {
        IAttribute vanilla = SharedMonsterAttributes.mcc$byName(name);
        if (vanilla == null) vanilla = mcc$held.get(name);
        if (vanilla != null) {
            IAttributeInstance modern = SharedMonsterAttributes.mcc$instance(mcc$entity.get(), vanilla);
            if (modern != null) return modern;
        }
        return attributesByName.get(name);
    }

    /** 1.6.4's name of the registration. */
    public IAttributeInstance func_111150_b(IAttribute attribute) {
        return registerAttribute(attribute);
    }

    public IAttributeInstance registerAttribute(IAttribute attribute) {
        IAttributeInstance existing = SharedMonsterAttributes.mcc$instance(mcc$entity.get(), attribute);
        if (existing != null) mcc$held.put(attribute.getAttributeUnlocalizedName(), attribute);
        else existing = attributes.get(attribute);
        if (existing != null) return existing;
        IAttributeInstance instance = new ModifiableAttributeInstance(this, attribute);
        attributes.put(attribute, instance);
        if (attribute.getAttributeUnlocalizedName() != null) attributesByName.put(attribute.getAttributeUnlocalizedName(), instance);
        return instance;
    }

    /** Registers an instance a mod built itself (by its attribute and, when it has one, its name). */
    public void addAttributeInstance(ModifiableAttributeInstance instance) {
        if (instance == null) return;
        IAttribute attribute = instance.getAttribute();
        attributes.put(attribute, instance);
        if (attribute.getAttributeUnlocalizedName() != null) attributesByName.put(attribute.getAttributeUnlocalizedName(), instance);
    }

    public Collection<IAttributeInstance> getAllAttributes() {
        Collection<IAttributeInstance> out = new ArrayList<>(attributes.values());
        for (IAttribute a : SharedMonsterAttributes.mcc$vanilla()) {
            IAttributeInstance modern = SharedMonsterAttributes.mcc$instance(mcc$entity.get(), a);
            if (modern != null) out.add(modern);
        }
        return out;
    }

    /** The instances only this map holds, by name: the modern entity has no such attribute and does not save it. */
    public Map<String, IAttributeInstance> mcc$held() {
        Map<String, IAttributeInstance> out = new LinkedHashMap<>();
        attributesByName.forEach((name, i) -> {
            if (SharedMonsterAttributes.mcc$instance(mcc$entity.get(), i.getAttribute()) == null) out.put(name, i);
        });
        return out;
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
