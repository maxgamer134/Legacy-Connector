package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A name with a colour, given the way the present game gives one, is a name with colour codes to a 1.7.10 mod; that is what it draws over the mob. */
class ColouredName1710Test {
    private static final Component RED = Component.literal("Big Remy").withStyle(ChatFormatting.RED);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Plain extends EntityLiving {
        public Plain(World world) {
            super(world);
        }
    }

    /** Says itself what it is called, as many do. */
    public static class Named extends EntityLiving {
        public Named(World world) {
            super(world);
        }

        @Override
        public String getCommandSenderName() {
            return hasCustomNameTag() ? getCustomNameTag() : "Rat";
        }
    }

    @Test
    void theColourIsInTheName() throws Exception {
        for (var type : java.util.List.<Class<? extends EntityLiving>>of(Plain.class, Named.class)) {
            var mob = HostedMob1710.of(type);
            mob.mcc$entity.setCustomName(RED);
            assertEquals("\u00a7cBig Remy", mob.getCustomNameTag());
            assertEquals("\u00a7cBig Remy", mob.getCommandSenderName());
            assertEquals("\u00a7cBig Remy", mob.getFormattedCommandSenderName().getUnformattedText());
            mob.mcc$entity.setCustomName(Component.literal("Nibbles"));
            assertEquals("Nibbles", mob.getCustomNameTag());
            assertEquals("Nibbles", mob.getFormattedCommandSenderName().getUnformattedText());
            mob.setCustomNameTag("\u00a79Blue");
            assertEquals("\u00a79Blue", mob.getFormattedCommandSenderName().getUnformattedText(), "codes of its own");
            mob.mcc$entity.setCustomName(null);
            assertEquals("", mob.getCustomNameTag());
        }
    }

    @Test
    void readAndSetAgainItIsTheSame() throws Exception {
        var mob = HostedMob1710.of(Plain.class);
        for (Component name : new Component[] {RED, Component.literal("Nibbles"), Component.literal("Odd").withStyle(s -> s.withColor(TextColor.fromRgb(0x123456)).withItalic(true)),
                Component.literal("a").withStyle(ChatFormatting.BOLD).append(Component.literal("b").withStyle(ChatFormatting.GREEN))}) {
            mob.mcc$entity.setCustomName(name);
            mob.setCustomNameTag(mob.getCustomNameTag());
            assertEquals(name, mob.mcc$entity.getCustomName());
        }
        mob.setCustomNameTag("Big Remy");
        assertEquals(Component.literal("Big Remy"), mob.mcc$entity.getCustomName(), "a mod that takes the colour away");
    }
}
