package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import com.google.common.collect.MapMaker;
import com.google.common.collect.Multimap;
import io.redspace.ironsspellbooks.api.item.UpgradeData;
import io.redspace.ironsspellbooks.api.item.weapons.ExtendedSwordItem;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.ISpellContainerMutable;
import io.redspace.ironsspellbooks.api.spells.SchoolType;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.api.spells.SpellSlot;
import io.redspace.ironsspellbooks.api.util.Utils;
import io.redspace.ironsspellbooks.effect.OakskinEffect;
import io.redspace.ironsspellbooks.item.ArchevokerLogbookItem;
import io.redspace.ironsspellbooks.item.armor.UpgradeOrbType;
import io.redspace.ironsspellbooks.item.curios.CurioBaseItem;
import io.redspace.ironsspellbooks.item.weapons.AttributeContainer;
import io.redspace.ironsspellbooks.item.weapons.IronsWeaponTier;
import io.redspace.ironsspellbooks.item.weapons.StaffTier;
import io.redspace.ironsspellbooks.registries.ComponentRegistry;
import io.redspace.ironsspellbooks.render.CinderousRarity;
import io.redspace.ironsspellbooks.util.UpgradeUtils;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LateHolder;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistryWrapper;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ApiCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyMobType;

/**
 * Iron's Spells 'n Spellbooks 1.20.1 to 1.21.1 (the library is bridged: its 1.21.1 build is loaded, wiki Bridges). Calls and constructors add-ons use that the
 * 1.21.1 build changed ({@code lib-calls.tsv}, {@code lib-fields.tsv}); the classes it dropped are the other files of this package
 * ({@code lib-classes.tsv}).
 */
public final class IronsSpellsCompat {
    private IronsSpellsCompat() {}

    // ---- registry entries: suppliers and lazy optionals became holders

    public static Holder<Attribute> attribute(Supplier<?> supplier) {
        return holder(BuiltInRegistries.ATTRIBUTE, supplier);
    }

    public static Holder<Attribute> attribute(LazyOptional<?> optional) {
        return holder(BuiltInRegistries.ATTRIBUTE, supplier(optional));
    }

    public static Holder<SoundEvent> sound(Supplier<?> supplier) {
        return holder(BuiltInRegistries.SOUND_EVENT, supplier);
    }

    public static Holder<SoundEvent> sound(LazyOptional<?> optional) {
        return holder(BuiltInRegistries.SOUND_EVENT, supplier(optional));
    }

    /** What a projectile's {@code getImpactSound()} answered: a holder, a supplier, or (older add-ons) the event itself. */
    public static Optional<?> impactSound(Optional<?> sound) {
        return sound == null ? Optional.empty() : sound.map(s -> s instanceof SoundEvent event ? BuiltInRegistries.SOUND_EVENT.wrapAsHolder(event)
                : s instanceof Supplier<?> supplier ? sound(supplier) : s);
    }

    public static Supplier<SoundEvent> soundSupplier(Holder<SoundEvent> sound) {
        return sound::value;
    }

    public static SoundEvent soundEvent(Holder<SoundEvent> sound) {
        return sound.value();
    }

    public static Holder<Attribute> attributeHolder(Attribute attribute) {
        return BuiltInRegistries.ATTRIBUTE.wrapAsHolder(attribute);
    }

    public static Holder<Item> item(Supplier<?> supplier) {
        return holder(BuiltInRegistries.ITEM, supplier);
    }

    public static Holder<MobEffect> effect(Supplier<?> supplier) {
        return holder(BuiltInRegistries.MOB_EFFECT, supplier);
    }

    private static Supplier<?> supplier(LazyOptional<?> optional) {
        return optional == null ? null : () -> optional.resolve().orElse(null);
    }

    @SuppressWarnings("unchecked")
    static <T> Holder<T> holder(Registry<T> registry, Supplier<?> supplier) {
        if (supplier == null) return null;
        return supplier instanceof Holder<?> h ? (Holder<T>) h : new LateHolder<>(registry, (Supplier<? extends T>) supplier);
    }

    /** {@code SpellRegistry.REGISTRY} / {@code SchoolRegistry.REGISTRY}: a supplier of the Forge registry in 1.20.1, the registry itself in 1.21.1. */
    public static Supplier<?> registry(Registry<?> registry) {
        ForgeRegistryWrapper<?> forge = new ForgeRegistryWrapper<>(registry);
        return () -> forge;
    }

    /** The trial spawner sound the mod brought to 1.20.1 is vanilla's in 1.21.1. */
    public static DeferredHolder<?, ?> trialSpawnerSpawnMob() {
        return DeferredHolder.create(BuiltInRegistries.SOUND_EVENT.getResourceKey(SoundEvents.TRIAL_SPAWNER_SPAWN_MOB).orElseThrow());
    }

    public static Rarity cinderousRarity() {
        return CinderousRarity.CINDEROUS_RARITY_PROXY.getValue();
    }

    // ---- weapons: 1.20.1's items put the damage, speed and extra attributes on the main hand themselves, 1.21.1's take them with the properties

