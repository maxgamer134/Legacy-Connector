package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.Render;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLiving;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.NameHandler;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** The name over a mob drawn by its legacy renderer: a modern mod is asked once, before it is drawn, and its word counts. */
class HostedNamesTest {
    private static final List<String> DRAWN = new ArrayList<>();
    private static Pig modern;
    private static EntityPig pig;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        modern = new Pig(EntityType.PIG, BlocksLevel.of(Map.of()).withWorldData()) {
            @Override
            public Component getDisplayName() {
                return Component.literal("Pig");
            }
        };
        pig = new EntityPig(modern) {
            @Override
            public ITextComponent getDisplayName() {
                return new TextComponentString("Bert");
            }
        };
    }

    static class Naming extends RenderLiving<EntityPig> {
        boolean names;

        Naming() {
            super(null, null, 0);
        }

        @Override
        public ResourceLocation getEntityTexture(EntityPig entity) {
            return null;
        }

        @Override
        public boolean canRenderName(EntityPig entity) {
            return names;
        }

        @Override
        public void renderLivingLabel(EntityPig entity, String label, double x, double y, double z, int distance) {
            DRAWN.add(label);
        }
    }

    private static HostedNames draw() {
        return HostedNames.of(modern, null, new PoseStack(), null, 0, 0.0F);
    }

    private static List<String> drawn(boolean own) throws ReflectiveOperationException {
        DRAWN.clear();
        var renderer = Allocated.of(Naming.class);
        renderer.names = own;
        Allocated.set(renderer, Render.class, "renderManager", Allocated.of(RenderManager.class));
        var outer = draw().open();
        try {
            renderer.renderName(pig, 1, 2, 3);
        } finally {
            HostedNames.close(outer);
        }
        return List.copyOf(DRAWN);
    }

    @Test
    void aModernModHasItsSayIn1122() throws Exception {
        try (var mod = new NameHandler(e -> {})) {
            assertEquals(List.of("Bert\u00a7r"), drawn(true));
            assertEquals(List.of(), drawn(false));
            assertEquals(2, mod.heard);
        }
        try (var mod = new NameHandler(e -> e.setCanRender(TriState.FALSE))) {
            assertEquals(List.of(), drawn(true));
        }
        try (var mod = new NameHandler(e -> e.setCanRender(TriState.TRUE))) {
            assertEquals(List.of("Bert\u00a7r"), drawn(false));
        }
        try (var mod = new NameHandler(e -> e.setContent(Component.literal("Ernie")))) {
            assertEquals(List.of("Ernie"), drawn(true));
        }
    }

    private static RenderNameTagEvent games() {
        return new RenderNameTagEvent(modern, Component.literal("Pig"), null, new PoseStack(), null, 0, 0.0F);
    }

    @Test
    void theGameDoesNotAskAgain() throws Exception {
        try (var mod = new NameHandler(e -> e.setCanRender(TriState.FALSE))) {
            var names = draw();
            HostedNames.afterwards(names, () -> assertTrue(HostedNames.toPost(games()), "the renderer has no name step: the game asks"));
            var outer = names.open();
            assertFalse(HostedNames.shown(modern, true));
            assertFalse(HostedNames.shown(modern, true));
            HostedNames.close(outer);
            assertEquals(1, mod.heard);
            HostedNames.afterwards(names, () -> assertFalse(HostedNames.toPost(games())));
            assertTrue(HostedNames.toPost(games()), "another draw");
            // the translucent parts are drawn later in the frame, by the same renderer with the same steps
            HostedNames.again(names, () -> {
                var before = draw().open();
                assertFalse(HostedNames.shown(modern, true));
                HostedNames.close(before);
            });
            assertEquals(1, mod.heard);
            assertTrue(HostedNames.shown(modern, true), "no draw is under way");
        }
    }

    /** The renderer has the game draw the mob: the game asks then, and that was the question of this draw. */
    @Test
    void theGameAsksInside() {
        var names = draw();
        var outer = names.open();
        assertTrue(HostedNames.toPost(games()));
        HostedNames.close(outer);
        assertTrue(names.asked());
    }

    /** The place EntityRendererNameOnceMixin wraps; it is optional there, so a changed game must fail here. */
    @Test
    void theGameAsksInOnePlace() throws Exception {
        ClassNode renderer = new ClassNode();
        try (var in = net.minecraft.client.renderer.entity.EntityRenderer.class.getResourceAsStream("EntityRenderer.class")) {
            new ClassReader(in).accept(renderer, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        List<String> calls = new ArrayList<>();
        for (var n : renderer.methods.stream().filter(m -> m.name.equals("render")).findFirst().orElseThrow().instructions) {
            if (n instanceof MethodInsnNode m && m.name.equals("post")) calls.add(m.owner + m.desc + (m.getNext().getOpcode() == Opcodes.POP));
        }
        assertEquals(List.of("net/neoforged/bus/api/IEventBus(Lnet/neoforged/bus/api/Event;)Lnet/neoforged/bus/api/Event;true"), calls);
    }
}
