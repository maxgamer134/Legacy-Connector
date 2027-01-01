package org.kylebeep.legacyconnector.v1_20_1.compat.ironsspells;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.ISpellContainerMutable;
import io.redspace.ironsspellbooks.api.spells.SchoolType;
import io.redspace.ironsspellbooks.item.weapons.AttributeContainer;
import io.redspace.ironsspellbooks.item.weapons.StaffTier;
import io.redspace.ironsspellbooks.registries.ComponentRegistry;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HolderCompat;

/** The adapters for add-ons of Iron's Spells 'n Spellbooks, against the mod's native classes. What needs its registered components is checked in the game. */
class IronsSpellsCompatTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // the one component the container tests store
        var types = (net.minecraft.core.MappedRegistry<net.minecraft.core.component.DataComponentType<?>>) BuiltInRegistries.DATA_COMPONENT_TYPE;
        ResourceLocation id = ComponentRegistry.SPELL_CONTAINER.getId();
        if (!types.containsKey(id)) {
            types.unfreeze();
            net.minecraft.core.Registry.register(types, id, net.minecraft.core.component.DataComponentType.<ISpellContainer>builder()
                    .persistent(com.mojang.serialization.Codec.unit(() -> ISpellContainer.create(1, false, false))).build());
            types.freeze();
        }
    }

    /** A spell without the mod's registries: only its identity is used. */
    private static AbstractSpell spell() throws Exception {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (AbstractSpell) ((sun.misc.Unsafe) field.get(null)).allocateInstance(io.redspace.ironsspellbooks.spells.NoneSpell.class);
    }

    /**
     * The native container as the helper sees it, immutable with a mutable copy: the mod's own needs its registries and GeckoLib to hold a spell. That
     * {@code SpellContainer} keeps this contract is read from its class; the client scenario runs the real one.
     */
    private static ISpellContainer holding(List<AbstractSpell> spells) {
        return (ISpellContainer) Proxy.newProxyInstance(IronsSpellsCompatTest.class.getClassLoader(), new Class<?>[] {ISpellContainer.class, Spells.class},
                (self, method, args) -> switch (method.getName()) {
                    case "spells" -> spells;
                    // a spell in a slot needs the mod's registries and GeckoLib: empty slots only
                    case "getAllSpells" -> new io.redspace.ironsspellbooks.api.spells.SpellSlot[spells.size() + 1];
                    case "mutableCopy" -> changing(new ArrayList<>(spells));
                    case "equals" -> args[0] instanceof Spells other && other.spells().equals(spells);
                    case "hashCode" -> spells.hashCode();
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static ISpellContainerMutable changing(List<AbstractSpell> spells) {
        return (ISpellContainerMutable) Proxy.newProxyInstance(IronsSpellsCompatTest.class.getClassLoader(), new Class<?>[] {ISpellContainerMutable.class},
                (self, method, args) -> switch (method.getName()) {
                    case "addSpell" -> spells.add((AbstractSpell) args[0]);
                    case "addSpellAtIndex" -> {
                        asked.add(args[1] + " in " + args[2] + (args[3].equals(true) ? " locked" : ""));
                        yield spells.add((AbstractSpell) args[0]);
                    }
                    case "toImmutable" -> holding(List.copyOf(spells));
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static final List<String> asked = new ArrayList<>();

    interface Spells {
        List<AbstractSpell> spells();
    }

    private static List<AbstractSpell> spells(ItemStack stack) {
        return ((Spells) ISpellContainer.get(stack)).spells();
    }

    @Test
    void copiesOfAStackKeepTheirOwnSpells() throws Exception {
        AbstractSpell a = spell(), b = spell(), c = spell();
        ItemStack one = new ItemStack(Items.STICK);
        IronsSpellsCompat.setContainer(one, holding(List.of()));
        ItemStack two = one.copy(), three = one.copy();
        assertSame(ISpellContainer.get(one), ISpellContainer.get(two), "the component is shared: what the test is about");
        assertTrue(IronsSpellsCompat.addSpell(IronsSpellsCompat.container(one), a, 1, false, one));
        assertTrue(IronsSpellsCompat.addSpell(IronsSpellsCompat.containerOrNew(two), b, 1, false, two));
        IronsSpellsCompat.save(IronsSpellsCompat.container(three), three);
        assertEquals(List.of(a), spells(one));
        assertEquals(List.of(b), spells(two));
        assertEquals(List.of(), spells(three));
        ItemStack four = one.copy();
        IronsSpellsCompat.addSpell(IronsSpellsCompat.container(four), c, 1, false, four);
        assertEquals(List.of(a), spells(one));
        assertEquals(List.of(a, c), spells(four));
    }

    @Test
    void aHeldContainerKeepsEverySpellAddedToIt() throws Exception {
        AbstractSpell a = spell(), b = spell();
        ItemStack stack = new ItemStack(Items.STICK);
        IronsSpellsCompat.setContainer(stack, holding(List.of()));
        ISpellContainer held = IronsSpellsCompat.container(stack);
        IronsSpellsCompat.addSpell(held, a, 1, false, stack);
        IronsSpellsCompat.addSpell(held, b, 1, false, stack);
        assertEquals(List.of(a, b), spells(stack));
    }

    /** What nearly every add-on does for a new item: create, add without a stack, then save (or set). */
    @Test
    void spellsAddedWithoutAStackAreSavedLater() throws Exception {
        AbstractSpell a = spell();
        ItemStack saved = new ItemStack(Items.STICK), set = new ItemStack(Items.STICK), other = new ItemStack(Items.STICK);
        ISpellContainer made = holding(List.of());
        IronsSpellsCompat.addSpell(made, a, 1, true, null);
        IronsSpellsCompat.save(made, saved);
        IronsSpellsCompat.setContainer(set, made);
        IronsSpellsCompat.save(holding(List.of()), other);
        assertEquals(List.of(a), spells(saved));
        assertEquals(List.of(a), spells(set));
        assertEquals(List.of(), spells(other));
    }

    @Test
    void aSpellGoesIntoTheSlotTheAddOnNames() throws Exception {
        AbstractSpell a = spell();
        ItemStack stack = new ItemStack(Items.STICK);
        IronsSpellsCompat.setContainer(stack, holding(List.of()));
        ISpellContainer held = IronsSpellsCompat.container(stack);
        asked.clear();
        assertTrue(IronsSpellsCompat.addSpellAtIndex(held, a, 4, 1, true, stack));
        assertEquals(List.of("4 in 1 locked"), asked);
        assertEquals(List.of(a), spells(stack));
        var all = IronsSpellsCompat.allSpells(held);
        assertEquals(2, all.length, "the changed container's slots");
        assertSame(null, all[0]);
        assertSame(null, all[1]);
    }

    /** The numbers of 1.20.1's enum; the 1.21.1 build has others (an enchantment value of 20 and 40, one durability for all). */
    @Test
    void theArmourMaterialsKeepTheirValues() {
        assertEquals(17, ExtendedArmorMaterials.values().length);
        ExtendedArmorMaterials robe = ExtendedArmorMaterials.PYROMANCER, paladin = ExtendedArmorMaterials.valueOf("PALADIN");
        assertEquals("pyromancer 3 8 6 3 15", robe.getName() + " " + robe.getDefenseForType(net.minecraft.world.item.ArmorItem.Type.HELMET) + " "
                + robe.getDefenseForType(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE) + " " + robe.getDefenseForType(net.minecraft.world.item.ArmorItem.Type.LEGGINGS)
                + " " + robe.getDefenseForType(net.minecraft.world.item.ArmorItem.Type.BOOTS) + " " + robe.getEnchantmentValue());
        assertEquals(16 * 38, robe.getDurabilityForType(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE));
        assertEquals(13 * 40, paladin.getDurabilityForSlot(net.minecraft.world.entity.EquipmentSlot.FEET));
        assertEquals(4F, paladin.getToughness());
        assertEquals(0.4F, paladin.getKnockbackResistance());
        assertEquals(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), paladin.getEquipSound());
        assertTrue(ExtendedArmorMaterials.TARNISHED.getRepairIngredient().test(new ItemStack(Items.IRON_INGOT)));
    }

    @Test
    void theArmourMaterialsKeepTheirAttributes() throws Exception {
        var attributes = (net.minecraft.core.MappedRegistry<Attribute>) BuiltInRegistries.ATTRIBUTE;
        attributes.unfreeze();
        for (var f : io.redspace.ironsspellbooks.api.registry.AttributeRegistry.class.getFields()) {
            if (!(f.get(null) instanceof net.neoforged.neoforge.registries.DeferredHolder<?, ?> h) || attributes.containsKey(h.getId())) continue;
            net.minecraft.core.Registry.register(attributes, h.getId(), new net.minecraft.world.entity.ai.attributes.RangedAttribute(h.getId().toString(), 1, 0, 100));
        }
        attributes.freeze();
        assertEquals(List.of("irons_spellbooks:max_mana 125.0 ADD_VALUE", "irons_spellbooks:fire_spell_power 0.1 ADD_MULTIPLIED_BASE",
                "irons_spellbooks:spell_power 0.05 ADD_MULTIPLIED_BASE"), given(ExtendedArmorMaterials.PYROMANCER));
        assertEquals(List.of("irons_spellbooks:max_mana 150.0 ADD_VALUE", "irons_spellbooks:mana_regen 0.25 ADD_MULTIPLIED_TOTAL",
                "minecraft:generic.attack_damage -0.15 ADD_MULTIPLIED_TOTAL"), given(ExtendedArmorMaterials.TARNISHED));
        for (ExtendedArmorMaterials m : ExtendedArmorMaterials.values()) assertTrue(!given(m).isEmpty(), m.name());
        assertEquals(3, IronsSpellsCompat.armorAttributes(ExtendedArmorMaterials.PYROMANCER).length);
    }

    private static List<String> given(ExtendedArmorMaterials material) {
        return material.getAdditionalAttributes().entrySet().stream()
                .map(e -> BuiltInRegistries.ATTRIBUTE.getKey(e.getKey()) + " " + e.getValue().amount() + " " + e.getValue().operation()).toList();
    }

    private static List<ItemAttributeModifiers.Entry> modifiers(Item.Properties p) throws Exception {
        for (var m : Item.Properties.class.getDeclaredMethods()) {
            if (m.getReturnType() != DataComponentMap.class || m.getParameterCount() != 0) continue;
            m.setAccessible(true);
            return ((DataComponentMap) m.invoke(p)).getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers();
        }
        throw new AssertionError("no component getter");
    }

    private static double amount(List<ItemAttributeModifiers.Entry> all, Holder<Attribute> attribute) {
        return all.stream().filter(e -> e.attribute().equals(attribute) && e.slot() == EquipmentSlotGroup.MAINHAND).findFirst().orElseThrow().modifier().amount();
    }

    @Test
    void aWeaponKeepsItsDamageSpeedAndFurtherAttributes() throws Exception {
        AttributeModifier luck = HolderCompat.newModifier(new UUID(1, 2), "luck", 3, AttributeModifier.Operation.ADD_VALUE);
        var all = modifiers(IronsSpellsCompat.weapon(new Item.Properties(), 7, -2.4, Map.of(Attributes.LUCK.value(), luck)));
        assertEquals(3, all.size());
        assertEquals(7, amount(all, Attributes.ATTACK_DAMAGE));
        assertEquals(-2.4, amount(all, Attributes.ATTACK_SPEED));
        assertEquals(3, amount(all, Attributes.LUCK));
        assertEquals(Item.BASE_ATTACK_DAMAGE_ID, all.get(0).modifier().id());
    }

    @Test
    void aStaffTierGivesItsOwnValues() throws Exception {
        StaffTier tier = new StaffTier(4, -3, new AttributeContainer(Attributes.LUCK, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        var all = modifiers(IronsSpellsCompat.staff(new Item.Properties(), tier));
        assertEquals(4, amount(all, Attributes.ATTACK_DAMAGE));
        assertEquals(-3, amount(all, Attributes.ATTACK_SPEED));
        assertEquals(0.5, amount(all, Attributes.LUCK));
    }

    @Test
    void aVanillaTierLeavesThePropertiesAlone() throws Exception {
        assertTrue(modifiers(IronsSpellsCompat.weapon(Tiers.IRON, new Item.Properties())).isEmpty());
    }

    @Test
    void everyEntryOfAMultimapBecomesAContainer() {
        Multimap<Attribute, AttributeModifier> map = ImmutableMultimap.of(
                Attributes.LUCK.value(), new AttributeModifier(ResourceLocation.parse("a:b"), 1, AttributeModifier.Operation.ADD_VALUE),
                Attributes.ARMOR.value(), new AttributeModifier(ResourceLocation.parse("a:c"), 2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        AttributeContainer[] all = IronsSpellsCompat.containers(IronsSpellsCompat.entries(map));
        assertEquals(2, all.length);
        assertEquals(new AttributeContainer(Attributes.LUCK, 1, AttributeModifier.Operation.ADD_VALUE), all[0]);
        assertEquals(new AttributeContainer(Attributes.ARMOR, 2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), all[1]);
    }

    /** An add-on's tier enum is made before its attributes exist, and attribute maps compare holders. */
    @Test
    void aPlainSupplierIsAskedLateAndEqualsTheRegistrysHolder() {
        AtomicInteger asked = new AtomicInteger();
        Holder<Attribute> late = IronsSpellsCompat.attribute((Supplier<Attribute>) () -> {
            asked.incrementAndGet();
            return Attributes.LUCK.value();
        });
        AttributeContainer container = new AttributeContainer(late, 1, AttributeModifier.Operation.ADD_VALUE);
        assertEquals(0, asked.get());
        Holder<Attribute> real = BuiltInRegistries.ATTRIBUTE.wrapAsHolder(Attributes.LUCK.value());
        assertEquals(late, real);
        assertEquals(real, late);
        Map<Holder<Attribute>, String> map = new HashMap<>(Map.of(real, "x"));
        assertEquals("x", map.get(late));
        assertEquals("x", new HashMap<>(Map.of(late, "x")).get(real));
        container.createModifier("mainhand");
        assertEquals(1, asked.get());
    }

    @Test
    void aHolderPassesAsItIs() {
        var deferred = IronsSpellsCompat.trialSpawnerSpawnMob();
        assertSame(deferred, IronsSpellsCompat.sound(deferred));
        assertEquals(SoundEvents.TRIAL_SPAWNER_SPAWN_MOB, deferred.get());
    }

    @Test
    void aSchoolMadeWithLazyOptionalsAnswersItsAttributes() {
        SchoolType school = new SchoolType(ResourceLocation.parse("a:school"), ItemTags.PLANKS, Component.literal("s"),
                IronsSpellsCompat.attribute(LazyOptional.of(Attributes.LUCK::value)), IronsSpellsCompat.attribute(LazyOptional.of(Attributes.ARMOR::value)),
                IronsSpellsCompat.sound(LazyOptional.of(() -> SoundEvents.ANVIL_LAND)), DamageTypes.MAGIC);
        assertSame(Attributes.LUCK.value(), IronsSpellsCompat.powerAttribute(school).get());
        assertSame(Attributes.ARMOR.value(), IronsSpellsCompat.resistanceAttribute(school).get());
        assertSame(SoundEvents.ANVIL_LAND, school.getCastSound());
    }

    /** A 1.20.1 school may have no resistance attribute: {@code getResistanceFor} asks the entity's attribute map, which must answer "none" and not throw. */
    @Test
    void aSchoolWithoutAResistanceHasAHolderNoMapContains() {
        SchoolType school = new SchoolType(ResourceLocation.parse("a:plain"), ItemTags.PLANKS, Component.literal("s"),
                IronsSpellsCompat.attribute(LazyOptional.of(Attributes.LUCK::value)), IronsSpellsCompat.attribute(LazyOptional.empty()),
                IronsSpellsCompat.sound(LazyOptional.of(() -> SoundEvents.ANVIL_LAND)), DamageTypes.MAGIC);
        assertEquals(null, IronsSpellsCompat.resistanceAttribute(school).get());
        Holder<Attribute> none = IronsSpellsCompat.attribute(LazyOptional.empty());
        assertEquals(false, new HashMap<>(Map.of(Attributes.LUCK, "x")).containsKey(none));
        assertEquals(false, none.isBound() || none.is(Attributes.LUCK.getKey()) || none.unwrapKey().isPresent() || none.equals(Attributes.LUCK));
        var empty = new net.minecraft.world.entity.ai.attributes.AttributeMap(net.minecraft.world.entity.ai.attributes.AttributeSupplier.builder().add(Attributes.LUCK).build());
        assertEquals(false, empty.hasAttribute(none));
    }

    @Test
    void anImpactSoundIsAHolderWhateverTheAddOnAnswered() {
        Holder<?> real = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.ANVIL_LAND);
        assertEquals(real, IronsSpellsCompat.impactSound(Optional.of(SoundEvents.ANVIL_LAND)).get());
        assertEquals(real, IronsSpellsCompat.impactSound(Optional.of((Supplier<?>) () -> SoundEvents.ANVIL_LAND)).get());
        assertSame(real, IronsSpellsCompat.impactSound(Optional.of(real)).get());
        assertTrue(IronsSpellsCompat.impactSound(Optional.empty()).isEmpty());
        assertTrue(IronsSpellsCompat.impactSound(null).isEmpty());
    }

    @Test
    void anOwnerGetterIsTheGoalsSupplier() {
        assertEquals(null, IronsSpellsCompat.owner(() -> null).get());
    }

    @Test
    void theModifierUuidIsTheOneOfItsId() {
        assertEquals(UUID.nameUUIDFromBytes("irons_spellbooks:config".getBytes()), AttributeHelper.uuidFromId(ResourceLocation.parse("irons_spellbooks:config")));
    }
}
