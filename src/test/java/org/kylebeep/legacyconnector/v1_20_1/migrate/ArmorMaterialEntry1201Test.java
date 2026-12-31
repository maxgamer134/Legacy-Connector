package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterial;
import net.minecraft.world.item.armortrim.TrimPattern;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforgespi.language.IModInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A native mod takes any armour item's material to be registered: it asks the item for the material's key and looks the key up in
 * {@code minecraft:armor_material}. Every material the layer makes for legacy armour has to answer that.
 */
class ArmorMaterialEntry1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** The registries as they are while items are registered. */
    private static void open() {
        ((MappedRegistry<?>) BuiltInRegistries.ARMOR_MATERIAL).unfreeze();
        ((MappedRegistry<?>) BuiltInRegistries.ITEM).unfreeze();
    }

    private static class Material implements LegacyArmorMaterial {
        final String name;
        Ingredient repair = Ingredient.EMPTY;

        Material(String name) {
            this.name = name;
        }

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return 10;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return 2;
        }

        @Override
        public int getEnchantmentValue() {
            return 3;
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_IRON.value();
        }

        @Override
        public Ingredient getRepairIngredient() {
            return repair;
        }

        @Override
        public String getName() {
            if (name == null) throw new AbstractMethodError("stripped on this side");
            return name;
        }

        @Override
        public float getToughness() {
            return 0;
        }
    }

    private enum Gems implements LegacyArmorMaterial {
        RUBY;

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return 1;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return 1;
        }

        @Override
        public int getEnchantmentValue() {
            return 1;
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_IRON.value();
        }

        @Override
        public Ingredient getRepairIngredient() {
            return null;
        }

        @Override
        public String getName() {
            return "gems:ruby";
        }

        @Override
        public float getToughness() {
            return 0;
        }
    }

    /** What a native mod does with an armour item (one names its armour groups so, at common setup). */
    private static ArmorMaterial lookedUp(Holder<ArmorMaterial> held) {
        ResourceKey<ArmorMaterial> key = held.getKey();
        assertNotNull(key, "the material has no key");
        ArmorMaterial found = BuiltInRegistries.ARMOR_MATERIAL.get(key);
        assertNotNull(found, "nothing is registered as " + key.location());
        assertSame(held.value(), found);
        assertEquals(key.location(), BuiltInRegistries.ARMOR_MATERIAL.getKey(found));
        return found;
    }

    private static <T extends Item> T register(String name, T item) {
        return Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath("test", name), item);
    }

    @Test
    void aModsOwnMaterialIsRegisteredAndGivenBack() {
        open();
        Material own = new Material("test:steel");
        Holder<ArmorMaterial> held = ArmorCompat.holder(own);
        lookedUp(held);
        assertSame(held, ArmorCompat.holder(own));
        assertSame(own, ArmorCompat.material(held));
        assertSame(own, ArmorCompat.material(BuiltInRegistries.ARMOR_MATERIAL.wrapAsHolder(held.value())));
    }

    @Test
    void materialsOfOneClassAreSeparateEntriesAndTheIdNeedsNoName() {
        open();
        Material named = new Material("test:a"), stripped = new Material(null);
        ResourceLocation one = ArmorCompat.holder(named).getKey().location();
        ResourceLocation two = ArmorCompat.holder(stripped).getKey().location();
        assertNotEquals(one, two);
        // a server that strips getName() registers the same id as the client that keeps it
        assertTrue(one.getPath().startsWith("armormaterialentry1201test_material"), one.toString());
        assertTrue(two.getPath().startsWith("armormaterialentry1201test_material"), two.toString());
        assertSame(named, ArmorCompat.material(ArmorCompat.holder(named)));
        assertSame(stripped, ArmorCompat.material(ArmorCompat.holder(stripped)));
    }

    @Test
    void anEnumConstantNamesItsEntryAndAMissingRepairIngredientIsEmpty() {
        open();
        Holder<ArmorMaterial> held = ArmorCompat.holder(Gems.RUBY);
        assertEquals("ruby", held.getKey().location().getPath());
        assertSame(Ingredient.EMPTY, lookedUp(held).repairIngredient().get());
        assertNull(ArmorCompat.material(held).getRepairIngredient());
    }

    @Test
    void horseArmorIsRegisteredUnderItsOwnEntry() {
        open();
        var iron = register("iron_horse", new LegacyHorseArmorItem(5, "iron", new Item.Properties()));
        var again = register("other_iron_horse", new LegacyHorseArmorItem(9, "iron", new Item.Properties()));
        ArmorMaterial one = lookedUp(iron.getMaterial()), two = lookedUp(again.getMaterial());
        assertNotEquals(iron.getMaterial().getKey(), again.getMaterial().getKey());
        // not the game's own iron material, which the texture's name pointed at
        assertNotEquals(ArmorMaterials.IRON.value(), one);
        assertEquals(5, one.getDefense(ArmorItem.Type.BODY));
        assertEquals(9, two.getDefense(ArmorItem.Type.BODY));
        assertEquals("minecraft:textures/entity/horse/armor/horse_armor_iron.png", iron.getTexture().toString());
        assertNull(iron.getOverlayTexture());
    }

    @Test
    void dyeableHorseArmorKeepsItsOverlay() {
        open();
        var item = register("dyed_horse", new LegacyDyeableHorseArmorItem(5,
                ResourceLocation.fromNamespaceAndPath("test", "textures/entity/horse/armor/horse_armor_cloth.png"), new Item.Properties()));
        lookedUp(item.getMaterial());
        assertEquals("test:textures/entity/horse/armor/horse_armor_cloth_overlay.png", item.getOverlayTexture().toString());
    }

    /** Which mod is loading at the moment is not the same from one start to the next, nor on a client and its server: the id may not come from it. */
    @Test
    void theIdDoesNotFollowTheModThatIsLoading() {
        open();
        var context = ModLoadingContext.get();
        try {
            context.setActiveContainer(container("addon"));
            String one = ArmorCompat.holder(new Material("test:one")).getKey().location().getNamespace();
            var horse = register("addon_horse", new LegacyHorseArmorItem(3, "leather", new Item.Properties()));
            context.setActiveContainer(container("basemod"));
            String two = ArmorCompat.holder(new Material("test:two")).getKey().location().getNamespace();
            var other = register("basemod_horse", new LegacyHorseArmorItem(3, "leather", new Item.Properties()));
            assertEquals(one, two);
            assertEquals(horse.getMaterial().getKey().location().getNamespace(), other.getMaterial().getKey().location().getNamespace());
        } finally {
            context.setActiveContainer(null);
        }
    }

    /** Trim drawing asks on the client alone: a material only it has seen may not become an entry the server lacks. */
    @Test
    void askingAboutAMaterialRegistersNothing() {
        open();
        var trim = new ArmorTrim(
                Holder.direct(new TrimMaterial("quartz", BuiltInRegistries.ITEM.wrapAsHolder(Items.QUARTZ), 0.1F, java.util.Map.of(), Component.empty())),
                Holder.direct(new TrimPattern(ResourceLocation.withDefaultNamespace("coast"), BuiltInRegistries.ITEM.wrapAsHolder(Items.STICK), Component.empty(), false)));
        Material only = new Material("test:drawn");
        int entries = BuiltInRegistries.ARMOR_MATERIAL.size();
        assertEquals("quartz", Round6Compat.trimPaletteSuffix(trim, only));
        assertNotNull(Round6Compat.trimInner(trim, only));
        assertNotNull(Round6Compat.trimOuter(trim, only));
        assertEquals(entries, BuiltInRegistries.ARMOR_MATERIAL.size());
        // an item made with it afterwards registers it, and drawing answers from that entry
        Holder<ArmorMaterial> held = ArmorCompat.holder(only);
        lookedUp(held);
        assertEquals(entries + 1, BuiltInRegistries.ARMOR_MATERIAL.size());
    }

    /** An item made with another item's material (a native mod's, seen through the old interface) takes that entry. */
    @Test
    void theViewOfAnEntryIsThatEntry() {
        open();
        ArmorMaterial natively = new ArmorMaterial(java.util.Map.of(ArmorItem.Type.HELMET, 1), 1, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.EMPTY, java.util.List.of(), 0, 0);
        Holder<ArmorMaterial> there = Registry.registerForHolder(BuiltInRegistries.ARMOR_MATERIAL, ResourceLocation.fromNamespaceAndPath("test", "native"), natively);
        int entries = BuiltInRegistries.ARMOR_MATERIAL.size();
        assertSame(there, ArmorCompat.holder(ArmorCompat.material(there)));
        assertEquals(entries, BuiltInRegistries.ARMOR_MATERIAL.size());
    }

    private static ModContainer container(String id) {
        IModInfo info = (IModInfo) java.lang.reflect.Proxy.newProxyInstance(ArmorMaterialEntry1201Test.class.getClassLoader(), new Class<?>[] {IModInfo.class},
                (proxy, method, args) -> method.getName().equals("getModId") || method.getName().equals("getNamespace") ? id : null);
        return new ModContainer(info) {
            @Override
            public IEventBus getEventBus() {
                return null;
            }
        };
    }

    /** NeoForge constructs mods with every registry closed, and opens them afterwards: an item made then keeps its material. */
    @Test
    void armorMadeWhileTheRegistryIsClosedIsAnEntry() {
        // items can be made then (the layer lets a legacy mod's be, MappedRegistryIntrusiveHolderMixin); the materials' registry is still closed
        open();
        var materials = (MappedRegistry<?>) BuiltInRegistries.ARMOR_MATERIAL;
        materials.freeze();
        Material early = new Material("test:early");
        LegacyHorseArmorItem horse = new LegacyHorseArmorItem(4, "diamond", new Item.Properties());
        Holder<ArmorMaterial> held = ArmorCompat.holder(early);
        ArmorItem chest = new ArmorItem(held, ArmorItem.Type.CHESTPLATE, new Item.Properties());
        // the registry opens, the items are registered and others are made
        materials.unfreeze();
        register("early_horse", horse);
        register("early_chest", chest);
        var late = register("late_horse", new LegacyHorseArmorItem(6, "diamond", new Item.Properties()));
        Holder<ArmorMaterial> lateHeld = ArmorCompat.holder(new Material("test:later"));
        materials.freeze();
        lookedUp(horse.getMaterial());
        lookedUp(chest.getMaterial());
        lookedUp(late.getMaterial());
        lookedUp(lateHeld);
        assertNotEquals(horse.getMaterial().getKey(), late.getMaterial().getKey());
        assertNotEquals(held.getKey(), lateHeld.getKey());
        // one holder for one entry, to whoever asks, and it travels by its key
        for (Holder<ArmorMaterial> h : java.util.List.of(horse.getMaterial(), chest.getMaterial())) {
            assertSame(h, BuiltInRegistries.ARMOR_MATERIAL.wrapAsHolder(h.value()));
            assertSame(h, BuiltInRegistries.ARMOR_MATERIAL.getHolderOrThrow(h.getKey()));
            var codecOps = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,
                    net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
            var written = ArmorMaterial.CODEC.encodeStart(codecOps, h).getOrThrow();
            assertEquals(h.getKey().location().toString(), written.getAsString());
            assertSame(h, ArmorMaterial.CODEC.parse(codecOps, written).getOrThrow());
        }
    }

    /** After the game's registering is over an item never reaches the item registry: nothing is added, and horse armour can still be made. */
    @Test
    void afterRegisteringIsOverNothingIsAdded() throws Exception {
        open();
        var materials = (MappedRegistry<?>) BuiltInRegistries.ARMOR_MATERIAL;
        materials.freeze();
        var over = net.neoforged.neoforge.internal.CommonModLoader.class.getDeclaredField("registriesLoaded");
        over.setAccessible(true);
        over.set(null, true);
        try {
            int entries = BuiltInRegistries.ARMOR_MATERIAL.size();
            Material late = new Material("test:dummy");
            Holder<ArmorMaterial> held = ArmorCompat.holder(late);
            var horse = new LegacyHorseArmorItem(3, "gold", new Item.Properties());
            assertNull(held.getKey());
            assertSame(late, ArmorCompat.material(held));
            assertNotNull(horse.getMaterial().getKey());
            assertEquals(3, horse.getMaterial().value().getDefense(ArmorItem.Type.BODY));
            assertEquals(entries, BuiltInRegistries.ARMOR_MATERIAL.size());
        } finally {
            over.set(null, false);
            open();
            // the two items above are never registered
            var orphans = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
            orphans.setAccessible(true);
            ((java.util.Map<?, ?>) orphans.get(BuiltInRegistries.ITEM)).clear();
        }
    }
}
