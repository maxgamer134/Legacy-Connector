package org.kylebeep.legacyconnector.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.waila.ProviderCalls;
import snownee.jade.api.ITooltip;
import snownee.jade.api.ui.IElement;

/** The lists Waila's providers wrote in, and what of them reaches Jade's name line and mod name line. */
class WailaLinesTest {
    private static final ResourceLocation NAME = ResourceLocation.fromNamespaceAndPath("jade", "object_name"), OURS = ResourceLocation.fromNamespaceAndPath("legacyconnector", "own");

    private static List<String> list(String... lines) {
        return new ArrayList<>(List.of(lines));
    }

    @Test
    void wailasOwnLineLeavesJadesAlone() {
        assertEquals(new WailaLines.Plan(List.of("above"), null, false, List.of("below")), WailaLines.plan(list("above", "Name", "id", "below"), List.of("Name", "id")));
        assertEquals(new WailaLines.Plan(List.of(), null, false, List.of("a", "b")), WailaLines.plan(list("a", "b"), List.of()));
    }

    @Test
    void anotherFirstLineTakesTheNamesPlace() {
        assertEquals(new WailaLines.Plan(List.of(), "Right Name", false, List.of("below")), WailaLines.plan(list("Right Name", "id", "below"), List.of("Name", "id")));
        assertEquals(new WailaLines.Plan(List.of(), null, true, List.of()), WailaLines.plan(list("id"), List.of("Name", "id")));
    }

    @Test
    void theNameOfAnotherThingTakesThePlaceOfJades() {
        assertEquals(new WailaLines.Plan(List.of("above"), "Star", false, List.of("below")), WailaLines.plan(list("above", "Star", "id", "below"), List.of("Star", "id"), true));
        assertEquals(new WailaLines.Plan(List.of(), "Written over", false, List.of()), WailaLines.plan(list("Written over"), List.of("Star"), true));
    }

    @Test
    void aProviderThatThrowsCostsItsOwnLinesOnly() {
        List<String> lines = list("Name");
        lines = ProviderCalls.ask(lines, "first", tip -> {
            tip.add("one");
            return tip;
        });
        lines = ProviderCalls.ask(lines, "second", tip -> {
            throw new IllegalStateException("broken");
        });
        lines = ProviderCalls.ask(lines, "third", tip -> List.of(tip.get(0), "three"));
        assertEquals(List.of("Name", "three"), lines);
        lines = ProviderCalls.ask(lines, "fourth", tip -> {
            throw new NoClassDefFoundError("gone");
        });
        lines = ProviderCalls.ask(lines, "fifth", tip -> null);
        assertEquals(List.of("Name", "three", ProviderCalls.ERROR), lines);
        assertEquals("else", ProviderCalls.ask("sixth", "else", () -> {
            throw new IllegalStateException("broken");
        }));
    }

    @Test
    void theLinesStandWhereTheyStoodInWaila() {
        Tip tip = new Tip().with(NAME, "Name").with(OURS, "health");
        put(tip, new WailaLines.Plan(List.of("a", "b"), null, false, List.of("c")));
        assertEquals(List.of("a", "b", "Name", "health", "c"), tip.texts());
    }

    @Test
    void theNewNameIsJadesNameLine() {
        Tip tip = new Tip().with(NAME, "Name");
        put(tip, new WailaLines.Plan(List.of(), "Right Name", false, List.of("c")));
        assertEquals(List.of("Right Name", "c"), tip.texts());
        assertEquals(0, WailaLines.lineOf(tip, NAME));
        put(tip, new WailaLines.Plan(List.of(), null, true, List.of()));
        assertEquals(List.of("c"), tip.texts());
    }

    @Test
    void withoutJadesLineEverythingIsAdded() {
        Tip tip = new Tip();
        put(tip, new WailaLines.Plan(List.of("a"), "b", false, List.of("c", "")));
        assertEquals(List.of("a", "b", "c"), tip.texts());
    }

