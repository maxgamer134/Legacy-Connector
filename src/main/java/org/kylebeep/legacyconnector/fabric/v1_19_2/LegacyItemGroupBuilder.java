package org.kylebeep.legacyconnector.fabric.v1_19_2;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192;

/** Fabric API's {@code FabricItemGroupBuilder}, gone since 1.19.3 made creative tabs registry entries: it makes the layer's 1.19.2 tab, registered with the given id. */
public final class LegacyItemGroupBuilder {
    private final Identifier id;
    private Supplier<ItemStack> icon = () -> ItemStack.EMPTY;
    private BiConsumer<List<ItemStack>, LegacyCreativeModeTab1192> items;

    private LegacyItemGroupBuilder(Identifier id) {
        this.id = id;
    }

    public static LegacyItemGroupBuilder create(Identifier id) {
        return new LegacyItemGroupBuilder(id);
    }

    public static LegacyCreativeModeTab1192 build(Identifier id, Supplier<ItemStack> icon) {
        return create(id).icon(icon).build();
    }

    public LegacyItemGroupBuilder icon(Supplier<ItemStack> icon) {
        this.icon = icon;
        return this;
    }

    public LegacyItemGroupBuilder stacksForDisplay(Consumer<List<ItemStack>> items) {
        return appendItems(items);
    }

    public LegacyItemGroupBuilder appendItems(Consumer<List<ItemStack>> items) {
        return appendItems((stacks, tab) -> items.accept(stacks));
    }

    public LegacyItemGroupBuilder appendItems(BiConsumer<List<ItemStack>, LegacyCreativeModeTab1192> items) {
        this.items = items;
        return this;
    }

    public LegacyCreativeModeTab1192 build() {
        return new Tab(id, icon, items);
    }

    private static final class Tab extends LegacyCreativeModeTab1192 {
        private final Supplier<ItemStack> icon;
        private final BiConsumer<List<ItemStack>, LegacyCreativeModeTab1192> items;

        Tab(Identifier id, Supplier<ItemStack> icon, BiConsumer<List<ItemStack>, LegacyCreativeModeTab1192> items) {
            super(id);
            this.icon = icon;
            this.items = items;
        }

        @Override
        public ItemStack makeIcon() {
            return icon.get();
        }

        @Override
        public void fillItemList(NonNullList<ItemStack> list) {
            if (items != null) items.accept(list, this);
            else super.fillItemList(list);
        }
    }
}
