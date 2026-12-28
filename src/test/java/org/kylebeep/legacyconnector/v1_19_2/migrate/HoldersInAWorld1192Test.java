package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A holder of something a mod registered in code is valid in its registry before and in a world (Mythic Botany's holders ask with isValidInRegistry). */
class HoldersInAWorld1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @AfterEach
    void noServer() throws Exception {
        server(null);
    }

    @Test
    void aRegisteredHolderStaysValidInItsRegistry() throws Exception {
        Registry<StructureSet> standIn = BuiltinRegistries1192.standIn(Registries.STRUCTURE_SET);
        var holder = BuiltinRegistries1192.register(standIn, Identifier.parse("somemod:ruins"),
                new StructureSet(List.of(), new net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement(8, 4,
                        net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType.LINEAR, 1)));
        HolderOwner<?> owner = standIn.holderOwner();
        assertSame(standIn, HolderSets1192.registryOf(owner));
        assertTrue(valid(holder, owner));

        MappedRegistry<StructureSet> world = new MappedRegistry<>(Registries.STRUCTURE_SET, Lifecycle.stable());
        server(new RegistryAccess.ImmutableRegistryAccess(List.of(world)).freeze());
        assertNotSame(owner, standIn.holderOwner(), "the stand-in answers for the world now");
        assertTrue(valid(holder, owner), "still written with the registries it was registered into");
        assertFalse(valid(holder, world.holderOwner()), "it is no holder of the world");
        assertNotNull(HolderSets1192.registryOf(world.holderOwner()));
        assertNull(HolderSets1192.registryOf(new HolderOwner<Object>() {}));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean valid(net.minecraft.core.Holder<StructureSet> holder, HolderOwner<?> owner) {
        // what the bridge of a mod's own canSerializeIn does (mc-bridges.tsv)
        return HolderSets1192.isValidInRegistry(holder, (Registry) HolderSets1192.registryOf(owner));
    }

    /** A server that only knows its registries. */
    private static void server(RegistryAccess.Frozen access) throws Exception {
        MinecraftServer server = null;
        if (access != null) {
            var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            var unsafe = (sun.misc.Unsafe) f.get(null);
            server = (MinecraftServer) unsafe.allocateInstance(net.minecraft.server.dedicated.DedicatedServer.class);
            unsafe.putObject(server, unsafe.objectFieldOffset(MinecraftServer.class.getDeclaredField("registries")),
                    new LayeredRegistryAccess<>(List.of(RegistryLayer.values())).replaceFrom(RegistryLayer.WORLDGEN, access));
        }
        var current = ServerLifecycleHooks.class.getDeclaredField("currentServer");
        current.setAccessible(true);
        current.set(null, server);
    }
}