    private static void put(Tip tip, WailaLines.Plan plan) {
        BiConsumer<ITooltip, String> line = (to, text) -> to.add(new Text(text));
        WailaLines.put(tip, NAME, true, plan, line, Tip::new);
        assertTrue(tip.lines.stream().noneMatch(List::isEmpty));
    }

    /** Jade's tooltip without its drawing. */
    private static final class Tip implements ITooltip {
        final List<List<IElement>> lines = new ArrayList<>();

        Tip with(ResourceLocation tag, String text) {
            add(new Text(text).tag(tag));
            return this;
        }

        List<String> texts() {
            return lines.stream().map(line -> line.get(0).getMessage()).toList();
        }

        @Override
        public void clear() {
            lines.clear();
        }

        @Override
        public int size() {
            return lines.size();
        }

        @Override
        public void add(int index, IElement element) {
            lines.add(index, new ArrayList<>(List.of(element)));
        }

        @Override
        public void append(int index, IElement element) {
            lines.get(index).add(element);
        }

        @Override
        public boolean remove(ResourceLocation tag) {
            for (var line : lines) line.removeIf(e -> tag.equals(e.getTag()));
            return lines.removeIf(List::isEmpty);
        }

        @Override
        public boolean replace(ResourceLocation tag, UnaryOperator<List<List<IElement>>> operator) {
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).stream().noneMatch(e -> tag.equals(e.getTag()))) continue;
                var now = operator.apply(List.of(lines.remove(i)));
                for (int k = 0; k < now.size(); k++) lines.add(i + k, new ArrayList<>(now.get(k)));
                return true;
            }
            return false;
        }

        @Override
        public boolean replace(ResourceLocation tag, Component text) {
            return replace(tag, before -> List.of(List.of(new Text(text.getString()).tag(tag))));
        }

        @Override
        public List<IElement> get(ResourceLocation tag) {
            return lines.stream().flatMap(List::stream).filter(e -> tag.equals(e.getTag())).toList();
        }

        @Override
        public List<IElement> get(int index, IElement.Align align) {
            return lines.get(index).stream().filter(e -> e.getAlignment() == align).toList();
        }

        @Override
        public String getMessage() {
            return String.join("\n", texts());
        }

        @Override
        public String getMessage(ResourceLocation tag) {
            return "";
        }

        @Override
        public void setLineMargin(int index, snownee.jade.api.ui.ScreenDirection side, int margin) {
        }
    }

    private static final class Text implements IElement {
        private final String text;
        private ResourceLocation tag;

        Text(String text) {
            this.text = text;
        }

        @Override
        public IElement size(net.minecraft.world.phys.Vec2 size) {
            return this;
        }

        @Override
        public net.minecraft.world.phys.Vec2 getSize() {
            return net.minecraft.world.phys.Vec2.ZERO;
        }

        @Override
        public net.minecraft.world.phys.Vec2 getCachedSize() {
            return net.minecraft.world.phys.Vec2.ZERO;
        }

        @Override
        public void render(net.minecraft.client.gui.GuiGraphics graphics, float x, float y, float maxX, float maxY) {
        }

        @Override
        public IElement align(Align align) {
            return this;
        }

        @Override
        public Align getAlignment() {
            return Align.LEFT;
        }

        @Override
        public IElement translate(net.minecraft.world.phys.Vec2 by) {
            return this;
        }

        @Override
        public net.minecraft.world.phys.Vec2 getTranslation() {
            return net.minecraft.world.phys.Vec2.ZERO;
        }

        @Override
        public IElement tag(ResourceLocation tag) {
            this.tag = tag;
            return this;
        }

        @Override
        public ResourceLocation getTag() {
            return tag;
        }

        @Override
        public String getMessage() {
            return text;
        }

        @Override
        public String getCachedMessage() {
            return text;
        }

        @Override
        public IElement clearCachedMessage() {
            return this;
        }

        @Override
        public IElement message(String message) {
            return this;
        }
    }
}
