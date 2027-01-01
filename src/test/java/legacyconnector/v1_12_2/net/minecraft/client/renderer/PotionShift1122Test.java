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

    /** 1.12.2 listed an effect whose particles are hidden as well (a beacon's of a command, a mod's own). */
    @Test
    void anEffectWithoutParticlesCountsToo() throws ReflectiveOperationException {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        try (var game = new RunningGame()) {
            var player = Allocated.of(LocalPlayer.class);
            Map<Object, Object> effects = new HashMap<>();
            effects.put(MobEffects.MOVEMENT_SPEED, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 0, false, false));
            Allocated.set(player, LivingEntity.class, "activeEffects", effects);
            Allocated.set(game.minecraft, Minecraft.class, "player", player);
            assertEquals(185, new Screen().left());
        }
    }

    /** The game's own inventory asks too when it is set up, once, and only with an effect to list. */
    @Test
    void theGamesInventoryAsksAsWell() throws ReflectiveOperationException {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        var mod = new Hears();
        MinecraftForge.EVENT_BUS.register(mod);
        try (var game = new RunningGame()) {
            var player = Allocated.of(LocalPlayer.class);
            Map<Object, Object> effects = new HashMap<>();
            Allocated.set(player, LivingEntity.class, "activeEffects", effects);
            Allocated.set(game.minecraft, Minecraft.class, "player", player);
            var mode = Allocated.of(net.minecraft.client.multiplayer.MultiPlayerGameMode.class);
            Allocated.set(mode, net.minecraft.client.multiplayer.MultiPlayerGameMode.class, "localPlayerMode", net.minecraft.world.level.GameType.SURVIVAL);
            Allocated.set(game.minecraft, Minecraft.class, "gameMode", mode);
            var ask = org.kylebeep.legacyconnector.v1_12_2.client.ScreenEvents1122.class.getDeclaredMethod("shiftForEffects",
                    net.minecraft.client.gui.screens.Screen.class, legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen.class);
            ask.setAccessible(true);
            var screen = Allocated.of(net.minecraft.client.gui.screens.inventory.InventoryScreen.class);
            var view = new Screen();
            ask.invoke(null, screen, view);
            assertEquals(List.of(), mod.shifted);
            effects.put(MobEffects.MOVEMENT_SPEED, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200));
            ask.invoke(null, screen, view);
            assertEquals(1, mod.shifted.size());
            // the survival inventory of a creative player opens the other one instead
            Allocated.set(mode, net.minecraft.client.multiplayer.MultiPlayerGameMode.class, "localPlayerMode", net.minecraft.world.level.GameType.CREATIVE);
            ask.invoke(null, screen, view);
            assertEquals(1, mod.shifted.size());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }
}
