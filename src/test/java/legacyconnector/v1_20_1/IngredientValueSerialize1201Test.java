package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1's {@code Ingredient.Value.serialize()} was abstract: a mod's own value class wrote its own JSON (a counted tag value with its count). The layer
 * answered every call through the game's value codec, which knows the item and tag values only, so a mod's value failed or lost its fields.
 */
class IngredientValueSerialize1201Test {
    @BeforeAll
    static void bootstrap() throws ReflectiveOperationException {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A mod's value as a translated 1.20.1 class looks: it implements the 1.21.1 interface and keeps its own serialize(). */
    static final class CountedTagValue implements Ingredient.Value {
        @Override
        public Collection<ItemStack> getItems() {
            return List.of(new ItemStack(Items.STONE, 3));
        }

        public JsonObject serialize() {
            JsonObject o = new JsonObject();
            o.addProperty("tag", "c:stones");
            o.addProperty("count", 3);
            return o;
        }
    }

    @Test
    void aModsValueWritesItsOwnJson() {
        JsonObject json = ForgeApiTail1201.ingredientValueSerialize(new CountedTagValue());
        assertEquals("c:stones", json.get("tag").getAsString());
        assertEquals(3, json.get("count").getAsInt());
    }

    @Test
    void theGamesItemValueStillGoesThroughTheCodec() {
        Ingredient.Value value = new Ingredient.ItemValue(new ItemStack(Items.DIRT));
        assertEquals("minecraft:dirt", ForgeApiTail1201.ingredientValueSerialize(value).get("item").getAsString());
    }

    /** A call on the item or tag value itself is translated to a helper that takes exactly that class. */
    @Test
    void aCallOnTheValuesOwnClassIsAnsweredToo() {
        assertEquals("minecraft:dirt", ForgeApiTail1201.ingredientValueSerialize(new Ingredient.ItemValue(new ItemStack(Items.DIRT))).get("item").getAsString());
        assertEquals("minecraft:planks", ForgeApiTail1201.ingredientValueSerialize(new Ingredient.TagValue(net.minecraft.tags.ItemTags.PLANKS)).get("tag").getAsString());
    }
}
