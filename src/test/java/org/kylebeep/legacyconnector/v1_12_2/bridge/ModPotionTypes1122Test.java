package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.PotionTypes;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionHelper;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionType;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A potion type a mod registers is a potion of the game: its bottles have the colour, effects, name and brewing the mod gave it. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ModPotionTypes1122Test {
    private static final int RED = 0xC01020;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        Registries1122R.registerVanillaPotionTypes();
    }

    private static final class Tint extends Potion {
        Tint(boolean instant) {
            super(false, RED);
            this.instant = instant;
        }

        private final boolean instant;

        @Override
        public boolean isInstant() {
            return instant;
        }
    }

    private static void open(Runnable run) {
        var registries = List.of((MappedRegistry<?>) BuiltInRegistries.POTION, (MappedRegistry<?>) BuiltInRegistries.MOB_EFFECT);
        registries.forEach(MappedRegistry::unfreeze);
        try {
            run.run();
        } finally {
            registries.forEach(MappedRegistry::freeze);
        }
    }

    private static Potion effect(String name, boolean instant) {
        Potion potion = new Tint(instant);
        potion.setRegistryName("typetest", name);
        open(() -> Registries1122.POTIONS.register(potion));
        return potion;
    }

    @SuppressWarnings("unchecked")
    private static PotionType type(String namespace, String path, PotionType type) {
        type.setRegistryName(namespace, path);
        open(() -> Registries1122.POTION_TYPES.register(type));
        return type;
    }

    @AfterEach
    void forgetMixes() {
        PotionHelper.POTION_TYPE_CONVERSIONS.clear();
        while (PotionHelper.POTION_ITEM_CONVERSIONS.size() > 2) PotionHelper.POTION_ITEM_CONVERSIONS.remove(2);
    }

    @Test
    void aBottleHasItsColourAndEffects() {
        Potion frost = effect("frost", false);
        PotionType type = type("typetest", "deep_frost", new PotionType("frost", new PotionEffect(frost, 600, 2)));

        var bottle = Stacks1122.toModern(PotionUtils.addPotionToItemStack(new ItemStack(Items.SPLASH_POTION), type));
        var contents = bottle.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        assertTrue(contents.potion().isPresent(), "the type has no modern potion");
        assertEquals(RED, contents.getColor() & 0xFFFFFF);
        var given = new ArrayList<net.minecraft.world.effect.MobEffectInstance>();
        contents.forEachEffect(given::add);
        assertEquals(1, given.size());
        assertEquals(600, given.get(0).getDuration());
        assertEquals(2, given.get(0).getAmplifier());
        assertEquals(frost.mcc$modern(), given.get(0).getEffect());
        assertFalse(contents.potion().get().value().hasInstantEffects());

        // the creative list and the tipped arrows go by the registry
        assertTrue(BuiltInRegistries.POTION.holders().anyMatch(h -> h.is(ResourceLocation.fromNamespaceAndPath("typetest", "deep_frost"))));
    }

    /** What the game multiplies the liquid's picture with: 1.12.2 tinted the potion, the thrown bottles and the arrow with the type's colour. */
    @Test
    void theItemsAreTintedWithItsColour() {
        PotionType type = type("typetest", "tinted", new PotionType(new PotionEffect(effect("tinted", false), 600)));
        for (Item item : List.of(Items.POTIONITEM, Items.SPLASH_POTION, Items.LINGERING_POTION, Items.TIPPED_ARROW)) {
            var stack = bottle(item, type);
            // the game's item colours read it from here (ItemColors itself asks the mod loader, which a test has none of)
            assertEquals(RED, stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getColor() & 0xFFFFFF, stack.toString());
        }
    }

    @Test
    void theTagNamesItBothWays() {
        PotionType type = type("typetest", "tagged", new PotionType(new PotionEffect(effect("tagged_effect", true), 1)));
        var bottle = Stacks1122.toModern(PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), type));
        var back = Stacks1122.fromModern(bottle.copy());
        assertEquals("typetest:tagged", back.getTagCompound().getString("Potion"));
        assertSame(type, PotionUtils.getPotionFromItem(back));
        assertSame(type, PotionType.mcc$fromModern(type.mcc$modern()));
        assertSame(type, PotionType.mcc$of(type.mcc$modern()));
        assertTrue(type.mcc$modern().value().hasInstantEffects());
        // the game's own stay what they are
        var speed = Stacks1122.toModern(PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), PotionTypes.LONG_SWIFTNESS));
        assertTrue(speed.get(DataComponents.POTION_CONTENTS).is(net.minecraft.world.item.alchemy.Potions.LONG_SWIFTNESS));
        assertEquals("minecraft:long_swiftness", Stacks1122.fromModern(speed).getTagCompound().getString("Potion"));
    }

    /** A type a mod names without its own id is in the game's namespace; the modern potion is the mod's. */
    @Test
    void aTypeInTheGamesNamespace() {
        PotionType type = type("minecraft", "typetest_unowned", new PotionType(new PotionEffect(effect("unowned", false), 100)));
        assertNotNull(type.mcc$modern());
        assertNotEquals("minecraft", type.mcc$modern().unwrapKey().orElseThrow().location().getNamespace());
        var bottle = Stacks1122.toModern(PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), type));
        assertEquals("minecraft:typetest_unowned", Stacks1122.fromModern(bottle).getTagCompound().getString("Potion"));
    }

    /** Forge's registry let a later type take the name of one of the game's; the game then read that type's effects. */
    @Test
    void aTypeThatTakesANameOfTheGames() {
        var potion = net.minecraft.world.item.alchemy.Potions.STRONG_LEAPING.value();
        assertNull(org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.taken(potion));
        Potion own = effect("taken", true);
        PotionType type = type("minecraft", "strong_leaping", new PotionType("leaping", new PotionEffect(own, 40, 3)));
        var answers = org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.taken(potion);
        assertEquals(1, answers.getEffects().size());
        assertEquals(own.mcc$modern(), answers.getEffects().get(0).getEffect());
        assertEquals(40, answers.getEffects().get(0).getDuration());
        assertTrue(answers.hasInstantEffects());
        assertEquals(net.minecraft.world.item.alchemy.Potions.STRONG_LEAPING, type.mcc$modern(), "the bottle is the game's");
        assertSame(type, PotionType.mcc$fromModern(type.mcc$modern()));
        assertSame(type, PotionType.getPotionTypeForName("strong_leaping"));
        assertSame(type, PotionTypes.STRONG_LEAPING, "Forge refreshed the game's constants");
        assertNull(org.kylebeep.legacyconnector.v1_12_2.entity.PotionTypes1122.taken(net.minecraft.world.item.alchemy.Potions.LEAPING.value()), "the others stay");
    }

    /** A type registered before the effect it names has it as soon as the effect is one of the game. */
    @Test
    void theEffectMayComeLater() {
        Potion late = new Tint(false);
        late.setRegistryName("typetest", "late");
        PotionType type = type("typetest", "early", new PotionType(new PotionEffect(late, 200)));
        assertTrue(type.mcc$modern().value().getEffects().isEmpty());
        open(() -> Registries1122.POTIONS.register(late));
        assertEquals(1, type.mcc$modern().value().getEffects().size());
        assertSame(type.mcc$modern().value().getEffects(), type.mcc$modern().value().getEffects(), "made once");
    }

    @Test
    void aLaterTypeOfThatNameTakesItsPlace() {
        Potion one = effect("one", false), two = effect("two", false);
        PotionType first = type("typetest", "replaced", new PotionType(new PotionEffect(one, 10)));
        first.mcc$modern().value().getEffects();
        PotionType second = type("typetest", "replaced", new PotionType(new PotionEffect(two, 20)));
        assertEquals(first.mcc$modern(), second.mcc$modern());
        assertEquals(two.mcc$modern(), second.mcc$modern().value().getEffects().get(0).getEffect());
        assertSame(second, PotionType.mcc$fromModern(second.mcc$modern()));
    }

    /** 1.12.2 called a bottle {@code <item>.effect.<name of the type>}; a mod's lang file has those keys. */
    @Test
    void aBottleIsCalledAsTheModCallsIt() throws Exception {
        PotionType type = type("typetest", "long_named", new PotionType("typetest_named", new PotionEffect(effect("named", false), 100)));
        var texts = Map.of("potion.effect.typetest_named", "Potion of Names", "splash_potion.effect.typetest_named", "Splash of Names",
                "lingering_potion.effect.typetest_named", "Mist of Names", "tipped_arrow.effect.typetest_named", "Arrow of Names");
        var language = new net.minecraft.locale.Language() {
            @Override
            public String getOrDefault(String key, String other) {
                return texts.getOrDefault(key, other);
            }

            @Override
            public boolean has(String key) {
                return texts.containsKey(key);
            }

            @Override
            public boolean isDefaultRightToLeft() {
                return false;
            }

            @Override
            public net.minecraft.util.FormattedCharSequence getVisualOrder(net.minecraft.network.chat.FormattedText text) {
                return net.minecraft.util.FormattedCharSequence.EMPTY;
            }

            @Override
            public Map<String, String> getLanguageData() {
                return texts;
            }

            @Override
            public net.minecraft.network.chat.Component getComponent(String key) {
                return null;
            }
        };
        var aliased = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.class.getDeclaredMethod("aliased", net.minecraft.locale.Language.class, String.class);
        aliased.setAccessible(true);
        var seen = new ArrayList<Object>();
        for (var item : List.of(net.minecraft.world.item.Items.POTION, net.minecraft.world.item.Items.SPLASH_POTION, net.minecraft.world.item.Items.LINGERING_POTION,
                net.minecraft.world.item.Items.TIPPED_ARROW)) {
            seen.add(aliased.invoke(null, language, net.minecraft.world.item.alchemy.Potion.getName(Optional.ofNullable(type.mcc$modern()), item.getDescriptionId() + ".effect.")));
        }
        assertEquals(List.of("Potion of Names", "Splash of Names", "Mist of Names", "Arrow of Names"), seen);
    }

    private static PotionBrewing stand() throws Exception {
        var builder = new PotionBrewing.Builder(net.minecraft.world.flag.FeatureFlags.VANILLA_SET);
        PotionBrewing.addVanillaMixes(builder);
        var register = Brewing1122.class.getDeclaredMethod("register", net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent.class);
        register.setAccessible(true);
        register.invoke(null, new net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent(builder, net.minecraft.core.RegistryAccess.EMPTY));
        return builder.build();
    }

    private static net.minecraft.world.item.ItemStack bottle(Item item, PotionType type) {
        return Stacks1122.toModern(PotionUtils.addPotionToItemStack(new ItemStack(item), type));
    }

    private static PotionType brewed(PotionBrewing stand, net.minecraft.world.item.Item reagent, net.minecraft.world.item.ItemStack bottle) {
        var with = new net.minecraft.world.item.ItemStack(reagent);
        assertTrue(stand.isIngredient(with));
        var out = stand.mix(with, bottle);
        assertSame(bottle.getItem(), out.getItem());
        return PotionUtils.getPotionFromItem(Stacks1122.fromModern(out));
    }

    @Test
    void theStandBrewsIt() throws Exception {
        PotionType type = type("typetest", "brewed", new PotionType(new PotionEffect(effect("brewed", false), 100)));
        PotionType more = type("typetest", "long_brewed", new PotionType(new PotionEffect(effect("brewed_more", false), 200)));
        PotionHelper.addMix(PotionTypes.AWKWARD, Items.SLIME_BALL, type);
        PotionHelper.addMix(type, Items.REDSTONE, more);
        // an item stands for its plain kind: the ink sac
        PotionHelper.addMix(more, Items.DYE, PotionTypes.HEALING);
        // a kind of dye, and an ingredient with rules of its own
        PotionHelper.addMix(type, Ingredient.fromStacks(new ItemStack(Items.DYE, 1, 4)), PotionTypes.HEALING);
        PotionHelper.addMix(more, new Ingredient(new ItemStack(Items.STICK)) {
            @Override
            public boolean apply(ItemStack stack) {
                return stack != null && stack.getItem() == Items.STICK && stack.hasDisplayName();
            }
        }, type);
        var stand = stand();
        assertSame(type, brewed(stand, net.minecraft.world.item.Items.SLIME_BALL, bottle(Items.SPLASH_POTION, PotionTypes.AWKWARD)));
        assertSame(more, brewed(stand, net.minecraft.world.item.Items.REDSTONE, bottle(Items.POTIONITEM, type)));
        assertSame(PotionTypes.HEALING, brewed(stand, net.minecraft.world.item.Items.LAPIS_LAZULI, bottle(Items.POTIONITEM, type)));
        assertSame(PotionTypes.HEALING, brewed(stand, net.minecraft.world.item.Items.INK_SAC, bottle(Items.POTIONITEM, more)));
        assertFalse(stand.hasMix(bottle(Items.POTIONITEM, more), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LAPIS_LAZULI)), "only the ink sac");
        // gunpowder keeps the potion
        var thrown = stand.mix(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GUNPOWDER), bottle(Items.POTIONITEM, more));
        assertSame(net.minecraft.world.item.Items.SPLASH_POTION, thrown.getItem());
        assertSame(more, PotionUtils.getPotionFromItem(Stacks1122.fromModern(thrown)));

        var stick = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        assertFalse(stand.hasMix(bottle(Items.POTIONITEM, more), stick), "only a named stick");
        stick.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Wand"));
        var named = stand.mix(stick, bottle(Items.POTIONITEM, more));
        assertSame(type, PotionUtils.getPotionFromItem(Stacks1122.fromModern(named)));
        // no other item with that tag goes into the stand
        assertFalse(stand.isInput(bottle(Items.STICK, more)));
    }

    /** {@code POTION_ITEM_CONVERSIONS}: a change of bottle a mod adds keeps the potion. */
    @Test
    void aModsChangeOfBottle() throws Exception {
        PotionHelper.POTION_ITEM_CONVERSIONS.add(new PotionHelper.MixPredicate<>(Items.POTIONITEM, Ingredient.fromItem(Items.FEATHER), Items.LINGERING_POTION));
        var out = stand().mix(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FEATHER), bottle(Items.POTIONITEM, PotionTypes.HEALING));
        assertSame(net.minecraft.world.item.Items.LINGERING_POTION, out.getItem());
        assertSame(PotionTypes.HEALING, PotionUtils.getPotionFromItem(Stacks1122.fromModern(out)));
    }

    /** A bottle saved before the mod's types were potions of the game: its tag names the type, the potion contents are empty. */
    private static net.minecraft.world.item.ItemStack old(net.minecraft.world.item.Item item, String type) {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("Potion", type);
        var stack = new net.minecraft.world.item.ItemStack(item);
        stack.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        return stack;
    }

    @Test
    void aBottleWithTheTagAloneBrewsOn() throws Exception {
        PotionType type = type("typetest", "tagonly", new PotionType(new PotionEffect(effect("tagonly", false), 100)));
        PotionType more = type("typetest", "long_tagonly", new PotionType(new PotionEffect(effect("tagonly_more", false), 200)));
        PotionHelper.addMix(type, Items.REDSTONE, more);
        var stand = stand();
        var potion = net.minecraft.world.item.Items.POTION;
        assertTrue(stand.isInput(old(potion, "typetest:tagonly")));
        assertSame(more, brewed(stand, net.minecraft.world.item.Items.REDSTONE, old(potion, "typetest:tagonly")));
        var thrown = stand.mix(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GUNPOWDER), old(potion, "typetest:tagonly"));
        assertSame(net.minecraft.world.item.Items.SPLASH_POTION, thrown.getItem());
        assertSame(type, PotionUtils.getPotionFromItem(Stacks1122.fromModern(thrown)));
        assertEquals(type.mcc$modern(), thrown.get(DataComponents.POTION_CONTENTS).potion().orElseThrow(), "a potion of the game from here on");
        // no mix, no change; no other item, and nothing that is only called so
        var sugar = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SUGAR);
        assertFalse(stand.hasMix(old(potion, "typetest:tagonly"), sugar));
        assertFalse(stand.isInput(old(net.minecraft.world.item.Items.STICK, "typetest:tagonly")));
    }
}
