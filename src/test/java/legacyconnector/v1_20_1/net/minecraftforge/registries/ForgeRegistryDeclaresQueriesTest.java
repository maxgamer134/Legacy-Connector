package legacyconnector.v1_20_1.net.minecraftforge.registries;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Modifier;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/**
 * Forge 1.20.1's {@code ForgeRegistry} declares its queries itself, and mods' mixins on it shadow them ({@code isEmpty}, {@code getKey}) or inject into
 * them ({@code getValues}). Mixin looks for those methods in the target class, so the stand-in has to declare them there with a body: a declaration only in
 * the interface, or a body only in the concrete subclass, fails the shadow or skips the injection.
 */
class ForgeRegistryDeclaresQueriesTest {
    @Test
    void theQueriesAreConcreteMethodsOfForgeRegistry() {
        for (var m : new Object[][] {
                {"isEmpty", new Class<?>[0]},
                {"getValues", new Class<?>[0]},
                {"getKeys", new Class<?>[0]},
                {"getEntries", new Class<?>[0]},
                {"getKey", new Class<?>[] {Object.class}},
                {"getValue", new Class<?>[] {Identifier.class}},
                {"containsKey", new Class<?>[] {Identifier.class}},
                {"iterator", new Class<?>[0]},
                {"getRegistryKey", new Class<?>[0]},
                {"getRegistryName", new Class<?>[0]},
                {"tags", new Class<?>[0]},
                {"register", new Class<?>[] {Identifier.class, Object.class}},
                {"register", new Class<?>[] {String.class, Object.class}}}) {
            var method = assertDoesNotThrow(() -> ForgeRegistry.class.getDeclaredMethod((String) m[0], (Class<?>[]) m[1]), (String) m[0]);
            assertFalse(Modifier.isAbstract(method.getModifiers()), (String) m[0]);
        }
    }

    @Test
    void theConcreteRegistryDoesNotOverrideThem() {
        // an override in the subclass would bypass a mixin injected into ForgeRegistry's own method
        for (String name : new String[] {"isEmpty", "getValues", "getKeys", "getEntries", "iterator", "getRegistryKey", "getRegistryName", "tags"}) {
            for (var m : ForgeRegistryWrapper.class.getDeclaredMethods()) {
                assertFalse(m.getName().equals(name) && m.getParameterCount() == 0 && !m.isSynthetic(), name);
            }
        }
    }
}