    /** {@code StaffItem} / {@code ExtendedSwordItem} / {@code MagicSwordItem} made with a damage, a speed and a map of further attributes. */
    public static Item.Properties weapon(Item.Properties properties, double damage, double speed, Map<?, ?> attributes) {
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        if (attributes != null) {
            for (Map.Entry<?, ?> e : attributes.entrySet()) b.add(attributeOf(e.getKey()), (AttributeModifier) e.getValue(), EquipmentSlotGroup.MAINHAND);
        }
        return properties.attributes(b.build());
    }

    /** A staff made with a tier only: the tier's damage, speed and attributes. */
    public static Item.Properties staff(Item.Properties properties, StaffTier tier) {
        return properties.attributes(ExtendedSwordItem.createAttributes(tier));
    }

    /** The swords made with a tier only, a {@code Tier} that is also the mod's own interface. */
    public static Item.Properties weapon(net.minecraft.world.item.Tier tier, Item.Properties properties) {
        return tier instanceof IronsWeaponTier irons ? properties.attributes(ExtendedSwordItem.createAttributes(irons)) : properties;
    }

    /** {@code ExtendedWeaponTier}: its 1.20.1 harvest level was 0 whatever the weapon. */
    public static TagKey<Block> incorrectBlocks() {
        return BlockTags.INCORRECT_FOR_WOODEN_TOOL;
    }

    @SuppressWarnings("unchecked")
    private static Holder<Attribute> attributeOf(Object key) {
        return key instanceof Attribute a ? HolderCompat.holder(a) : (Holder<Attribute>) key;
    }

    // ---- armour: the attributes come from the material in 1.20.1 and from the item's arguments in 1.21.1

    public static Holder<ArmorMaterial> armorMaterial(SpellArmorMaterial material) {
        return ArmorCompat.holder(material);
    }

    public static Item.Properties armorProperties(SpellArmorMaterial material, ArmorItem.Type type, Item.Properties properties) {
        return ArmorCompat.properties(material, type, properties);
    }

    /** The material's attributes, on every piece. The constructor's own list was not read in 1.20.1, so it stays unread. */
    public static AttributeContainer[] armorAttributes(SpellArmorMaterial material) {
        Map<Attribute, AttributeModifier> map = material.getAdditionalAttributes();
        return map == null ? new AttributeContainer[0] : containers(map.entrySet());
    }

    static AttributeContainer[] containers(Collection<? extends Map.Entry<?, ?>> entries) {
        List<AttributeContainer> out = new ArrayList<>(entries.size());
        for (Map.Entry<?, ?> e : entries) {
            AttributeModifier modifier = (AttributeModifier) e.getValue();
            out.add(new AttributeContainer(attributeOf(e.getKey()), modifier.amount(), modifier.operation()));
        }
        return out.toArray(AttributeContainer[]::new);
    }

    // ---- spell books and orbs

