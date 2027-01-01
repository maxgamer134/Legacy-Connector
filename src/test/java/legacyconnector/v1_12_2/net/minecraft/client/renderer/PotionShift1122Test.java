package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.GuiScreenEvent.PotionShiftEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;

/** InventoryEffectRenderer.updateActivePotionEffects: 160 + (width - xSize - 200) / 2 with an effect, the middle without one or when PotionShiftEvent is cancelled. */
class PotionShift1122Test {
    private static final class Screen extends InventoryEffectRenderer {
        Screen() {
            super(null);
            width = 427;
        }

        @Override
        public void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {}

        int left() {
            updateActivePotionEffects();
            return guiLeft;
        }
    }

    public static final class Hears {
        final List<Object> shifted = new ArrayList<>();
        boolean refuses;

        @SubscribeEvent
        public void shift(PotionShiftEvent event) {
            shifted.add(event.getGui());
            event.setCanceled(refuses);
        }
    }

    @Test
    void anEffectMovesTheScreenUnlessAModRefuses() throws ReflectiveOperationException {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft(); // the shim client is made before any stand-in game
        var mod = new Hears();
        MinecraftForge.EVENT_BUS.register(mod);
        try (var game = new RunningGame()) {
            var player = Allocated.of(LocalPlayer.class);
            Map<Object, Object> effects = new HashMap<>();
            Allocated.set(player, LivingEntity.class, "activeEffects", effects);
            Allocated.set(game.minecraft, Minecraft.class, "player", player);
            var screen = new Screen();
            assertEquals(125, screen.left());
            assertEquals(List.of(), mod.shifted);
            effects.put(MobEffects.MOVEMENT_SPEED, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200));
            assertEquals(185, screen.left());
            assertEquals(List.of(screen), mod.shifted);
            mod.refuses = true;
            assertEquals(125, screen.left());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }
}
