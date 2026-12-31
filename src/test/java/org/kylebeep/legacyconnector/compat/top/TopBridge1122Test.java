package org.kylebeep.legacyconnector.compat.top;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Function;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IBlockDisplayOverride;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeHitData;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfo;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfoProvider;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ITheOneProbe;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.NumberFormat;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ProbeMode;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.TextStyleClass;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.ProbeInfo;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementProgress;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** The One Probe bridge without a game: provider collection and running, the probe-info tree and its wire format, TOP's text markers. */
class TopBridge1122Test {
    static final TopBridge1122.StackEncoder NO_STACKS = stack -> null;

    /** What a mod's {@code getTheOneProbe} callback looks like. */
    public static final class Callback implements Function<ITheOneProbe, Void> {
        @Override
        public Void apply(ITheOneProbe probe) {
            probe.registerProvider(new IProbeInfoProvider() {
                @Override
                public String getID() {
                    return "test:machine";
                }

                @Override
                public void addProbeInfo(ProbeMode mode, IProbeInfo info, EntityPlayer player, World world, IBlockState state, IProbeHitData data) {
                    info.text(TextStyleClass.LABEL + "Energy: " + TextStyleClass.INFO + "{*test.rf*}");
                    info.horizontal().item(null).vertical().text("Recipe").progress(30, 100, info.defaultProgressStyle().suffix("%").numberFormat(NumberFormat.FULL));
                    if (mode == ProbeMode.EXTENDED) info.text("sneaking");
                }
            });
            probe.registerProvider(new IProbeInfoProvider() {
                @Override
                public String getID() {
                    return "test:broken";
                }

                @Override
                public void addProbeInfo(ProbeMode mode, IProbeInfo info, EntityPlayer player, World world, IBlockState state, IProbeHitData data) {
                    throw new IllegalStateException("boom");
                }
            });
            probe.registerBlockDisplayOverride((IBlockDisplayOverride) (mode, info, player, world, state, data) -> false);
            return null;
        }
    }

    @Test
    void providersRegisteredByTheCallbackRunAndBrokenOnesAreSkipped() {
        var probe = TopBridge1122.probe();
        probe.mcc$apply(new Callback(), "testmod");
        assertEquals(2, probe.mcc$providers().size());
        assertEquals(1, probe.mcc$blockOverrides().size());
        assertEquals("testmod", probe.mcc$providers().get(0).owner());
        assertEquals(2, TopBridge1122.providersPerMod().get("testmod")[0] );

        ProbeInfo info = TopBridge1122.buildBlock(ProbeMode.NORMAL, null, null, null, null, null);
        TopNode node = TopBridge1122.toNode(info, NO_STACKS);
        assertNotNull(node);
        List<String> lines = TopBridge1122.describe(node, NO_STACKS);
        assertEquals("{=l=}Energy: {=i=}{*test.rf*}", lines.get(0));
        assertTrue(lines.contains("Recipe"), lines.toString());
        assertTrue(lines.stream().anyMatch(l -> l.contains("[30/100%]")), lines.toString());
        assertTrue(lines.stream().noneMatch(l -> l.contains("sneaking")));

        // extended mode reaches the providers
        TopNode extended = TopBridge1122.toNode(TopBridge1122.buildBlock(ProbeMode.EXTENDED, null, null, null, null, null), NO_STACKS);
        assertTrue(TopBridge1122.describe(extended, NO_STACKS).contains("sneaking"));
    }

    @Test
    void emptyInfoYieldsNoNode() {
        assertNull(TopBridge1122.toNode(new ProbeInfo(), NO_STACKS));
        ProbeInfo blank = new ProbeInfo();
        blank.horizontal().vertical().text("  ").text("{=n=}\u00a7r");
        assertNull(TopBridge1122.toNode(blank, NO_STACKS));
    }

    @Test
    void treeSurvivesTheWireFormat() {
        ProbeInfo info = new ProbeInfo();
        info.text("a");
        info.horizontal().text("b").progress(5L, 10L, info.defaultProgressStyle().prefix("P ").suffix(" RF").filledColor(0xff112233).numberFormat(NumberFormat.COMPACT))
                .vertical().text("c").text("d");
        TopNode node = TopBridge1122.toNode(info, NO_STACKS);
        CompoundTag tag = TopNode.encode(node);
        assertEquals(node, TopNode.decode(tag));
        assertTrue(node instanceof TopNode.Layout);
        var progress = (TopNode.Progress) ((TopNode.Layout) ((TopNode.Layout) node).children().get(1)).children().get(1);
        assertEquals(0xff112233, progress.filled());
        assertEquals(NumberFormat.COMPACT.ordinal(), progress.format());
        assertEquals(" RF", progress.suffix());
    }

    @Test
    void runawayTreesAreCapped() {
        ProbeInfo info = new ProbeInfo();
        for (int i = 0; i < 500; i++) info.text("line " + i);
        TopNode node = TopBridge1122.toNode(info, NO_STACKS);
        TopNode back = TopNode.decode(TopNode.encode(node));
        assertTrue(((TopNode.Layout) back).children().size() < TopNode.MAX_NODES);
    }

    @Test
    void layoutsFlattenIntoLines() {
        ProbeInfo info = new ProbeInfo();
        info.text("title");
        var row = info.horizontal();
        row.text("left");
        var col = row.vertical();
        col.text("first").text("second");
        row.text("tail");
        var lines = TopText1122.flatten(TopBridge1122.toNode(info, NO_STACKS));
        // title / left+first / second+tail
        assertEquals(3, lines.size());
        assertEquals(new TopNode.Text("title"), lines.get(0).get(0));
        assertEquals(2, lines.get(1).size());
        assertEquals(new TopNode.Text("second"), lines.get(2).get(0));
        assertEquals(new TopNode.Text("tail"), lines.get(2).get(1));
    }

    @Test
    void markersBecomeStyledTextAndTranslations() {
        var c = TopText1122.component("{=m=}Mod {=i=}{*key.x*} \u00a7cred", k -> k.equals("key.x") ? "Value" : k);
        assertEquals("Mod Value red", c.getString());
        var siblings = c.getSiblings();
        assertEquals(net.minecraft.ChatFormatting.BLUE.getColor(), siblings.get(0).getStyle().getColor().getValue());
        assertTrue(siblings.get(0).getStyle().isItalic());
        assertEquals(net.minecraft.ChatFormatting.RED.getColor(), siblings.get(siblings.size() - 1).getStyle().getColor().getValue());
        // unknown key stays readable
        assertEquals("some.key", TopText1122.component("{*some.key*}", k -> k).getString());
        assertEquals("{=i=}", TextStyleClass.INFO.toString());
    }

    @Test
    void numberFormatsMatchTop() {
        assertEquals("999 RF", ElementProgress.format(999, NumberFormat.COMPACT, "RF"));
        assertEquals("1.5 kRF", ElementProgress.format(1500, NumberFormat.COMPACT, "RF"));
        assertEquals("2.0 mmB", ElementProgress.format(2_000_000, NumberFormat.COMPACT, "mB"));
        assertEquals("12345 mB", ElementProgress.format(12345, NumberFormat.FULL, " mB"));
        assertEquals("12,345 mB", ElementProgress.format(12345, NumberFormat.COMMAS, " mB"));
        assertEquals("%", ElementProgress.format(12345, NumberFormat.NONE, "%"));
    }
}
