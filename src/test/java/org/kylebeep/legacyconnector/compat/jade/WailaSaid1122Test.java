package org.kylebeep.legacyconnector.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeHitData;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfo;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfoProvider;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ITheOneProbe;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ProbeMode;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.SpecialChars;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.ModuleRegistrar;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.top.TopBridge1122;
import org.kylebeep.legacyconnector.compat.top.TopNode;
import org.kylebeep.legacyconnector.compat.top.TopServer1122;
import org.kylebeep.legacyconnector.compat.top.TopText1122;

/** A mod that describes a block to Waila and to The One Probe in the same words has them once in Jade's box. */
class WailaSaid1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final Function<TopNode, String> TEXT = node -> node instanceof TopNode.Text t
            ? TopText1122.component(t.text(), key -> key.equals("test.stored") ? "Stored:" : key).getString() : null;

    private static TopNode.Text text(String text) {
        return new TopNode.Text(text);
    }

    private static TopNode.Layout box(boolean vertical, TopNode... parts) {
        return new TopNode.Layout(vertical, 2, 0, null, List.of(parts));
    }

    /** Waila's lines of one mod, all of them on the screen. */
    private static WailaSaid1122 said(String mod, String... lines) {
        var said = new WailaSaid1122();
        said.add(Set.of(mod), List.of(), List.of(lines));
        return said.shown(List.of(lines));
    }

    private static TopNode left(WailaSaid1122 said, String mod, TopNode part) {
        return said.without(part, Set.of(mod), TEXT);
    }

    @Test
    void theSameWordsAreShownOnce() {
        assertNull(left(said("chests", "\u00a76100 of: Redstone Dust"), "chests", text("\u00a7e100 of: \u00a7rRedstone Dust")));
        assertNull(left(said("chests", "\u00a76Stored: 5"), "chests", text("{=l=}{*test.stored*} {=i=}5")), "the probe's words in the player's language");
        assertNull(left(said("chests", "Stored:" + SpecialChars.TAB + SpecialChars.ALIGNRIGHT + "5"), "chests", text("Stored: 5")), "Waila's columns");
        assertNull(left(said("chests", "Stored: 5"), "chests", box(false, text("Stored:"), text("5"))), "a row of texts");
    }

    @Test
    void anotherNumberOrWordStays() {
        for (String other : List.of("101 of: Redstone Dust", "10 of: Redstone Dust", "100 of: Redstone", "1 00 of: Redstone Dust")) {
            var part = text(other);
            assertEquals(part, left(said("chests", "100 of: Redstone Dust"), "chests", part), other);
        }
    }

    @Test
    void anotherModsLineStays() {
        var part = text("Tier 2");
        assertEquals(part, left(said("chests", "Tier 2"), "machines", part));
        // a library's provider that a mod registered speaks for both
        var said = new WailaSaid1122();
        said.add(Set.of("library", "machines"), List.of(), List.of("Tier 2"));
        assertNull(left(said.shown(List.of("Tier 2")), "machines", part));
    }

    @Test
    void oneLineAnswersForOne() {
        var said = said("chests", "Empty");
        assertNull(left(said, "chests", text("Empty")));
        assertEquals(text("Empty"), left(said, "chests", text("Empty")));
    }

    @Test
    void whatWailaDoesNotShowDoesNotCount() {
        var said = new WailaSaid1122();
        said.add(Set.of("chests"), List.of("Chest"), List.of("Chest", "Empty", "Locked"));
        var shown = said.shown(List.of("Chest", "Locked")); // a listener took the other away
        assertEquals(text("Empty"), left(shown, "chests", text("Empty")));
        assertEquals(text("Chest"), left(shown, "chests", text("Chest")), "the line was there before the mod");
        assertNull(left(shown, "chests", text("Locked")));
    }

    @Test
    void moreThanTextStays() {
        var bar = new TopNode.Progress(5, 10, 0, 0, 0, 0, true, 0, "Stored: ", "", false, false, 100, 12);
        var item = new TopNode.Item(new CompoundTag(), 1, 20, 20);
        var said = said("chests", "Stored: 5", "Empty");
        assertEquals(bar, left(said, "chests", bar));
        var row = box(false, item, text("Empty"));
        assertEquals(row, left(said, "chests", row), "a picture and its text stay together");
        assertEquals(box(true, item), left(said, "chests", box(true, item, text("Empty"))), "of a column the line goes");
        assertNull(left(said("chests", "a", "b"), "chests", box(true, text("a"), text("b"))));
        assertNull(WailaSaid1122.words(SpecialChars.getRenderString("test.bar", "1") + "Empty"));
        assertNull(WailaSaid1122.words("\u00a7a "));
    }

    public static final class Probe implements Function<ITheOneProbe, Void>, IProbeInfoProvider {
        @Override
        public Void apply(ITheOneProbe probe) {
            probe.registerProvider(this);
            return null;
        }

        @Override
        public String getID() {
            return "said:twice";
        }

        @Override
        public void addProbeInfo(ProbeMode mode, IProbeInfo info, EntityPlayer player, World world, IBlockState state, IProbeHitData data) {
            info.item(null); // nothing to draw: no part of the box that is sent
            info.text("\u00a76Empty");
            info.text("Only here");
        }
    }

    @Test
    void theServerSaysWhoseEachPartIs() {
        var probe = TopBridge1122.probe();
        var before = List.copyOf(probe.mcc$providers());
        probe.mcc$providers().clear();
        try {
            probe.mcc$apply(new Probe(), "chests");
            CompoundTag data = TopServer1122.encode(TopBridge1122.lookAtBlock(ProbeMode.NORMAL, null, null, null, null, null), RegistryAccess.EMPTY);
            var box = (TopNode.Layout) TopNode.decode(data.getCompound(TopServer1122.KEY));
            var mods = data.getList(TopServer1122.MODS, Tag.TAG_STRING);
            assertEquals(List.of("chests", "chests"), mods.stream().map(Tag::getAsString).toList());
            assertEquals(List.of(text("Only here")), LegacyJadeTop1122.notSaid(box, mods, () -> said("chests", "Empty"), TEXT));
            assertEquals(box.children(), LegacyJadeTop1122.notSaid(box, mods, WailaSaid1122::new, TEXT), "with The One Probe alone all is shown");
        } finally {
            probe.mcc$providers().clear();
            probe.mcc$providers().addAll(before);
        }
    }

    @Test
    void theRegistrarKnowsWhoRegistered() {
        var registrar = ModuleRegistrar.instance();
        List<Object> by = new ArrayList<>();
        IWailaDataProvider provider = new IWailaDataProvider() {};
        registrar.mcc$by("chests");
        try {
            registrar.registerBodyProvider(provider, Block.class);
        } finally {
            registrar.mcc$by(null);
        }
        registrar.registerBodyProvider(provider, Block.class);
        registrar.body.removeIf(r -> {
            if (r.provider() != provider) return false;
            by.add(r.by());
            return true;
        });
        assertEquals(java.util.Arrays.asList("chests", null), by);
    }
}
