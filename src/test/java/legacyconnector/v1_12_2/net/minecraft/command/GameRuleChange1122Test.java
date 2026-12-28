package legacyconnector.v1_12_2.net.minecraft.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.world.GameRules;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.GameRuleChangeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A changed game rule is told to Forge's handlers, and the command method the layer hooks is there. */
class GameRuleChange1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static final class Listener {
        final List<String> seen = new ArrayList<>();
        GameRules rules;

        @SubscribeEvent
        public void changed(GameRuleChangeEvent e) {
            seen.add(e.getRuleName() + "=" + e.getRules().getString(e.getRuleName()));
            rules = e.getRules();
        }
    }

    @Test
    void theHandlerGetsTheRuleAndItsNewValue() {
        var listener = new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            var rules = new GameRules();
            rules.setOrCreateGameRule("keepInventory", "true");
            CommandGameRule.notifyGameRuleChange(rules, "keepInventory", null);
            assertEquals(List.of("keepInventory=true"), listener.seen);
            assertSame(rules, listener.rules);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }

    @Test
    void theHookedCommandMethodExists() throws Exception {
        var method = net.minecraft.server.commands.GameRuleCommand.class.getDeclaredMethod("setRule", com.mojang.brigadier.context.CommandContext.class,
                net.minecraft.world.level.gamerules.GameRules.Key.class);
        assertTrue(Modifier.isStatic(method.getModifiers()));
        assertEquals(int.class, method.getReturnType());
    }
}
