package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.neoforged.neoforge.common.util.TriState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.NameHandler;
import org.kylebeep.legacyconnector.client.HostedNames;
import testmod1710.OwnRenderers1710;
import testmod1710.OwnRenderers1710.Naming;

/** The name over a mob drawn by a 1.7.10 renderer, and a modern mod that has a say in it. */
class HostedNames1710Test {
    private static EntityPig pig;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        var modern = new Pig(EntityType.PIG, BlocksLevel.of(Map.of()).withWorldData()) {
            @Override
            public Component getDisplayName() {
                return Component.literal("Pig");
            }
        };
        pig = new EntityPig(modern) {
            @Override
            public IChatComponent getFormattedCommandSenderName() {
                return new ChatComponentText("Bert");
            }
        };
    }

    @BeforeEach
    void forget() {
        OwnRenderers1710.CALLS.clear();
    }

    private static List<String> drawn(boolean own) throws ReflectiveOperationException {
        OwnRenderers1710.CALLS.clear();
        var renderer = Allocated.of(Naming.class);
        renderer.names = own;
        var outer = HostedNames.of(pig.mcc$entity, null, new PoseStack(), null, 0, 0.0F).open();
        try {
            renderer.passSpecialRender(pig, 1, 2, 3);
        } finally {
            HostedNames.close(outer);
        }
        return List.copyOf(OwnRenderers1710.CALLS);
    }

    @Test
    void aModernModHasItsSay() throws Exception {
        try (var mod = new NameHandler(e -> {})) {
            assertEquals(List.of("asked", "Bert\u00a7r 2.0 64"), drawn(true));
            assertEquals(List.of("asked"), drawn(false));
            assertEquals(2, mod.heard, "of a name that is not shown too, as in the game");
        }
        try (var mod = new NameHandler(e -> e.setCanRender(TriState.FALSE))) {
            assertEquals(List.of("asked"), drawn(true));
        }
        try (var mod = new NameHandler(e -> e.setCanRender(TriState.TRUE))) {
            assertEquals(List.of("asked", "Bert\u00a7r 2.0 64"), drawn(false));
        }
        try (var mod = new NameHandler(e -> e.setContent(Component.literal("Ernie").withStyle(ChatFormatting.RED)))) {
            assertEquals(List.of("asked", "\u00a7cErnie 2.0 64"), drawn(true));
        }
    }
}
