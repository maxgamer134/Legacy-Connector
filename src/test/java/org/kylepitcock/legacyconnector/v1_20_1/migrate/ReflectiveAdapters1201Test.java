package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.ConfigFormat;
import java.lang.reflect.Method;
import java.nio.file.Path;
import legacyconnector.v1_20_1.ForgeApi1201;
import net.neoforged.fml.config.ModConfig;
import org.junit.jupiter.api.Test;

/** Reflective lookups of Forge 1.20.1 config members (Zeta's early config load) get stand-ins that take the receiver first. */
class ReflectiveAdapters1201Test {
    @Test
    void forgeConfigMembersHaveStandIns() {
        Method set = Round7Compat.findMethod(ModConfig.class, "setConfigData", CommentedConfig.class);
        assertNotNull(set);
        assertTrue(ReflectiveAdapters1201.isAdapter(set));
        assertEquals(2, set.getParameterCount());
        Method setup = ReflectiveAdapters1201.find(legacyconnector.v1_20_1.net.minecraftforge.fml.config.ConfigFileTypeHandler.class, "setupConfigFile",
                ModConfig.class, Path.class, ConfigFormat.class);
        assertNotNull(setup);
        assertEquals(boolean.class, setup.getReturnType());
        assertNull(ReflectiveAdapters1201.find(ModConfig.class, "getSpec"));
        // Forge's private ModConfig.fireEvent(IConfigEvent) (Configured's ConfigHelper reads it in its static initializer)
        Method fire = Round7Compat.findMethod(ModConfig.class, "fireEvent", legacyconnector.v1_20_1.net.minecraftforge.fml.config.IConfigEvent.class);
        assertNotNull(fire);
        assertTrue(ReflectiveAdapters1201.isAdapter(fire));
        assertEquals(2, fire.getParameterCount());
    }

    @Test
    void invokeHandsTheReceiverToTheStandInFirst() throws Exception {
        Method set = ReflectiveAdapters1201.find(ModConfig.class, "setConfigData", CommentedConfig.class);
        // a null config is ignored by the stand-in; a wrong argument layout would throw IllegalArgumentException
        assertNull(ForgeApi1201.methodInvoke(set, null, CommentedConfig.inMemory()));
    }

    @Test
    void forgeRegistryObjectMembersHaveStandIns() throws Exception {
        // Registrate's RegistryEntry static initializer: RegistryObject.empty() and the two updateReference overloads, looked up by reflection
        Method empty = Round7Compat.findMethod(net.neoforged.neoforge.registries.DeferredHolder.class, "empty");
        assertTrue(ReflectiveAdapters1201.isAdapter(empty));
        assertEquals(net.neoforged.neoforge.registries.DeferredHolder.class, empty.getReturnType());
        assertEquals(1, empty.getParameterCount(), "takes the null receiver of the static call");
        // building the holder needs the game's registries (it tries to bind); the in-game run covers it
        Method update = Round7Compat.findMethod(net.neoforged.neoforge.registries.DeferredHolder.class, "updateReference",
                net.neoforged.neoforge.registries.RegisterEvent.class);
        assertTrue(ReflectiveAdapters1201.isAdapter(update));
        assertNull(ForgeApi1201.methodInvoke(update, null, (Object) null));
    }

    @Test
    void otherMethodsAreInvokedUnchanged() throws Exception {
        Method length = String.class.getMethod("length");
        assertEquals(3, ForgeApi1201.methodInvoke(length, "abc"));
    }

    @Test
    void aMissingGameMemberIsFoundAndFailsWhenCalled() {
        Method m = Round7Compat.findMethod(net.minecraft.core.BlockPos.class, "noSuchMemberIn1211", net.minecraft.core.BlockPos.class, boolean.class);
        assertTrue(ReflectiveAdapters1201.missingSymbol(m).contains("noSuchMemberIn1211"));
        var thrown = org.junit.jupiter.api.Assertions.assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> legacyconnector.v1_20_1.Early1201.methodInvoke(m, null, null, true));
        assertTrue(thrown.getCause() instanceof SoftLinkException);
        org.junit.jupiter.api.Assertions.assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> legacyconnector.v1_20_1.Reflect1201.methodInvoke(m, null, null, true));
    }

    @Test
    void aMissingMemberOfANonGameClassStillFailsTheLookup() {
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> Round7Compat.findMethod(ReflectiveAdapters1201Test.class, "noSuchMember"));
    }

    @Test
    void registrateHolderLookupsHaveStandIns() throws Exception {
        // Registrate's RegistryEntry.<clinit>: RegistryObject.empty() and the two updateReference overloads, read reflectively
        // (the holder itself looks its registry up when it is made, which needs a bootstrapped game: checked in the client run)
        Method empty = Round7Compat.findMethod(net.neoforged.neoforge.registries.DeferredHolder.class, "empty");
        assertTrue(ReflectiveAdapters1201.isAdapter(empty));
        assertEquals(net.neoforged.neoforge.registries.DeferredHolder.class, empty.getReturnType());
        Method update = Round7Compat.findMethod(net.neoforged.neoforge.registries.DeferredHolder.class, "updateReference",
                net.neoforged.neoforge.registries.RegisterEvent.class);
        assertTrue(ReflectiveAdapters1201.isAdapter(update));
        assertNull(ForgeApi1201.methodInvoke(update, null, (Object) null));
    }
}
