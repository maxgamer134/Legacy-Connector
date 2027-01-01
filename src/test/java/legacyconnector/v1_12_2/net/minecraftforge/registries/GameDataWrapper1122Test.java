package legacyconnector.v1_12_2.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.potion.Potion;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.VillagerRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122;

/** Forge 1.12.2's GameData.getWrapper: every registry as a legacy numbered registry, the same view the vanilla classes hold. */
class GameDataWrapper1122Test {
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
    void vanillaRegistriesAnswerTheViewTheirClassHolds() {
        assertSame(Block.REGISTRY, GameData.getWrapper(Block.class));
        assertSame(Item.REGISTRY, GameData.getWrapper(Item.class));
        assertSame(Potion.REGISTRY, GameData.getWrapper(Potion.class));
        assertSame(Enchantment.REGISTRY, GameData.getWrapper(Enchantment.class));
        assertSame(SoundEvent.REGISTRY, GameData.getWrapper(SoundEvent.class));
        assertSame(Biome.REGISTRY, GameData.getWrapper(Biome.class));
        assertSame(Block.REGISTRY, GameData.getWrapperDefaulted(Block.class));
    }

    @Test
    void onlyBlocksItemsAndPotionTypesHaveADefault() {
        var unknown = new ResourceLocation("lcwrapper", "nothing");
        // Forge's defaulted wrappers: air for blocks and items
        assertSame(Blocks.AIR, Block.REGISTRY.getObject(unknown));
        // the others answer null for a name nobody registered, as Forge's NamespacedWrapper did
        assertNull(Potion.REGISTRY.getObject(unknown));
        assertNull(Enchantment.REGISTRY.getObject(unknown));
        assertNull(SoundEvent.REGISTRY.getObject(unknown));
        assertNull(Biome.REGISTRY.getObject(unknown));
        assertNull(GameData.getWrapper(VillagerRegistry.VillagerProfession.class).getObject(unknown));
    }

    /** ForgeRegistry.getKey: {@code names.inverse().get(value)}, and the registry's default key when that is null. */
    @Test
    void anObjectNobodyRegisteredHasTheNameOfTheDefault() {
        var air = new ResourceLocation("air");
        var loose = new Block(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
        assertEquals(air, Block.REGISTRY.getNameForObject(loose), "a mod hashes the name of a block it has not registered yet");
        assertEquals(air, Block.REGISTRY.getNameForObject(null));
        assertEquals(air, legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS.getKey(loose));
        assertEquals(new ResourceLocation("stone"), Block.REGISTRY.getNameForObject(Blocks.STONE));
        assertTrue(!Registries1122.BLOCKS.containsValue(loose), "the layer itself still tells it from a registered one");
        // items, potions and the rest were made without a default
        assertNull(Item.REGISTRY.getNameForObject(new Item()));
        assertNull(Item.REGISTRY.getNameForObject(null));
        assertNull(Potion.REGISTRY.getNameForObject(null));
    }

    @Test
    void theProfessionWrapperWalksVanillaAndModProfessions() {
        var wrapper = GameData.getWrapper(VillagerRegistry.VillagerProfession.class);
        assertNotNull(wrapper);
        assertSame(wrapper, GameData.getWrapper(VillagerRegistry.VillagerProfession.class));
        var profession = new VillagerRegistry.VillagerProfession("lcwrapper:digger", "lcwrapper:digger.png", "lcwrapper:zombie_digger.png");
        Registries1122.VILLAGER_PROFESSIONS.register(profession);
        List<Object> walked = new ArrayList<>();
        for (Object p : wrapper) walked.add(p);
        assertTrue(walked.contains(VillagerRegistry.FARMER));
        assertTrue(walked.contains(profession));
        var name = new ResourceLocation("lcwrapper", "digger");
        assertSame(profession, wrapper.getObject(name));
        assertEquals(name, wrapper.getNameForObject(profession));
        assertEquals(Registries1122.VILLAGER_PROFESSIONS.getID(profession), wrapper.getIDForObject(profession));
    }

    @Test
    void theSlaveMapsFollowTheirRegistries() {
        var entry = new DataSerializerEntry(legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT);
        entry.setRegistryName(new ResourceLocation("lcwrapper", "varint"));
        Registries1122.DATA_SERIALIZERS.register(entry);
        assertSame(entry, GameData.getSerializerMap().get(legacyconnector.v1_12_2.net.minecraft.network.datasync.DataSerializers.VARINT));
        assertNotNull(GameData.getEntityClassMap());
    }
}
