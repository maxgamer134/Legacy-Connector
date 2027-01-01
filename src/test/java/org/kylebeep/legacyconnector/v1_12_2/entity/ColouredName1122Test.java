package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A name with a colour, given the way the present game gives one, is a name with colour codes to a 1.12.2 mod; that is what it draws over the mob. */
class ColouredName1122Test {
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
        public String getName() {
            return hasCustomName() ? getCustomNameTag() : "Rat";
        }
    }

    @Test
    void theColourIsInTheName() throws Exception {
        for (var type : java.util.List.<Class<? extends EntityLiving>>of(Plain.class, Named.class)) {
            var mob = HostedMob1122.of(type);
            mob.mcc$entity.setCustomName(RED);
            assertEquals("\u00a7cBig Remy", mob.getCustomNameTag());
            assertEquals("\u00a7cBig Remy", mob.getName());
            assertEquals("\u00a7cBig Remy", mob.getDisplayName().getUnformattedText());
            mob.mcc$entity.setCustomName(Component.literal("Nibbles"));
            assertEquals("Nibbles", mob.getCustomNameTag());
            assertEquals("Nibbles", mob.getDisplayName().getUnformattedText());
            mob.setCustomNameTag("\u00a79Blue");
            assertEquals("\u00a79Blue", mob.getDisplayName().getUnformattedText(), "codes of its own");
            mob.mcc$entity.setCustomName(null);
            assertEquals("", mob.getCustomNameTag());
        }
    }

    @Test
    void readAndSetAgainItIsTheSame() throws Exception {
        var mob = HostedMob1122.of(Plain.class);
        for (Component name : new Component[] {RED, Component.literal("Nibbles"), Component.literal("Odd").withStyle(s -> s.withColor(TextColor.fromRgb(0x123456)).withItalic(true)),
                Component.literal("a").withStyle(ChatFormatting.BOLD).append(Component.literal("b").withStyle(ChatFormatting.GREEN))}) {
            mob.mcc$entity.setCustomName(name);
            mob.setCustomNameTag(mob.getCustomNameTag());
            assertEquals(name, mob.mcc$entity.getCustomName());
        }
        mob.setCustomNameTag("Big Remy");
        assertEquals(Component.literal("Big Remy"), mob.mcc$entity.getCustomName(), "a mod that takes the colour away");
    }

    /** The display name is what the mob answers, in its team's prefix, suffix and colour. */
    @Test
    void theTeamIsAroundIt() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData();
        var rat = HostedMob1122.in(Named.class, level);
        var team = level.getScoreboard().addPlayerTeam("coloured");
        team.setPlayerPrefix(Component.literal("<"));
        team.setPlayerSuffix(Component.literal(">"));
        level.getScoreboard().addPlayerToTeam(rat.mcc$entity.getScoreboardName(), team);
        assertEquals("<Rat>", rat.getDisplayName().getUnformattedText());
        team.setColor(ChatFormatting.GREEN);
        assertEquals("\u00a7a<Rat>", rat.getDisplayName().getUnformattedText());
        rat.mcc$entity.setCustomName(RED);
        assertTrue(rat.getDisplayName().getUnformattedText().contains("\u00a7cBig Remy"), rat.getDisplayName().getUnformattedText());
        var pig = new Pig(EntityType.PIG, level);
        level.getScoreboard().addPlayerToTeam(pig.getScoreboardName(), team);
        pig.setCustomName(Component.literal("Oink"));
        assertEquals("\u00a7a<Oink>", org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(pig).getDisplayName().getUnformattedText(), "one of the game's");
    }
}
