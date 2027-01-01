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

    /** An effect without particles in the world. */
    private static MobEffectInstance hidden(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect) {
        return new MobEffectInstance(effect, 200, 0, false, false);
    }

    /** A mod's potion that leaves itself out of the inventory's list until it is shown. */
    private static final class Unlisted extends legacyconnector.v1_12_2.net.minecraft.potion.Potion {
        boolean shown;
        final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> held = net.minecraft.core.Holder.direct(org.kylebeep.legacyconnector.v1_12_2.entity.Effects1122.runner(this));

        Unlisted() {
            super(false, 0);
        }

        @Override
        public boolean shouldRender(legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect effect) {
            return shown;
        }
    }

    /** The inventory as a player opens it: the game's own screen, which has no InventoryEffectRenderer. */
    private static final class Shown extends net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<net.minecraft.world.inventory.AbstractContainerMenu>
            implements org.kylebeep.legacyconnector.core.client.LegacyScreenView {
        private Object view;

        private Shown() {
            super(null, null, null);
        }

        @Override
        protected void renderBg(net.minecraft.client.gui.GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {}

        @Override
        public Object legacyconnector$view() {
            return view;
        }

        @Override
        public void legacyconnector$view(Object view) {
            this.view = view;
        }
    }

    @Test
    void theGamesInventoryAsksToo() throws ReflectiveOperationException {
        GameForTests.boot();
        legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        var onInit = Class.forName("org.kylebeep.legacyconnector.v1_12_2.client.ScreenEvents1122").getDeclaredMethod("onInit", net.neoforged.neoforge.client.event.ScreenEvent.Init.Post.class);
        onInit.setAccessible(true);
        var mod = new Hears();
        MinecraftForge.EVENT_BUS.register(mod);
        try (var game = new RunningGame()) {
            var player = Allocated.of(LocalPlayer.class);
            Map<Object, Object> effects = new HashMap<>();
            Allocated.set(player, LivingEntity.class, "activeEffects", effects);
            Allocated.set(game.minecraft, Minecraft.class, "player", player);
            var screen = Allocated.of(Shown.class);
            var view = new legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen() {};
            screen.view = view;
            List<Object> children = new ArrayList<>();
            Allocated.set(screen, net.minecraft.client.gui.screens.Screen.class, "children", children);
            var init = new net.neoforged.neoforge.client.event.ScreenEvent.Init.Post(screen, new ArrayList<>(), w -> {}, w -> {});
            onInit.invoke(null, init);
            assertEquals(List.of(), mod.shifted);
            effects.put(MobEffects.MOVEMENT_SPEED, new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200));
            onInit.invoke(null, init);
            assertEquals(List.of(view), mod.shifted);
            mod.shifted.clear();
            effects.put(MobEffects.MOVEMENT_SPEED, hidden(MobEffects.MOVEMENT_SPEED));
            onInit.invoke(null, init);
            assertEquals(List.of(view), mod.shifted);
            mod.shifted.clear();
            var potion = new Unlisted();
            effects.clear();
            effects.put(potion.held, hidden(potion.held));
            onInit.invoke(null, init);
            assertEquals(List.of(), mod.shifted);
            potion.shown = true;
            onInit.invoke(null, init);
            assertEquals(List.of(view), mod.shifted);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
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
            effects.put(MobEffects.MOVEMENT_SPEED, hidden(MobEffects.MOVEMENT_SPEED));
            assertEquals(185, screen.left());
            mod.refuses = true;
            assertEquals(125, screen.left());
            mod.refuses = false;
            var potion = new Unlisted();
            effects.clear();
            effects.put(potion.held, new MobEffectInstance(potion.held, 200));
            assertEquals(125, screen.left());
            potion.shown = true;
            assertEquals(185, screen.left());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
    }
}
