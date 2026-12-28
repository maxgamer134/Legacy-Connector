package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.20.1 mods register ingredient serializers whenever they like, often in common setup, after NeoForge froze its registries. The type must still
 * enter NeoForge's ingredient type registry then, so {@code typeFor} answers a bound holder (before: "Unregistered holder in ... ingredient_serializer"
 * when a recipe with the ingredient was written, "Unknown registry key" when one was read).
 */
class CraftingHelperLateType1201Test {
    /**
     * The game's bootstrap reads FML's side and loading mod list (NeoForge builds its feature flags from the mod list); without them it failed when this
     * class ran first in a JVM, and every later test there found {@code Blocks} uninitialisable. Set as the other bootstrapping tests set them.
     */
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A 1.20.1 serializer whose ingredients are plain ones. */
    private static final class Serializer implements IIngredientSerializer<Ingredient> {
        @Override
        public Ingredient parse(FriendlyByteBuf buffer) {
            return Ingredient.EMPTY;
        }

        @Override
        public Ingredient parse(JsonObject json) {
            return Ingredient.EMPTY;
        }

        @Override
        public void write(FriendlyByteBuf buffer, Ingredient ingredient) {
        }
    }

    @Test
    void aTypeRegisteredIntoAFrozenRegistryIsBound() {
        MappedRegistry<IngredientType<?>> registry = new MappedRegistry<>(ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("test", "types")),
                Lifecycle.stable());
        registry.freeze();
        Serializer serializer = new Serializer();
        Identifier id = Identifier.fromNamespaceAndPath("mod", "late");
        CraftingHelper.registerType(registry, id, CraftingHelper.typeFor(serializer));

        assertTrue(registry.frozen, "the registry is frozen again afterwards");
        assertSame(CraftingHelper.typeFor(serializer), registry.getValue(id));
        assertTrue(registry.wrapAsHolder(CraftingHelper.typeFor(serializer)).isBound());

        // the same id again (Forge's map allowed it): no duplicate key, the first type stays
        CraftingHelper.registerType(registry, id, CraftingHelper.typeFor(new Serializer()));
        assertSame(CraftingHelper.typeFor(serializer), registry.getValue(id));
    }

    @Test
    void registerAfterTheRegistriesFrozeGivesTheIngredientANamedType() {
        @SuppressWarnings({"unchecked", "rawtypes"})
        Registry<IngredientType<?>> types = (Registry) NeoForgeRegistries.INGREDIENT_TYPES;
        if (types instanceof MappedRegistry<?> mapped && !mapped.frozen) mapped.freeze();
        Serializer serializer = new Serializer();
        Identifier id = Identifier.fromNamespaceAndPath("mod", "common_setup");
        CraftingHelper.register(id, serializer);

        assertEquals(id, types.getKey(CraftingHelper.typeFor(serializer)));
        assertEquals(id, CraftingHelper.getID(serializer));
        // the dispatch codec NeoForge writes a custom ingredient's "type" with
        assertEquals("mod:common_setup", types.byNameCodec().encodeStart(JsonOps.INSTANCE, CraftingHelper.typeFor(serializer)).getOrThrow().getAsString());
    }
}
