package org.kylebeep.legacyconnector.loader.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

public class SrgMethodOwnersTest {
    /** The table a {@code joined.tsrg} of these lines gives, its owners as the jars name them. */
    public static SrgMethodOwners of(Function<String, String> nameOf, String... tsrg) {
        return new SrgMethodOwners(SrgMethodOwners.table(List.of(tsrg), List.of()), nameOf, o -> o);
    }

    @Test
    void ownersByReadableNameAndDescriptor() {
        // tsrg 1 (1.16.5): MCP's class names, fields without a descriptor, methods that kept a name
        SrgMethodOwners t = of(Map.of("func_213355_cm", "getScale", "func_1_a", "ride")::get,
                "aqm net/minecraft/entity/LivingEntity", "\ta field_1_a", "\tcm ()F func_213355_cm", "\ta (Laqm;)Z func_1_a", "\tclone ()Ljava/lang/Object; clone",
                "bbb net/minecraft/entity/monster/ZombieEntity", "\tcm ()F func_213355_cm");
        assertEquals(Set.of("net/minecraft/entity/LivingEntity", "net/minecraft/entity/monster/ZombieEntity"), t.declaring("getScale", "()F"));
        assertEquals(Set.of("net/minecraft/entity/LivingEntity"), t.declaring("ride", "(Lnet/minecraft/entity/LivingEntity;)Z"));
        assertEquals(Set.of(), t.declaring("getScale", "()D"));
        assertEquals(Set.of(), t.declaring("ride", "(Lmod/Thing;)Z"));
        assertEquals(Set.of(), t.declaring("clone", "()Ljava/lang/Object;"));
    }

    @Test
    void anIdTwoMethodsShareHasEachOwnersName() {
        // MCPConfig 1.14.4: one id for methods Mojang names differently
        SrgMethodOwners t = of(Map.of("func_175456_n", "resetAmbientSoundTime", "func_175456_n@net/minecraft/entity/monster/GuardianEntity", "addBehaviourGoals")::get,
                "a net/minecraft/entity/MobEntity", "\tn ()V func_175456_n", "b net/minecraft/entity/monster/GuardianEntity", "\tn ()V func_175456_n");
        assertEquals(Set.of("net/minecraft/entity/MobEntity"), t.declaring("resetAmbientSoundTime", "()V"));
        assertEquals(Set.of("net/minecraft/entity/monster/GuardianEntity"), t.declaring("addBehaviourGoals", "()V"));
    }

    @Test
    void parametersAndMarksOfTsrg2AreNoMethods() {
        SrgMethodOwners t = of(Map.of("m_94196_", "setCursorPosition", "m_1_", "of")::get, "tsrg2 left right id", "a net/minecraft/client/gui/components/EditBox 1",
                "\ta field 5 f_1_", "\tb (I)V m_94196_ 94196", "\t\t0 p_94197_ 94197", "\tc ()V m_1_ 1", "\t\tstatic");
        assertEquals(Set.of("net/minecraft/client/gui/components/EditBox"), t.declaring("setCursorPosition", "(I)V"));
        assertEquals(Set.of("net/minecraft/client/gui/components/EditBox"), t.declaring("of", "()V"));
    }

    @Test
    void from117MojangNamesTheClasses() {
        SrgMethodOwners t = new SrgMethodOwners(SrgMethodOwners.table(List.of("tsrg2 left right", "dlp net/minecraft/src/C_3464_", "\ta (Ldlp;I)V m_94196_"),
                List.of("# comment", "net.minecraft.client.gui.components.EditBox -> dlp:", "    int cursorPos -> t", "    1:2:void setCursorPosition(int) -> a")),
                Map.of("m_94196_", "setCursorPosition")::get, o -> o);
        assertEquals(Set.of("net/minecraft/client/gui/components/EditBox"), t.declaring("setCursorPosition", "(Lnet/minecraft/client/gui/components/EditBox;I)V"));
    }
}
