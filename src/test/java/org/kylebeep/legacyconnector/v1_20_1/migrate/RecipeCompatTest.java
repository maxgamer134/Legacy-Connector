package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.server.Bootstrap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RecipeCompatTest {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void legacyBaseDurabilityDoesNotReenterTheStackDamageHook() throws ReflectiveOperationException {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        // The vanilla item registry is frozen by bootstrap; this fixture needs no registry entry.
        var item = (DynamicDurabilityItem) ((sun.misc.Unsafe) field.get(null)).allocateInstance(DynamicDurabilityItem.class);
        assertEquals(Items.IRON_PICKAXE.getDefaultInstance().getMaxDamage(), MiscCompat.getMaxDamage(item));
        assertTrue(MiddleCompat.canBeDepleted(item));
        assertEquals(777, item.getMaxDamage(ItemStack.EMPTY));
        assertFalse(MiddleCompat.canBeDepleted(Items.STICK));
    }

    /** An item that says it wears down and keeps its durability in the stack: no max_damage component, damage taken by its own hook. */
    @Test
    void anItemsOwnCanBeDepletedIsAskedThroughAnItemReference() throws ReflectiveOperationException {
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) field.get(null);
        var wears = (OwnDurabilityItem) unsafe.allocateInstance(OwnDurabilityItem.class);
        wears.answer = true;
        var never = (OwnDurabilityItem) unsafe.allocateInstance(OwnDurabilityItem.class);
        assertTrue(MiddleCompat.canBeDepleted(wears));
        assertFalse(MiddleCompat.superCanBeDepleted(wears), "super.canBeDepleted() is the durability of the properties");
        assertFalse(MiddleCompat.canBeDepleted(never));
        assertEquals(Boolean.TRUE, LegacyDurability1201.answerOf(wears, new ItemStack(Items.STICK)));
        assertEquals(Boolean.FALSE, LegacyDurability1201.answerOf(never, new ItemStack(Items.STICK)));
        assertEquals(null, LegacyDurability1201.answerOf(Items.STICK, new ItemStack(Items.STICK)), "any other item keeps 1.21.1's rule");
    }

    private static final class OwnDurabilityItem extends Item implements LegacyDepletable {
        private boolean answer;

        private OwnDurabilityItem() {
            super(new Item.Properties());
        }

        @Override
        public net.minecraft.core.component.DataComponentMap components() {
            return Items.STICK.components();
        }

        @Override
        public boolean canBeDepleted() {
            return answer;
        }
    }

    private static final class DynamicDurabilityItem extends Item {
        private DynamicDurabilityItem() {
            super(new Item.Properties());
        }

        @Override
        public net.minecraft.core.component.DataComponentMap components() {
            return Items.IRON_PICKAXE.components();
        }

        @Override
        public ItemStack getDefaultInstance() {
            throw new AssertionError("Base durability must not create a stack or enter its damage hook");
        }

        @Override
        public int getMaxDamage(ItemStack stack) {
            return MiddleCompat.canBeDepleted(this) ? 777 : 0;
        }
    }

    @Test
    void legacyRecipeFilteringPreservesHolderAndId() {
        var manager = new RecipeManager(RegistryAccess.EMPTY);
        var first = new RecipeHolder<>(ResourceLocation.parse("test:first"), recipe());
        var second = new RecipeHolder<>(ResourceLocation.parse("test:second"), recipe());
        manager.replaceRecipes(List.of(first, second));

        assertEquals(List.of(first.value(), second.value()), RecipeCompat.getAllRecipesFor(manager, RecipeType.CRAFTING));
        assertSame(second.value(), RecipeCompat.byKey(manager, second.id()).orElseThrow());
        RecipeCompat.replaceRecipes(manager, RecipeCompat.getRecipes(manager).stream().filter(r -> r != first.value()).toList());

        assertTrue(manager.byKey(first.id()).isEmpty());
        assertSame(second, manager.byKey(second.id()).orElseThrow());
    }

    private static ShapelessRecipe recipe() {
        return new ShapelessRecipe("", CraftingBookCategory.MISC, ItemStack.EMPTY, NonNullList.of(Ingredient.EMPTY));
    }

    @Test
    void legacyIngredientInvalidationCallsTheSubclassHookAndClearsTheHostCache() {
        class CachedIngredient extends legacyconnector.v1_20_1.net.minecraftforge.common.crafting.AbstractIngredient {
            int invalidations;

            @Override
            public legacyconnector.v1_20_1.net.minecraftforge.common.crafting.IIngredientSerializer<Ingredient> getSerializer() {
                throw new AssertionError("This test does not register a serializer");
            }

            @Override
            public void invalidate() {
                invalidations++;
            }

            void acknowledge() {
                markValid();
            }
        }
        var ingredient = new CachedIngredient();
        ingredient.acknowledge();
        ingredient.itemStacks = new ItemStack[] {ItemStack.EMPTY};
        assertFalse(ingredient.checkInvalidation());

        MiddleCompat.invalidateAll();

        assertTrue(ingredient.checkInvalidation());
        assertEquals(1, ingredient.invalidations);
        assertNull(ingredient.itemStacks);
        ingredient.acknowledge();
        assertFalse(ingredient.checkInvalidation());
    }
    /** A reshaped file of a type the hosted legacy mod serializes is read back in its mod's shape; one a 1.21.1 serializer reads stays reshaped. */
    @Test
    void hostedSerializersFilesKeepTheirModsShape() {
        com.google.gson.JsonObject hosted = com.google.gson.JsonParser.parseString(
                "{\"type\":\"examplemod:mixing\",\"results\":[{\"id\":\"examplemod:honey\",\"amount\":1000}],"
                        + "\"neoforge:conditions\":[{\"type\":\"neoforge:mod_loaded\",\"modid\":\"examplemod\"}],"
                        + "\"legacyconnector:original\":{\"results\":[{\"fluid\":\"examplemod:honey\",\"amount\":1000}]}}").getAsJsonObject();
        com.google.gson.JsonObject modern = com.google.gson.JsonParser.parseString(
                "{\"type\":\"othermod:mixing\",\"results\":[{\"id\":\"othermod:honey\",\"amount\":1000}],"
                        + "\"legacyconnector:original\":{\"results\":[{\"fluid\":\"othermod:honey\",\"amount\":1000}]}}").getAsJsonObject();
        Map<ResourceLocation, com.google.gson.JsonElement> files = new java.util.HashMap<>();
        files.put(ResourceLocation.fromNamespaceAndPath("examplemod", "honey"), hosted);
        files.put(ResourceLocation.fromNamespaceAndPath("othermod", "honey"), modern);
        RecipeCompat.useHostedOriginals(files, type -> type.startsWith("examplemod:"));

        assertEquals("examplemod:mixing", hosted.get("type").getAsString());
        assertEquals("examplemod:honey", hosted.getAsJsonArray("results").get(0).getAsJsonObject().get("fluid").getAsString());
        assertFalse(hosted.has("legacyconnector:original"));
        assertTrue(hosted.has("neoforge:conditions"));
        assertTrue(modern.has("legacyconnector:original"));
        assertEquals("othermod:honey", modern.getAsJsonArray("results").get(0).getAsJsonObject().get("id").getAsString());
    }

    /** An old {@code fromJson(id, json)} a mod's own 1.21.1 build still has does not make it a reader of 1.20.1's recipe files. */
    @Test
    void nativeSerializerWithAnOldMethodReadsTheReshapedFile() {
        Object serializer = new OldMethodSerializer();
        assertTrue(RecipeCompat.hostedSerializer(serializer, c -> false), "a translated mod's serializer");
        assertFalse(RecipeCompat.hostedSerializer(serializer, c -> c == OldMethodSerializer.class), "an installed 1.21.1 mod's serializer");
    }

    public static final class OldMethodSerializer {
        public Object fromJson(ResourceLocation id, com.google.gson.JsonObject json) {
            return null;
        }
    }

    /**
     * ATM9 census: Theurgy's calcination recipes guarded by {@code not tag_empty} (even of {@code minecraft:dirt}) were missing in the pack. KubeJS reads
     * Forge's {@code RecipeManager.context} once, when the server's resources are created, and tests every recipe's conditions with it during the reload;
     * NeoForge injects the context only when the reload starts, so what it read was {@code IContext.EMPTY}. The context read early sees the tags the
     * manager gets later.
     */
    @Test
    void aRecipeManagerContextReadBeforeTheReloadSeesItsTags() {
        var manager = new RecipeManager(RegistryAccess.EMPTY);
        var early = RecipeCompat.recipeManagerContext(manager);
        var dirt = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, ResourceLocation.withDefaultNamespace("dirt"));
        net.minecraft.core.Holder<Item> holder = net.minecraft.core.registries.BuiltInRegistries.ITEM.wrapAsHolder(Items.DIRT);
        var loaded = new net.neoforged.neoforge.common.conditions.ICondition.IContext() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> Map<ResourceLocation, java.util.Collection<net.minecraft.core.Holder<T>>> getAllTags(
                    net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> registry) {
                return registry.equals(net.minecraft.core.registries.Registries.ITEM)
                        ? Map.of(dirt.location(), List.of((net.minecraft.core.Holder<T>) (Object) holder)) : Map.of();
            }
        };
        var notEmpty = new net.neoforged.neoforge.common.conditions.NotCondition(new net.neoforged.neoforge.common.conditions.TagEmptyCondition(dirt.location()));
        manager.injectContext(loaded, RegistryAccess.EMPTY);
        assertTrue(notEmpty.test(early), "a context read before the reload tests against the tags injected later");
        assertEquals(1, early.getTag(dirt).size());
    }

    /** A serializer whose library calls a method it does not have (a 1.20.1 mod beside a newer build of its library): its recipe fails, the data load goes on. */
    @Test
    void aSerializerWithALinkageErrorFailsOnlyItsRecipe() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("test", "tank");
        var broken = RecipeCompat.parsingRecipeFile(id, () -> {
            throw new AbstractMethodError("createInstance");
        });
        assertTrue(broken.isError());
        assertTrue(broken.error().orElseThrow().message().contains("createInstance"));
        var fine = com.mojang.serialization.DataResult.success(1);
        assertSame(fine, RecipeCompat.parsingRecipeFile(id, () -> fine));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> RecipeCompat.parsingRecipeFile(id, () -> {
            throw new IllegalStateException();
        }), "the recipe manager handles the others itself");
    }

    /** A legacy mod's recipe that makes the library's serializer throw (a sequenced step naming an unregistered item leaves it an empty list) fails alone. */
    @Test
    void aLegacyRecipeTheLibrarysReaderThrowsOnFailsAlone() {
        org.kylebeep.legacyconnector.core.problems.LegacyProblems.markLegacyNamespace("oldtrains");
        java.util.function.Supplier<com.mojang.serialization.DataResult<?>> reader = () -> {
            net.minecraft.core.NonNullList.create().set(0, "step");
            return com.mojang.serialization.DataResult.success(1);
        };
        var skipped = RecipeCompat.parsingRecipeFile(ResourceLocation.fromNamespaceAndPath("oldtrains", "track"), reader);
        assertTrue(skipped.error().orElseThrow().message().contains("IndexOutOfBounds"));
        org.junit.jupiter.api.Assertions.assertThrows(IndexOutOfBoundsException.class,
                () -> RecipeCompat.parsingRecipeFile(ResourceLocation.fromNamespaceAndPath("newtrains", "track"), reader), "another mod's recipe keeps the game's handling");
    }
}
