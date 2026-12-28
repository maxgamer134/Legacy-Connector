package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.Potions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat;

/** An unknown entry of a registry that had a default until 1.20.1 answers the default, as Forge's registry did (a block entity saving the id of a null potion). */
class DefaultedRegistryAnswers1201Test {
    private static final Identifier EMPTY = Identifier.withDefaultNamespace("empty"), UNKNOWN = Identifier.fromNamespaceAndPath("m", "none");

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    @SuppressWarnings("unchecked")
    void thePotionRegistryFieldKeepsItsDefault() {
        DefaultedRegistry<Potion> potions = (DefaultedRegistry<Potion>) RoundCompat.defaulted(BuiltInRegistries.POTION);
        Potion water = Potions.WATER.value(), luck = Potions.LUCK.value();
        assertEquals(EMPTY, potions.getKey(null));
        assertEquals(EMPTY, potions.getKey(new Potion()));
        assertSame(water, potions.getValue(UNKNOWN));
        assertSame(water, potions.getValue(EMPTY));
        assertSame(water, potions.getValue((Identifier) null));
        assertSame(water, potions.byId(-1));
        assertEquals(BuiltInRegistries.POTION.getId(water), potions.getId(new Potion()));
        assertEquals(Identifier.withDefaultNamespace("luck"), potions.getKey(luck));
        assertSame(luck, potions.getValue(Identifier.withDefaultNamespace("luck")));
        assertEquals(BuiltInRegistries.POTION.getId(luck), potions.getId(luck));
        assertEquals(java.util.Optional.empty(), potions.getOptional(UNKNOWN));
    }

    @Test
    void forgesRegistriesAnswerTheDefaultToo() {
        assertEquals(EMPTY, ForgeRegistries.POTIONS.getKey(null));
        assertEquals(EMPTY, ForgeRegistries.POTIONS.getDefaultKey());
        assertSame(Potions.WATER.value(), ForgeRegistries.POTIONS.getValue(UNKNOWN));
        assertEquals(false, ForgeRegistries.POTIONS.containsKey(UNKNOWN));
        assertEquals(Identifier.withDefaultNamespace("air"), ForgeRegistries.ITEMS.getKey(null));
        assertSame(Items.AIR, ForgeRegistries.ITEMS.getValue(UNKNOWN));
        assertNull(ForgeRegistries.MOB_EFFECTS.getKey(null), "a registry that never had a default");
        assertNull(ForgeRegistries.MOB_EFFECTS.getValue(UNKNOWN));
    }

    @Test
    void anUnknownValueHasTheNumberOfTheDefaultAndIsNotContained() {
        var potions = (legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry<Potion>) ForgeRegistries.POTIONS;
        int water = BuiltInRegistries.POTION.getId(Potions.WATER.value());
        assertEquals(water, potions.getID((Potion) null));
        assertEquals(water, potions.getID(new Potion()));
        assertEquals(-1, ((legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry<net.minecraft.world.effect.MobEffect>) ForgeRegistries.MOB_EFFECTS).getID((net.minecraft.world.effect.MobEffect) null));
        assertEquals(false, potions.containsValue(new Potion()));
        assertEquals(true, potions.containsValue(Potions.LUCK.value()));
        assertEquals(false, ForgeRegistries.MEMORY_MODULE_TYPES.containsValue(new net.minecraft.world.entity.ai.memory.MemoryModuleType<>(java.util.Optional.empty())),
                "its registry answers the id of the default for it");
        assertEquals(true, ForgeRegistries.ITEMS.containsValue(Items.STICK));
    }
}
