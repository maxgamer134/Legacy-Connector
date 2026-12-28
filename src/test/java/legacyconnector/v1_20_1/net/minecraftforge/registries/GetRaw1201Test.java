package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_20_1.ForgeApi1201;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Forge's {@code ForgeRegistry.getRaw(key)} (Ripples of the Past reads its power types with it while parsing advancement predicates, issue 659): the entry,
 * or null for an unknown id, never the default entry of a defaulted registry as {@code getValue} answers.
 */
class GetRaw1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void getRawAnswersTheEntryOrNull() {
        @SuppressWarnings("unchecked")
        ForgeRegistry<Object> items = (ForgeRegistry<Object>) (Object) ForgeApi1201.wrap(BuiltInRegistries.ITEM);
        assertSame(items.getValue(Identifier.withDefaultNamespace("stick")), items.getRaw(Identifier.withDefaultNamespace("stick")));
        assertNull(items.getRaw(Identifier.fromNamespaceAndPath("nomod", "nothing")), "no default (air) for an unknown id");
        assertSame(items.getValue(BuiltInRegistries.ITEM.getId(Items.STICK)), items.getRaw(BuiltInRegistries.ITEM.getId(Items.STICK)));
        assertNull(items.getRaw(null));
    }
}
