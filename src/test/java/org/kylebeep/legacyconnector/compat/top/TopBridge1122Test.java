package org.kylebeep.legacyconnector.compat.top;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Function;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ElementAlignment;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IBlockDisplayOverride;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeConfig;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeConfigProvider;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeHitData;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfo;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfoProvider;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ITheOneProbe;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.NumberFormat;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ProbeMode;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.TextStyleClass;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.ProbeInfo;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementProgress;
import legacyconnector.v1_12_2.mcjty.theoneprobe.config.Config;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec2;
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
        assertTrue(lines.contains("{=l=}Error: {=e=}test:broken"), lines.toString());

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

    private static Vec2 at(float x, float y) {
        return new Vec2(x, y);
    }

    @Test
    void rowsAndColumnsStandAsInTop() {
        // a picture of 20 beside two lines of 10 with 2 between them
        var row = TopLayout1122.place(false, 2, 1, false, at(20, 20), at(50, 10));
        assertEquals(72, row.width());
        assertEquals(20, row.height());
        assertTrue(row.at()[0].equals(at(0, 0)) && row.at()[1].equals(at(22, 5)));
        var column = TopLayout1122.place(true, 0, 2, true, at(20, 10), at(50, 10));
        assertEquals(56, column.width());
        assertEquals(26, column.height());
        assertTrue(column.at()[0].equals(at(33, 3)) && column.at()[1].equals(at(3, 13)));
        assertEquals(0, TopLayout1122.place(true, 2, 0, false).height());
    }

    @Test
    void barsAndCountsAreTops() {
        assertEquals(29, TopLayout1122.filled(30, 100, 100));
        assertEquals(98, TopLayout1122.filled(300, 100, 100));
        assertEquals(98, TopLayout1122.filled(Long.MAX_VALUE, Long.MAX_VALUE, 100));
        assertEquals(0, TopLayout1122.filled(5, 0, 100));
        assertEquals("", TopLayout1122.count(1));
        assertEquals("99999", TopLayout1122.count(99_999));
        assertEquals("100k", TopLayout1122.count(100_000));
        assertEquals("2m", TopLayout1122.count(2_000_000));
        ProbeInfo info = new ProbeInfo();
        info.progress(6, 20, info.defaultProgressStyle().lifeBar(true).width(150)).progress(200, 200, info.defaultProgressStyle().lifeBar(true).width(150)).progress(1, 2);
        var bars = ((TopNode.Layout) TopBridge1122.toNode(info, NO_STACKS)).children();
        assertEquals(26, TopLayout1122.barWidth((TopNode.Progress) bars.get(0)));
        assertEquals(100, TopLayout1122.barWidth((TopNode.Progress) bars.get(1)));
        assertEquals(100, TopLayout1122.barWidth((TopNode.Progress) bars.get(2)));
        assertEquals(0xffaaaaaa, ((TopNode.Progress) bars.get(2)).filled());
    }

    /** Pictures, borders and places are part of what is sent. */
    @Test
    void iconsBordersAndSizesSurvive() {
        ProbeInfo info = new ProbeInfo();
        var box = info.vertical(info.defaultLayoutStyle().borderColor(0xff006699).alignment(ElementAlignment.ALIGN_CENTER));
        box.icon(new ResourceLocation("somemod", "textures/gui/widgets.png"), 16, 32, 8, 8, info.defaultIconStyle().width(12).height(10).textureWidth(64).textureHeight(128));
        box.entity("minecraft:pig", info.defaultEntityStyle().scale(0.5F));
        box.horizontal().text("in a row");
        TopNode node = TopBridge1122.toNode(info, NO_STACKS);
        assertEquals(node, TopNode.decode(TopNode.encode(node)));
        var sent = (TopNode.Layout) ((TopNode.Layout) node).children().get(0);
        assertEquals(0xff006699, sent.border());
        assertEquals(1, sent.alignment());
        assertEquals(-1, sent.spacing());
        assertEquals(new TopNode.Icon("somemod:textures/gui/widgets.png", 16, 32, 8, 8, 12, 10, 64, 128), sent.children().get(0));
        assertEquals(new TopNode.Entity("minecraft:pig", new CompoundTag(), -1, 0.5F, 25, 25), sent.children().get(1));
        assertEquals(-1, ((TopNode.Layout) sent.children().get(2)).spacing(), "a row has the gap of what it is in");
        assertNull(((TopNode.Layout) node).border());
    }

    @Test
    void anOverrideReplacesTheStandardPartOnly() {
        var probe = TopBridge1122.probe();
        IBlockDisplayOverride override = (mode, info, player, world, state, data) -> {
            info.text("own name");
            return true;
        };
        var provider = new Named("test:after", info -> info.text("after"));
        try {
            probe.registerBlockDisplayOverride(override);
            probe.registerProvider(provider);
            var look = TopBridge1122.lookAtBlock(ProbeMode.NORMAL, null, null, null, null, null);
            assertTrue(look.replaced());
            var lines = TopBridge1122.describe(TopBridge1122.toNode(look.info(), NO_STACKS), NO_STACKS);
            assertEquals("own name", lines.get(0));
            assertTrue(lines.contains("after"), lines.toString());
        } finally {
            probe.mcc$blockOverrides().removeIf(e -> e.value() == override);
            probe.mcc$providers().removeIf(e -> e.value() == provider);
        }
    }

    @Test
    void whatAConfigProviderTurnsOffIsKnown() {
        var probe = TopBridge1122.probe();
        IProbeConfigProvider off = new IProbeConfigProvider() {
            @Override
            public void getProbeConfig(IProbeConfig config, EntityPlayer player, World world, legacyconnector.v1_12_2.net.minecraft.entity.Entity entity,
                    legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeHitEntityData data) {
            }

            @Override
            public void getProbeConfig(IProbeConfig config, EntityPlayer player, World world, IBlockState state, IProbeHitData data) {
                config.setRFMode(0).showHarvestLevel(IProbeConfig.ConfigMode.EXTENDED).showCropPercentage(IProbeConfig.ConfigMode.NOT);
            }
        };
        IProbeConfig[] read = new IProbeConfig[1];
        var reader = new Named("test:reader", info -> read[0] = Config.getRealConfig());
        try {
            probe.registerProbeConfigProvider(off);
            probe.registerProvider(reader);
            assertEquals(java.util.Set.of("energy", "harvest", "crop"), TopBridge1122.lookAtBlock(ProbeMode.NORMAL, null, null, null, null, null).off());
            assertEquals(IProbeConfig.ConfigMode.NOT, read[0].getShowCropPercentage(), "providers read the changed settings");
            assertEquals(java.util.Set.of("energy", "crop"), TopBridge1122.lookAtBlock(ProbeMode.EXTENDED, null, null, null, null, null).off());
        } finally {
            probe.mcc$configProviders().removeIf(e -> e.value() == off);
            probe.mcc$providers().removeIf(e -> e.value() == reader);
        }
        var look = TopBridge1122.lookAtBlock(ProbeMode.NORMAL, null, null, null, null, null);
        assertTrue(look.off().isEmpty() && !look.replaced());
        assertEquals(IProbeConfig.ConfigMode.NORMAL, Config.getRealConfig().getShowCropPercentage());
        assertEquals(1, Config.getDefaultConfig().getRFMode());
    }

    @Test
    void aProviderWithTheSameIdTakesThePlace() {
        var probe = TopBridge1122.probe();
        var first = new Named("test:same", info -> info.text("first"));
        var second = new Named("test:same", info -> info.text("second"));
        try {
            probe.registerProvider(first);
            int size = probe.mcc$providers().size();
            probe.registerProvider(second);
            assertEquals(size, probe.mcc$providers().size());
            assertTrue(probe.mcc$providers().stream().anyMatch(e -> e.value() == second));
        } finally {
            probe.mcc$providers().removeIf(e -> e.value() == first || e.value() == second);
        }
    }

    /** A provider that only writes. */
    private record Named(String id, java.util.function.Consumer<IProbeInfo> lines) implements IProbeInfoProvider {
        @Override
        public String getID() {
            return id;
        }

        @Override
        public void addProbeInfo(ProbeMode mode, IProbeInfo info, EntityPlayer player, World world, IBlockState state, IProbeHitData data) {
            lines.accept(info);
        }
    }

    @Test
    void markersBecomeStyledTextAndTranslations() {
        var c = TopText1122.component("{=m=}Mod {=i=}{*key.x*} \u00a7cred", k -> k.equals("key.x") ? "Value" : k);
        assertEquals("Mod Value red", c.getString());
        var siblings = c.getSiblings();
        assertEquals(net.minecraft.ChatFormatting.BLUE.getColor(), siblings.get(0).getStyle().getColor().getValue());
        assertTrue(siblings.get(0).getStyle().isItalic());
        assertEquals(net.minecraft.ChatFormatting.RED.getColor(), siblings.get(siblings.size() - 1).getStyle().getColor().getValue());
        assertEquals(net.minecraft.ChatFormatting.YELLOW.getColor(), TopText1122.component(TextStyleClass.WARNING + "x", null).getSiblings().get(0).getStyle().getColor().getValue());
        // unknown key stays readable
        assertEquals("some.key", TopText1122.component("{*some.key*}", k -> k).getString());
        assertEquals("{=i=}", TextStyleClass.INFO.toString());
    }

    @Test
    void numberFormatsMatchTop() {
        assertEquals("999 RF", ElementProgress.format(999, NumberFormat.COMPACT, "RF"));
        assertEquals("1.5 kRF", ElementProgress.format(1500, NumberFormat.COMPACT, "RF"));
        assertEquals("1.5 B", ElementProgress.format(1500, NumberFormat.COMPACT, "mB"));
        assertEquals("2.0 kB", ElementProgress.format(2_000_000, NumberFormat.COMPACT, "mB"));
        assertEquals("2.0 MRF", ElementProgress.format(2_000_000, NumberFormat.COMPACT, "RF"));
        assertEquals("12345 mB", ElementProgress.format(12345, NumberFormat.FULL, " mB"));
        assertEquals("12,345 mB", ElementProgress.format(12345, NumberFormat.COMMAS, " mB"));
        assertEquals("%", ElementProgress.format(12345, NumberFormat.NONE, "%"));
    }
}
