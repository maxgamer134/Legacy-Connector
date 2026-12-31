package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerDataHolder;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.client.LegacyVillagerHat;
import org.kylebeep.legacyconnector.core.entity.LegacyProfessions;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Only the badge of the level is left out, and only for a legacy mod's profession. */
class VillagerProfessionLayerLegacyBadgeMixinTest {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private record Holder(VillagerData data) implements VillagerDataHolder {
        @Override
        public VillagerData getVillagerData() {
            return data;
        }

        @Override
        public void setVillagerData(VillagerData other) {
        }
    }

    private static boolean badge(VillagerProfession profession) {
        return LegacyVillagerHat.wearsLevelBadge(new Holder(new VillagerData(VillagerType.PLAINS, profession, 3)));
    }

    @Test
    void aLegacyProfessionHasNoBadge() throws ReflectiveOperationException {
        var old = LegacyProfessions.withoutWorkplace("engineer");
        assertTrue(badge(old), "not registered by a legacy mod");
        LegacyProfessions.add(old, ResourceLocation.parse("somemod:engineer"), () -> null, null);
        try {
            assertFalse(badge(old));
            assertTrue(badge(VillagerProfession.LIBRARIAN), "the game's own");
            assertTrue(badge(LegacyProfessions.withoutWorkplace("engineer")), "another mod's of the same name");
        } finally {
            var all = LegacyProfessions.class.getDeclaredField("ALL");
            all.setAccessible(true);
            ((Map<?, ?>) all.get(null)).remove(old);
        }
    }

    @Test
    void theHookedCallDrawsTheLevel() throws IOException {
        ClassNode mixin = InjectorTargetsKeepThisTest.read(InjectorTargetsKeepThisTest.classBytes("org/kylebeep/legacyconnector/mixin/VillagerProfessionLayerLegacyBadgeMixin"));
        List<AnnotationNode> hooks = new ArrayList<>();
        for (MethodNode m : mixin.methods) {
            for (AnnotationNode a : InjectorTargetsKeepThisTest.annotations(m)) if (InjectorTargetsKeepThisTest.value(a, "at") != null) hooks.add(a);
        }
        assertEquals(1, hooks.size());
        Object method = InjectorTargetsKeepThisTest.value(hooks.get(0), "method"), at = InjectorTargetsKeepThisTest.value(hooks.get(0), "at");
        String render = (String) (method instanceof List<?> l ? l.get(0) : method);
        AnnotationNode point = (AnnotationNode) (at instanceof List<?> l ? l.get(0) : at);
        String target = (String) InjectorTargetsKeepThisTest.value(point, "target");

        ClassNode layer = InjectorTargetsKeepThisTest.read(InjectorTargetsKeepThisTest.classBytes("net/minecraft/client/renderer/entity/layers/VillagerProfessionLayer"));
        MethodNode drawing = layer.methods.stream().filter(m -> (m.name + m.desc).equals(render)).findFirst().orElseThrow();
        // the folder named last before each draw is the folder of its picture
        List<String> pictures = new ArrayList<>();
        String folder = null;
        for (AbstractInsnNode in : drawing.instructions) {
            if (in instanceof LdcInsnNode c && c.cst instanceof String text) folder = text;
            if (in instanceof MethodInsnNode c && ("L" + c.owner + ";" + c.name + c.desc).equals(target)) pictures.add(folder);
        }
        assertEquals(List.of("type", "profession", "profession_level"), pictures);
        assertEquals("profession_level", pictures.get((Integer) InjectorTargetsKeepThisTest.value(point, "ordinal")));
    }
}
