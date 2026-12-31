package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries;
import legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/**
 * A vanilla enchantment written with {@code writeRegistryIdUnsafe(ForgeRegistries.ENCHANTMENTS, e)} reads back as itself. It was written as -1 and read as
 * null, so the packet with Tinkers' Construct's modifiers (a map keyed by enchantments) failed on every client joined to a server (#483).
 */
class EnchantmentWireId1201Test {
    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var vanilla = VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
        var enchantments = new MappedRegistry<>(Registries.ENCHANTMENT, com.mojang.serialization.Lifecycle.stable());
        for (String p : List.of("protection", "fortune", "sweeping_edge")) {
            ResourceKey<Enchantment> k = ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace(p));
            enchantments.register(k, vanilla.getOrThrow(k).value(), RegistrationInfo.BUILT_IN);
        }
        enchantments.freeze();
        var dimensions = new MappedRegistry<>(Registries.DIMENSION_TYPE, com.mojang.serialization.Lifecycle.stable());
        dimensions.freeze();
        world = new RegistryAccess.ImmutableRegistryAccess(List.of(enchantments, dimensions)).freeze();
    }

    private static RegistryAccess world;

    @AfterEach
    void leaveTheWorld() {
        WorldStateReset.serverStopped();
        LegacyEnchantments.resetDeferred();
    }

    private static LegacyEnchantment named(String path) {
        return ForgeRegistries.ENCHANTMENTS.getValue(ResourceLocation.withDefaultNamespace(path));
    }

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
    }

    /** {@code BuiltInRegistries.ENCHANTMENT.wrapAsHolder(e).is(tag)}: the registry's holder knows its tags, one made for the wrapper has none. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void theHolderOfAnEnchantmentIsTheRegistrysOwn() {
        MigrateContext.remember(world);
        var tag = net.minecraft.tags.TagKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath("test", "sharp"));
        var real = world.registryOrThrow(Registries.ENCHANTMENT);
        real.bindTags(Map.of(tag, List.of(real.getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.withDefaultNamespace("fortune"))))));
        try {
            net.minecraft.core.Registry registry = HolderCompat.enchantmentRegistry();
            net.minecraft.core.Holder fortune = registry.wrapAsHolder(named("fortune"));
            assertTrue(fortune.is(tag));
            assertEquals(named("fortune"), fortune.value());
            net.minecraft.core.Holder again = registry.wrapAsHolder(named("fortune"));
            assertEquals(fortune, again, "the registry has one holder for it");
            assertEquals(1, new java.util.HashSet<>(List.of(fortune, again)).size(), "also as a key");
            org.junit.jupiter.api.Assertions.assertNotEquals(fortune, registry.wrapAsHolder(named("protection")));
            org.junit.jupiter.api.Assertions.assertFalse(registry.wrapAsHolder(named("protection")).is(tag));
        } finally {
            real.resetTags();
        }
    }

    /** 1.20.1's {@code getAvailableEnchantmentResults(power, stack, treasure)} has the world's enchantments to choose from, on a client too. */
    @Test
    void whatABookMayGetAtAPower() {
        assertTrue(EnchantCandidates1201.results(20, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK), true).isEmpty(), "no world yet");
        MigrateContext.remember(world);
        var found = EnchantCandidates1201.results(20, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOOK), true);
        assertEquals(List.of("fortune 1"), found.stream().filter(e -> e.enchantment.unwrapKey().orElseThrow().location().getPath().equals("fortune"))
                .map(e -> "fortune " + e.level).toList());
        found.clear(); // the caller's own list
    }

    @Test
    void everyFormReadsBackTheEnchantmentItWrote() {
        MigrateContext.remember(world);
        for (String path : List.of("protection", "fortune", "sweeping_edge")) {
            LegacyEnchantment e = named(path);
            FriendlyByteBuf buf = buffer();
            ForgeApi1201.writeRegistryIdUnsafe(buf, ForgeRegistries.ENCHANTMENTS, e);
            ForgeApi1201.writeRegistryId(buf, ForgeRegistries.ENCHANTMENTS, e);
            ForgeApi1201.writeRegistryId(buf, ForgeRegistries.ENCHANTMENTS, e);
            org.kylebeep.legacyconnector.v1_18_2.migrate.Misc1182.writeRegistryId(buf, e);
            ForgeApi1201.writeRegistryIdUnsafeKey(buf, ForgeRegistries.ENCHANTMENTS, ResourceLocation.withDefaultNamespace(path));
            assertEquals(e, ForgeApi1201.readRegistryIdUnsafe(buf, ForgeRegistries.ENCHANTMENTS), path);
            assertEquals(e, ForgeApi1201.readRegistryId(buf, ForgeRegistries.ENCHANTMENTS), path);
            assertEquals(e, ForgeApi1201.readRegistryIdAny(buf), path);
            assertEquals(e, ForgeApi1201.readRegistryIdAny(buf), path);
            assertEquals(e, ForgeApi1201.readRegistryIdUnsafe(buf, ForgeRegistries.ENCHANTMENTS), path);
            assertEquals(0, buf.readableBytes());
        }
    }

    @Test
    void theRegistrysNumbersAreTheWorldsNumbers() {
        MigrateContext.remember(world);
        ForgeRegistry<LegacyEnchantment> registry = (ForgeRegistry<LegacyEnchantment>) ForgeRegistries.ENCHANTMENTS;
        LegacyEnchantment fortune = named("fortune");
        assertEquals(1, registry.getID(fortune));
        assertEquals(1, registry.getID(ResourceLocation.withDefaultNamespace("fortune")));
        assertEquals(fortune, registry.getValue(1));
        assertEquals(ResourceLocation.withDefaultNamespace("fortune"), registry.getKey(1));
        assertTrue(registry.getValue(99) == null);
    }
}
