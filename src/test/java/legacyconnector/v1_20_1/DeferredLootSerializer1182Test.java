package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonObject;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.loot.GlobalLootModifierSerializer1182;

/**
 * ATM7 run 80: a Forge 1.18.2 loot modifier serializer registered through a deferred register reached NeoForge's registry of map codecs as itself
 * (ClassCastException when the modifier files loaded); the registry's own register path already converted it.
 */
class DeferredLootSerializer1182Test {
    static final class Serializer extends GlobalLootModifierSerializer1182<IGlobalLootModifier> {
        @Override
        public IGlobalLootModifier read(Identifier location, JsonObject object, LootItemCondition[] conditions) {
            return null;
        }

        @Override
        public JsonObject write(IGlobalLootModifier instance) {
            return new JsonObject();
        }
    }

    @Test
    void aDeferredLootSerializerIsRegisteredAsItsMapCodec() {
        Serializer serializer = new Serializer();
        Object value = ForgeApi1201.deferredValue(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, serializer);
        assertInstanceOf(MapCodec.class, value);
        assertSame(serializer.codec(), value);
    }
}
