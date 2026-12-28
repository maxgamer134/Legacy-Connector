package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.DefaultedMappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * A mod registry with a default id the mod never registers (Forbidden Arcanus' item modifiers, default {@code forbidden_arcanus:null}, read for every
 * item's name): Forge answered null for an absent name; 1.21.1's defaulted registry threw ("this.defaultValue is null") and the integrated server
 * stopped at start.
 */
class DefaultedLookup1182Test {
    @Test
    void anAbsentNameIsTheDefaultEntryOrNullNeverAnException() {
        ResourceKey<net.minecraft.core.Registry<String>> key = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("test", "modifiers"));
        DefaultedMappedRegistry<String> r = new DefaultedMappedRegistry<>("test:null", key, Lifecycle.stable(), false);
        String fiery = "fiery";
        r.register(ResourceKey.create(key, Identifier.fromNamespaceAndPath("test", "fiery")), fiery, RegistrationInfo.BUILT_IN);

        assertSame(fiery, ForgeRegistry.mcc$get(r, Identifier.fromNamespaceAndPath("test", "fiery")));
        assertNull(ForgeRegistry.mcc$get(r, Identifier.fromNamespaceAndPath("test", "absent")), "no default entry: null, as Forge answered");
        assertNull(ForgeRegistry.mcc$get(r, null));
        assertSame(fiery, ForgeRegistry.mcc$byId(r, r.getId(fiery)));
        assertNull(ForgeRegistry.mcc$byId(r, 99));

        String none = "none";
        r.register(ResourceKey.create(key, Identifier.fromNamespaceAndPath("test", "null")), none, RegistrationInfo.BUILT_IN);
        assertSame(none, ForgeRegistry.mcc$get(r, Identifier.fromNamespaceAndPath("test", "absent")), "a registered default entry answers absent names");
    }
}
