package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBox;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/** Test classes of a "mod": model boxes that draw themselves or not, items with and without their own share tag. */
public final class HookRenderAndItems {
    private HookRenderAndItems() {}

    /** An extruded-texture box: draws its own quads. */
    public abstract static class OwnBox extends ModelBox {
        protected OwnBox(ModelRenderer part) {
            super(part, 0, 0, 0F, 0F, 0F, 0, 0, 0, 0F);
        }

        @Override
        public void render(BufferBuilder buffer, float scale) {
        }
    }

    /** A box that inherits its drawing from one that draws itself. */
    public abstract static class InheritedBox extends OwnBox {
        protected InheritedBox(ModelRenderer part) {
            super(part);
        }
    }

    /** A box that only names itself. */
    public abstract static class PlainBox extends ModelBox {
        protected PlainBox(ModelRenderer part) {
            super(part, 0, 0, 0F, 0F, 0F, 1, 1, 1, 0F);
        }
    }

    /** Sends a reduced tag and rebuilds the full one on receipt. */
    public static class HidingItem extends Item {
        @Override
        public NBTTagCompound getNBTShareTag(ItemStack stack) {
            return null;
        }

        @Override
        public void readNBTShareTag(ItemStack stack, NBTTagCompound nbt) {
            stack.setTagCompound(nbt);
        }
    }

    /** Sends nothing at all (only getShareTag). */
    public static class SilentItem extends Item {
        @Override
        public boolean getShareTag() {
            return false;
        }
    }

    public static class PlainItem extends Item {
    }

    /** Names itself above the hotbar and claims another mod as its maker. */
    public static class TippedItem extends Item {
        @Override
        public String getHighlightTip(ItemStack item, String displayName) {
            return "* " + displayName;
        }

        @Override
        public String getCreatorModId(ItemStack stack) {
            return "othermod";
        }
    }
}
