package legacyconnector.v1_12_2.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.12.2 took any text as a sound's name; the loader writes the keys of a mod's sounds.json without the characters a name may not have today. */
class SoundNames1122Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aNameWithASpacePlaysTheKeyTheLoaderWrote() {
        SoundEvent roar = new SoundEvent(new ResourceLocation("somemod", "Big roar"));
        roar.setRegistryName(new ResourceLocation("somemod", "Big roar"));
        assertEquals("somemod:big_roar", roar.mcc$event().location().toString());
        assertSame(roar.mcc$event(), roar.mcc$event());
    }
}
