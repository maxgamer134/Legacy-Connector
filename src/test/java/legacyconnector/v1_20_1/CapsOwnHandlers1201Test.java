package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityDispatcher;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityToken;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.energy.EnergyStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A provider that hands out its object for whatever is asked does not take the place of another mod's handler. */
class CapsOwnHandlers1201Test {
    public interface Music {}

    public static final class Playing implements Music {}

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ICapabilityProvider always(Object value) {
        return new ICapabilityProvider() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                return LazyOptional.of(() -> (T) value);
            }
        };
    }

    @Test
    void theHandlerOfTheAskedTypeIsAnswered() {
        var music = new Playing();
        var energy = new EnergyStorage(10);
        var providers = new java.util.LinkedHashMap<ResourceLocation, ICapabilityProvider>();
        providers.put(ResourceLocation.parse("test:music"), always(music));
        providers.put(ResourceLocation.parse("test:energy"), always(energy));
        var dispatcher = new CapabilityDispatcher(providers, java.util.List.of());
        assertSame(energy, dispatcher.getCapability(ForgeCapabilities.ENERGY, null).resolve().orElseThrow());
        Capability<Music> cap = CapabilityManager.get(new CapabilityToken<Music>() {});
        CapabilityManager.INSTANCE.register(Music.class);
        assertSame(music, dispatcher.getCapability(cap, null).resolve().orElseThrow());
        assertEquals(false, dispatcher.getCapability(ForgeCapabilities.ITEM_HANDLER, null).isPresent());
    }
}
