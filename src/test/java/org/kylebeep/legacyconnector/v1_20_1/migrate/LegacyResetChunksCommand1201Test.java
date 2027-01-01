package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import java.util.List;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code /resetchunks}, as 1.20.1's class registered it. */
class LegacyResetChunksCommand1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static CommandSourceStack source(int permission) {
        return new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, permission, "t", net.minecraft.network.chat.Component.literal("t"), null, null);
    }

    private static boolean runs(CommandDispatcher<CommandSourceStack> d, String line, int permission) {
        ParseResults<CommandSourceStack> p = d.parse(line, source(permission));
        return !p.getReader().canRead() && p.getExceptions().isEmpty() && p.getContext().getCommand() != null;
    }

    @Test
    void theCommandTakesARangeAndTheOldChunksSwitch() {
        CommandDispatcher<CommandSourceStack> d = new CommandDispatcher<>();
        LegacyResetChunksCommand.register(d);
        assertNotNull(d.getRoot().getChild("resetchunks"));
        assertTrue(runs(d, "resetchunks", 2));
        assertTrue(runs(d, "resetchunks 5", 2));
        assertTrue(runs(d, "resetchunks 2 false", 2));
        assertFalse(runs(d, "resetchunks 6", 2), "at most 5");
        assertFalse(runs(d, "resetchunks", 1), "for operators");
        assertEquals(1, d.getRoot().getChildren().size());
    }
}