    /** After {@code new UniqueSpellBook(rarity, spells, slots, attributes)}: the constructor has no attributes any more. */
    public static void spellbookAttributes(Object book, Object attributes) {
        Multimap<?, ?> map = (Multimap<?, ?>) ((Supplier<?>) attributes).get();
        ((CurioBaseItem) book).withSpellbookAttributes(containers(entries(map)));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Collection<Map.Entry<?, ?>> entries(Multimap<?, ?> map) {
        return (Collection) map.entries();
    }

    public static Item.Properties orbProperties(Item.Properties properties, ResourceKey<UpgradeOrbType> type) {
        return properties.component(ComponentRegistry.UPGRADE_ORB_TYPE.get(), type);
    }

    public static Optional<ItemStack> noContainer() {
        return Optional.empty();
    }

    // ---- spell containers: 1.20.1's changed in place and wrote themselves to the stack, 1.21.1's are immutable components

    /**
     * What was added to a container the mod still holds: its next call goes on from there. Weak and by identity, so no container two stacks share may be a key:
     * 1.20.1 read a new one from the stack on every call, and {@link #container} hands out a new one too (a component is shared by all copies of a stack).
     */
    private static final Map<ISpellContainer, ISpellContainer> CHANGED = new MapMaker().weakKeys().makeMap();

    /** {@code ISpellContainer.get}: a container of the caller's own, as 1.20.1's was. */
    public static ISpellContainer container(ItemStack stack) {
        ISpellContainer stored = ISpellContainer.get(stack);
        return stored == null ? null : stored.mutableCopy().toImmutable();
    }

    /** {@code ISpellContainer.getOrCreate}: likewise. */
    public static ISpellContainer containerOrNew(ItemStack stack) {
        return ISpellContainer.getOrCreate(stack).mutableCopy().toImmutable();
    }

    /** {@code ISpellContainer.set}, with what was added to the container since the mod got it. */
    public static void setContainer(ItemStack stack, ISpellContainer container) {
        ISpellContainer.set(stack, container == null ? null : current(container));
    }

    private static ISpellContainer current(ISpellContainer container) {
        return CHANGED.getOrDefault(container, container);
    }

    public static boolean addSpell(ISpellContainer container, AbstractSpell spell, int level, boolean locked, ItemStack stack) {
        ISpellContainerMutable mutable = current(container).mutableCopy();
        if (!mutable.addSpell(spell, level, locked)) return false;
        ISpellContainer changed = mutable.toImmutable();
        CHANGED.put(container, changed);
        if (stack != null) ISpellContainer.set(stack, changed);
        return true;
    }

    /** As {@link #addSpell}, into the slot the caller names. */
    public static boolean addSpellAtIndex(ISpellContainer container, AbstractSpell spell, int level, int index, boolean locked, ItemStack stack) {
        ISpellContainerMutable mutable = current(container).mutableCopy();
        if (!mutable.addSpellAtIndex(spell, level, index, locked)) return false;
        ISpellContainer changed = mutable.toImmutable();
        CHANGED.put(container, changed);
        if (stack != null) ISpellContainer.set(stack, changed);
        return true;
    }

    /** {@code getAllSpells()} of builds before the slots were a type of their own: the spells by slot, null where none is. */
    public static SpellData[] allSpells(ISpellContainer container) {
        SpellSlot[] slots = current(container).getAllSpells();
        SpellData[] spells = new SpellData[slots.length];
        for (int i = 0; i < slots.length; i++) if (slots[i] != null) spells[i] = slots[i].spellData();
        return spells;
    }

    public static void save(ISpellContainer container, ItemStack stack) {
        if (stack != null) ISpellContainer.set(stack, current(container));
    }

    // ---- single members

    /** The fields are holders in 1.21.1 and not public; two add-ons read them through an accessor mixin. */
    public static Supplier<Attribute> powerAttribute(SchoolType school) {
        return schoolAttribute(school, "powerAttribute");
    }

    public static Supplier<Attribute> resistanceAttribute(SchoolType school) {
        return schoolAttribute(school, "resistanceAttribute");
    }

    @SuppressWarnings("unchecked")
    private static Supplier<Attribute> schoolAttribute(SchoolType school, String field) {
        try {
            Field f = SchoolType.class.getDeclaredField(field);
            f.setAccessible(true);
            Holder<Attribute> holder = (Holder<Attribute>) f.get(school);
            return holder instanceof Supplier<?> s ? (Supplier<Attribute>) s : holder::value;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("SchoolType." + field, e);
        }
    }

    public static Entity[] entities(LivingEntity[] entities) {
        return entities;
    }

    public static MobEffectInstance addEffectStack(LivingEntity entity, Supplier<?> effect, int duration, int amplifier) {
        return Utils.addEffectStack(entity, effect(effect), duration, amplifier);
    }

    /** Without the entity, whose spell power now scales it. */
    public static float oakskinReduction(int level) {
        return OakskinEffect.getReductionAmount(level, null);
    }

    /** The owner goals take a supplier. */
    public static Supplier<Entity> owner(OwnerGetter getter) {
        return getter::get;
    }

    /** The logbook's pages are the item's default component in 1.21.1; a stack that lost them gets them back. */
    public static void setupLogbook(ArchevokerLogbookItem item, ItemStack stack) {
        var pages = item.components().get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (pages != null) stack.set(DataComponents.WRITTEN_BOOK_CONTENT, pages);
    }

    /** {@code UpgradeUtils.handleAttributeEvent}: raw attributes and the slot's UUID in 1.20.1, holders and the slot's name in 1.21.1. */
    public static void handleAttributeEvent(Multimap<?, ?> attributes, UpgradeData upgrades, BiConsumer<Attribute, AttributeModifier> add,
            BiConsumer<Attribute, AttributeModifier> remove, Optional<UUID> slot) {
        List<ItemAttributeModifiers.Entry> entries = new ArrayList<>();
        for (Map.Entry<?, ?> e : entries(attributes)) {
            entries.add(new ItemAttributeModifiers.Entry(attributeOf(e.getKey()), (AttributeModifier) e.getValue(), EquipmentSlotGroup.ANY));
        }
        UpgradeUtils.handleAttributeEvent(entries, upgrades, (attribute, modifier) -> add.accept(attribute.value(), modifier),
                (attribute, modifier) -> remove.accept(attribute.value(), modifier), slotName(slot));
    }

    private static String slotName(Optional<UUID> slot) {
        if (slot.isEmpty()) return EquipmentSlot.MAINHAND.getName();
        for (Map.Entry<EquipmentSlot, UUID> e : UpgradeUtils.UPGRADE_UUIDS_BY_SLOT.entrySet()) {
            if (e.getValue().equals(slot.get())) return e.getKey().getName();
        }
        return slot.get().toString();   // a curio slot: any text that tells the modifiers of two slots apart
    }

    /** The native method counts Sharpness; the 1.20.1 one also took the target's kind, for Smite and Bane of Arthropods. */
    public static float weaponDamage(LivingEntity attacker, LegacyMobType target) {
        float damage = Utils.getWeaponDamage(attacker);
        if (attacker == null || target == null || target == LegacyMobType.UNDEFINED) return damage;
        ItemStack weapon = attacker.getMainHandItem();
        return damage + ApiCompat.damageBonus(weapon, target) - ApiCompat.damageBonus(weapon, LegacyMobType.UNDEFINED);
    }
}
