package legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ElementAlignment;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IElement;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IEntityStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IIconStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IItemStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ILayoutStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProbeInfo;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.IProgressStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.api.ITextStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementEntity;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementIcon;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementItem;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementItemLabel;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementProgress;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.elements.ElementText;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.EntityStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.IconStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.ItemStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.LayoutStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.ProgressStyle;
import legacyconnector.v1_12_2.mcjty.theoneprobe.apiimpl.styles.TextStyle;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * The tree a provider fills: a vertical or horizontal layout holding text, items, bars, icons, entities, custom elements and child layouts.
 * Like TOP's own ElementVertical/ElementHorizontal, {@code horizontal()} and {@code vertical()} return the child, so a provider's chained calls
 * add to it. The Jade bridge flattens the tree into tooltip lines.
 */
public class ProbeInfo implements IProbeInfo, IElement {
    private final List<IElement> elements = new ArrayList<>();
    private final boolean vertical;
    private final ILayoutStyle style;

    public ProbeInfo() {
        this(true, new LayoutStyle());
    }

    public ProbeInfo(boolean vertical, ILayoutStyle style) {
        this.vertical = vertical;
        this.style = style == null ? new LayoutStyle() : style;
    }

    public List<IElement> getElements() {
        return elements;
    }

    public boolean isVertical() {
        return vertical;
    }

    public ILayoutStyle getStyle() {
        return style;
    }

    @Override
    public ILayoutStyle defaultLayoutStyle() {
        return new LayoutStyle();
    }

    @Override
    public IProgressStyle defaultProgressStyle() {
        return new ProgressStyle();
    }

    @Override
    public ITextStyle defaultTextStyle() {
        return new TextStyle();
    }

    @Override
    public IItemStyle defaultItemStyle() {
        return new ItemStyle();
    }

    @Override
    public IEntityStyle defaultEntityStyle() {
        return new EntityStyle();
    }

    @Override
    public IIconStyle defaultIconStyle() {
        return new IconStyle();
    }

    @Override
    public IProbeInfo icon(ResourceLocation icon, int u, int v, int w, int h, IIconStyle style) {
        elements.add(new ElementIcon(icon, u, v, w, h, style));
        return this;
    }

    @Override
    public IProbeInfo icon(ResourceLocation icon, int u, int v, int w, int h) {
        return icon(icon, u, v, w, h, defaultIconStyle());
    }

    @Override
    public IProbeInfo entity(String entityName, IEntityStyle style) {
        elements.add(new ElementEntity(entityName, style));
        return this;
    }

    @Override
    public IProbeInfo entity(String entityName) {
        return entity(entityName, defaultEntityStyle());
    }

    @Override
    public IProbeInfo entity(Entity entity, IEntityStyle style) {
        elements.add(new ElementEntity(entity, style));
        return this;
    }

    @Override
    public IProbeInfo entity(Entity entity) {
        return entity(entity, defaultEntityStyle());
    }

    @Override
    public IProbeInfo text(String text, ITextStyle style) {
        elements.add(new ElementText(text));
        return this;
    }

    @Override
    public IProbeInfo text(String text) {
        elements.add(new ElementText(text));
        return this;
    }

    @Override
    public IProbeInfo item(ItemStack stack, IItemStyle style) {
        elements.add(new ElementItem(stack, style));
        return this;
    }

    @Override
    public IProbeInfo item(ItemStack stack) {
        return item(stack, defaultItemStyle());
    }

    @Override
    public IProbeInfo itemLabel(ItemStack stack, ITextStyle style) {
        elements.add(new ElementItemLabel(stack));
        return this;
    }

    @Override
    public IProbeInfo itemLabel(ItemStack stack) {
        return itemLabel(stack, defaultTextStyle());
    }

    @Override
    public IProbeInfo progress(int current, int max, IProgressStyle style) {
        elements.add(new ElementProgress(current, max, style));
        return this;
    }

    @Override
    public IProbeInfo progress(int current, int max) {
        return progress(current, max, defaultProgressStyle());
    }

    @Override
    public IProbeInfo progress(long current, long max, IProgressStyle style) {
        elements.add(new ElementProgress(current, max, style));
        return this;
    }

    @Override
    public IProbeInfo progress(long current, long max) {
        return progress(current, max, defaultProgressStyle());
    }

    @Override
    public IProbeInfo horizontal(ILayoutStyle style) {
        ProbeInfo child = new ProbeInfo(false, style);
        elements.add(child);
        return child;
    }

    @Override
    public IProbeInfo horizontal() {
        return horizontal(new LayoutStyle().alignment(ElementAlignment.ALIGN_TOPLEFT));
    }

    @Override
    public IProbeInfo vertical(ILayoutStyle style) {
        ProbeInfo child = new ProbeInfo(true, style);
        elements.add(child);
        return child;
    }

    @Override
    public IProbeInfo vertical() {
        return vertical(new LayoutStyle().borderColor(null).spacing(0));
    }

    @Override
    public IProbeInfo element(IElement element) {
        if (element != null) elements.add(element);
        return this;
    }

    // IElement: a layout is itself an element of its parent

    @Override
    public void render(int x, int y) {
    }

    @Override
    public int getWidth() {
        return 0;
    }

    @Override
    public int getHeight() {
        return 0;
    }

    @Override
    public void toBytes(io.netty.buffer.ByteBuf buf) {
    }

    @Override
    public int getID() {
        return vertical ? 6 : 7;
    }
}
