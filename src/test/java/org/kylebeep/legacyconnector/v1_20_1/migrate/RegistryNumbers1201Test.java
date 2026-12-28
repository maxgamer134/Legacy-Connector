package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Misc1182;

/** An entry of any registry, static or the world's, written to a packet's buffer the ways 1.18.2 to 1.20.1 mods did, reads back as the same entry (#483). */
@SuppressWarnings({"unchecked", "rawtypes"})
class RegistryNumbers1201Test {
    private static final Identifier OWN = Identifier.fromNamespaceAndPath("numbers_test", "own");
    private static final PaintingVariant IN_CODE = new PaintingVariant(2, 1, OWN);
    private static final PaintingVariant IN_WORLD = new PaintingVariant(2, 1, Identifier.fromNamespaceAndPath("numbers_test", "from_file"));
    private static RegistryAccess world;

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        HolderLookup.Provider vanilla = VanillaRegistries.createLookup();
        List<Registry<?>> registries = new ArrayList<>();
        vanilla.listRegistries().filter(key -> !BuiltInRegistries.REGISTRY.containsKey(key.location())).forEach(key -> registries.add(copy(vanilla, (ResourceKey) key)));
        world = new RegistryAccess.ImmutableRegistryAccess(registries).freeze();
        DataDrivenEntries1201.record(Registries.PAINTING_VARIANT, OWN, () -> IN_CODE);
    }

    private static Registry<?> copy(HolderLookup.Provider vanilla, ResourceKey key) {
        MappedRegistry copy = new MappedRegistry(key, com.mojang.serialization.Lifecycle.stable());
        ((HolderLookup.RegistryLookup<Object>) vanilla.lookupOrThrow(key)).listElements().forEach(e -> copy.register(e.key(), e.value(), RegistrationInfo.BUILT_IN));
        if (key == (Object) Registries.PAINTING_VARIANT) copy.register(ResourceKey.create(key, OWN), IN_WORLD, RegistrationInfo.BUILT_IN);
        if (key == (Object) Registries.BIOME) copy.register(ResourceKey.create(key, OWN), biome(), RegistrationInfo.BUILT_IN);
        return copy.freeze();
    }

    private static net.minecraft.world.level.biome.Biome biome() {
        return new net.minecraft.world.level.biome.Biome.BiomeBuilder().hasPrecipitation(true).temperature(0.5F).downfall(0.5F)
                .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(1).waterColor(2).waterFogColor(3).skyColor(4).build())
                .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY)
                .generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build();
    }

    /** A 1.19.2 mod asks for the key of its biome in the world: {@code getKey(getID(biome))}, with the object it registered in code. */
    @Test
    void aBiomeRegisteredInCodeHasItsNumberInTheWorld() {
        net.minecraft.world.level.biome.Biome inCode = biome();
        org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192.registerData(Registries.BIOME, OWN, inCode);
        ForgeRegistry biomes = (ForgeRegistry) ForgeRegistries.BIOMES;
        int number = biomes.getID(inCode);
        assertEquals(OWN, biomes.getKey(number));
        assertEquals("ResourceKey[minecraft:worldgen/biome / numbers_test:own]", "" + MemberGaps1201.registryKeyById(biomes, number));
    }

    @BeforeEach
    void join() {
        MigrateContext.remember(world);
    }

    @AfterEach
    void leaveTheWorld() {
        WorldStateReset.serverStopped();
        LegacyEnchantments.resetDeferred();
    }

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
    }

    @Test
    void everyEntryOfEveryRegistryReadsBackByNumber() {
        List<Registry<?>> all = new ArrayList<>();
        BuiltInRegistries.REGISTRY.forEach(all::add);
        world.registries().forEach(e -> all.add(e.value()));
        int entries = 0;
        for (Registry registry : all) {
            if (registry.key() == (Object) Registries.ENCHANTMENT) registry = HolderCompat.enchantmentRegistry();
            Identifier name = registry.key().location();
            for (Object entry : registry) {
                FriendlyByteBuf buf = buffer();
                MiscCompat.writeId(buf, registry, entry);
                assertEquals(entry, MiscCompat.readById(buf, registry), () -> name + " " + entry);
                buf.writeResourceLocation(name);
                MiscCompat.writeId(buf, registry, entry);
                assertEquals(entry, ForgeApi1201.readRegistryIdAny(buf), () -> name + " " + entry);
                assertEquals(0, buf.readableBytes());
                entries++;
            }
        }
        assertTrue(entries > 3000, "only " + entries);
    }

    @Test
    void everyForgeRegistryReadsBackWhatItWrote() throws Exception {
        int handles = 0;
        for (var field : ForgeRegistries.class.getFields()) {
            if (!IForgeRegistry.class.isAssignableFrom(field.getType()) || !(field.get(null) instanceof ForgeRegistry registry)) continue;
            Identifier key = registry.getRegistryName();
            Registry<?> entries = RegistryNumbers1201.named(key);
            if (entries == null) continue; // NeoForge's own registries, which only a loading game makes
            handles++;
            for (Object entry : entries) {
                FriendlyByteBuf buf = buffer();
                ForgeApi1201.writeRegistryIdUnsafe(buf, registry, entry);
                ForgeApi1201.writeRegistryId(buf, registry, entry);
                assertEquals(entry, ForgeApi1201.readRegistryIdUnsafe(buf, registry), field.getName());
                assertEquals(entry, ForgeApi1201.readRegistryId(buf, registry), field.getName());
                assertEquals(0, buf.readableBytes());
            }
        }
        assertTrue(handles > 15, "only " + handles);
    }

    /** The world holds its own object of a mod's painting, read from the generated file: the mod's object travels under that one's number. */
    @Test
    void aModsOwnPaintingTravelsAsTheWorldsEntry() {
        Registry<PaintingVariant> field = (Registry<PaintingVariant>) RoundCompat.paintingVariants();
        FriendlyByteBuf buf = buffer();
        ForgeApi1201.writeRegistryIdUnsafe(buf, ForgeRegistries.PAINTING_VARIANTS, IN_CODE);
        Misc1182.writeRegistryId(buf, IN_CODE);
        MiscCompat.writeId(buf, field, IN_CODE);
        MiscCompat.writeId(buf, world.registryOrThrow(Registries.PAINTING_VARIANT), IN_CODE);
        assertSame(IN_WORLD, ForgeApi1201.readRegistryIdUnsafe(buf, ForgeRegistries.PAINTING_VARIANTS));
        assertSame(IN_WORLD, ForgeApi1201.readRegistryIdAny(buf));
        assertSame(IN_WORLD, MiscCompat.readById(buf, field));
        assertSame(IN_WORLD, MiscCompat.readById(buf, field));
        assertEquals(field.getId(IN_WORLD), field.getId(IN_CODE));
    }

    @Test
    void enchantmentsTravelThroughTheWorldsRegistryAndAsHolders() {
        LegacyEnchantment fortune = ForgeRegistries.ENCHANTMENTS.getValue(Identifier.withDefaultNamespace("fortune"));
        Registry real = world.registryOrThrow(Registries.ENCHANTMENT);
        Registry view = HolderCompat.enchantmentRegistry();
        FriendlyByteBuf buf = buffer();
        MiscCompat.writeId(buf, real, fortune);
        assertEquals(fortune, MiscCompat.readById(buf, real));
        assertEquals(real.getId(real.get(Identifier.withDefaultNamespace("fortune"))), view.getIdOrThrow(fortune));
        var holders = view.asHolderIdMap();
        var holder = (net.minecraft.core.Holder<?>) holders.byId(view.getId(fortune));
        assertInstanceOf(LegacyEnchantment.class, holder.value());
        assertEquals(view.getId(fortune), holders.getId(holder));
        RemovedMembers1201.simpleId(view).codec().encode(new net.minecraft.network.RegistryFriendlyByteBuf(buf, world), fortune);
        assertEquals(fortune, RemovedMembers1201.simpleId(view).codec().decode(new net.minecraft.network.RegistryFriendlyByteBuf(buf, world)));
    }

    @Test
    void aStrangerIsRefusedWhereItIsWritten() {
        PaintingVariant stranger = new PaintingVariant(9, 9, Identifier.fromNamespaceAndPath("numbers_test", "stranger"));
        assertThrows(IllegalArgumentException.class, () -> MiscCompat.writeId(buffer(), world.registryOrThrow(Registries.PAINTING_VARIANT), stranger));
    }
}
