package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.EarnedUnseen;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_20_1.ScreenBackgrounds1201;
import org.kylebeep.legacyconnector.v1_20_1.Subscriptions1201;

/** Forge told mods of every earned advancement (onAdvancement stands outside the test for a display up to 1.20.1); the game tells them of those with one. */
class EarnedUnseenTest {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static AdvancementHolder advancement(boolean shown) {
        var display = new DisplayInfo(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE), Component.literal("a"), Component.literal("b"),
                Optional.empty(), AdvancementType.TASK, false, false, false);
        return new AdvancementHolder(ResourceLocation.parse("testmod:one"),
                new Advancement(Optional.empty(), shown ? Optional.of(display) : Optional.empty(), AdvancementRewards.EMPTY, Map.of(), AdvancementRequirements.EMPTY, false));
    }

    public static final class Hears {
        final List<AdvancementEvent> told = new ArrayList<>();

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void earned(AdvancementEvent event) {
            told.add(event);
        }
    }

    @Test
    void aModOf1122HearsOfOneWithoutADisplay() throws ReflectiveOperationException {
        var player = AServerPlayer.source(BlocksLevel.of(Map.of()).withServer().withWorldData());
        var mod = new Hears();
        EarnedUnseen.remove(ForgeEvents1122.class);
        ForgeEvents1122.register(BusBuilder.builder().build());
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            EarnedUnseen.earned(player, advancement(true));
            assertEquals(0, mod.told.size(), "the game's own event tells of it");
            EarnedUnseen.earned(player, advancement(false));
            assertEquals(1, mod.told.size());
            assertSame(EntityBridge1122.wrap(player), mod.told.get(0).getEntityPlayer());
            assertEquals("testmod:one", mod.told.get(0).getAdvancement().getId().toString());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
            EarnedUnseen.remove(ForgeEvents1122.class);
        }
    }

    public static final class InPlace {
        final List<String> told = new ArrayList<>();

        @net.neoforged.bus.api.SubscribeEvent
        public void earned(AdvancementEarnEvent event) {
            told.add(event.getAdvancement().id().toString());
        }
    }

    @Test
    void soDoesAModOf1201UntilItLeaves() {
        var bus = BusBuilder.builder().build();
        var mod = new InPlace();
        List<String> heard = new ArrayList<>();
        Object owner = new Object();
        ScreenBackgrounds1201.registered(bus, mod);
        ScreenBackgrounds1201.addListener(bus, EventPriority.HIGH, false, AdvancementEarnEvent.class, (AdvancementEarnEvent e) -> heard.add(e.getAdvancement().id().getPath()), owner);
        EarnedUnseen.earned(null, advancement(false));
        assertEquals(List.of("testmod:one"), mod.told);
        assertEquals(List.of("one"), heard);
        Subscriptions1201.detach(bus, mod);
        Subscriptions1201.detach(bus, owner);
        EarnedUnseen.earned(null, advancement(false));
        assertEquals(1, mod.told.size());
        assertEquals(1, heard.size());
    }
}
