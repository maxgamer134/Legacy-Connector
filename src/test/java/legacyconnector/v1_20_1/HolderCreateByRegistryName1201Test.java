package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code RegistryObject.create(name, registryName, modid)}: the holder names the registry; Forge's own registry names become NeoForge's. */
class HolderCreateByRegistryName1201Test {
    @BeforeAll
    static void boot() throws Exception {
        var dist = FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, Dist.CLIENT);
        LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void forgeRegistryNamesAreNeoForgesWhereOneExists() throws Exception {
        var m = legacyconnector.v1_20_1.ForgeApiTail1201.class.getDeclaredMethod("hostRegistryName", Identifier.class);
        m.setAccessible(true);
        assertEquals(Identifier.parse("neoforge:fluid_type"), m.invoke(null, Identifier.parse("forge:fluid_type")));
        assertEquals(Identifier.parse("forge:no_such_registry"), m.invoke(null, Identifier.parse("forge:no_such_registry")));
        assertEquals(Identifier.parse("mymod:actions"), m.invoke(null, Identifier.parse("mymod:actions")));
        // ATM7 run 27: Registrate's enchantment holders (Create's capacity, potato recovery) read the registry the legacy enchantments live in
        assertEquals(Identifier.parse("legacyconnector:legacy_enchantment"), m.invoke(null, Identifier.parse("minecraft:enchantment")));
        var holder = legacyconnector.v1_20_1.ForgeApiTail1201.holderCreateWithRegistryName(Identifier.parse("mymod:a"), Identifier.parse("mymod:actions"), "mymod");
        assertEquals(Identifier.parse("mymod:actions"), holder.getKey().registry());
        assertEquals(Identifier.parse("mymod:a"), holder.getId());
    }
}
