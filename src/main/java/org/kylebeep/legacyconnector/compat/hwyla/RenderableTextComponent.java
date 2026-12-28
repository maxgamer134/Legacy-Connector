package org.kylebeep.legacyconnector.compat.hwyla;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** A tooltip line that is drawn by {@link ITooltipRenderer}s instead of written. Its text is empty: only the Jade half looks into it. */
public class RenderableTextComponent implements Component {
    private final List<RenderContainer> renderers = new ArrayList<>();
    private final List<Component> siblings = new ArrayList<>();

    public RenderableTextComponent(Identifier id, CompoundTag data) {
        renderers.add(new RenderContainer(id, data));
    }

    public RenderableTextComponent(RenderableTextComponent... parts) {
        this((Component[]) parts);
    }

    /** Parts side by side; a part that is plain text is kept as a container without an id. */
    public RenderableTextComponent(Component... parts) {
        for (Component part : parts) {
            if (part instanceof RenderableTextComponent r) renderers.addAll(r.renderers);
            else renderers.add(new RenderContainer(part));
        }
    }

    public List<RenderContainer> getRenderers() {
        return renderers;
    }

    @Override
    public Style getStyle() {
        return Style.EMPTY;
    }

    @Override
    public ComponentContents getContents() {
        return PlainTextContents.EMPTY;
    }

    @Override
    public List<Component> getSiblings() {
        return siblings;
    }

    @Override
    public FormattedCharSequence getVisualOrderText() {
        return FormattedCharSequence.EMPTY;
    }

    /** One drawn part: the renderer's name and what it draws. */
    public static class RenderContainer {
        private final Identifier id;
        private final CompoundTag data;
        private final Component text;

        public RenderContainer(Identifier id, CompoundTag data) {
            this.id = id;
            this.data = data;
            this.text = null;
        }

        RenderContainer(Component text) {
            this.id = null;
            this.data = new CompoundTag();
            this.text = text;
        }

        public Identifier getId() {
            return id;
        }

        public CompoundTag getData() {
            return data;
        }

        /** The plain text of this part, or null for a drawn one. */
        public Component text() {
            return text;
        }

        public ITooltipRenderer getRenderer() {
            return id == null ? null : HwylaRegistrar.INSTANCE.renderer(id);
        }
    }
}
