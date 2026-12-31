package legacyconnector.v1_7_10.net.minecraftforge.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Forge client hooks: custom item renderers (drawn through the item's modern model, see LegacyItemRenderer). */
public class MinecraftForgeClient {
    private static final Map<Item, IItemRenderer> RENDERERS = new ConcurrentHashMap<>();

    /** Forge 1.4.7: loads a texture file ahead of its first use; textures are resolved when bound here. */
    public static void preloadTexture(String texture) {}

    /** As Forge's map: a null renderer clears the item's (LOTR clears every item's on each resource reload, then registers anew). */
    public static void registerItemRenderer(Item item, IItemRenderer renderer) {
        if (item == null) return;
        HELD_FORMS.remove(item);
        if (renderer != null) RENDERERS.put(item, renderer);
        else RENDERERS.remove(item);
    }

    public static IItemRenderer getItemRenderer(ItemStack item, IItemRenderer.ItemRenderType type) {
        if (item == null || item.getItem() == null) return null;
        IItemRenderer r = RENDERERS.get(item.getItem());
        try {
            return r != null && r.handleRenderType(item, type) ? r : null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Items whose renderer is of a Forge that asked otherwise for the first person: true asks for {@code EQUIPPED} at once, false when the first form is declined. */
    private static final Map<Item, Boolean> HELD_FORMS = new ConcurrentHashMap<>();

    /**
     * {@code one}: Forge 1.4.7 knew {@code EQUIPPED} alone, for both views. {@code fallsBack}: Forge 1.5.2's ItemRenderer asked again with {@code EQUIPPED}
     * where no renderer took {@code EQUIPPED_FIRST_PERSON}; 1.6.4 and later did not.
     */
    public static void mcc$heldForms(Item item, boolean one, boolean fallsBack) {
        if (one || fallsBack) HELD_FORMS.put(item, one);
        else HELD_FORMS.remove(item);
    }

    /** The render type the Forge of the item's renderer asked for where 1.7.10 asks for {@code type}. */
    public static IItemRenderer.ItemRenderType mcc$form(ItemStack stack, IItemRenderer.ItemRenderType type) {
        if (type != IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON || stack == null || stack.getItem() == null) return type;
        Boolean one = HELD_FORMS.get(stack.getItem());
        if (one == null || !one && getItemRenderer(stack, type) != null) return type;
        return IItemRenderer.ItemRenderType.EQUIPPED;
    }

    public static boolean mcc$anyRenderer() {
        return !RENDERERS.isEmpty();
    }

    public static boolean mcc$hasRenderer(Item item) {
        return RENDERERS.containsKey(item);
    }

    public static IItemRenderer mcc$renderer(Item item) {
        return RENDERERS.get(item);
    }

    public static int getRenderPass() {
        // while a chunk is meshed, block renderers (Reika's pipes) ask for the pass of the chunk render, as 1.7.10's shared variable gave
        int world = ForgeHooksClient.mcc$get$worldRenderPass();
        // 1.7.10 answered ForgeHooksClient.renderPass as is: -1 outside the world's entity passes (an item renderer draws all its parts)
        return world >= 0 ? world : ForgeHooksClient.mcc$get$renderPass();
    }

    // Forge's private pool of free stencil bits (CoFH Core replaces it reflectively).
    private static java.util.BitSet stencilBits = new java.util.BitSet(8);

    static {
        stencilBits.set(0, 8);
    }

    /**
     * The display's stencil bits. 1.7.10 Forge created the display with an 8-bit stencil buffer when asked to (forge.forceDisplayStencil) and
     * answered 8 then; the layer always answers 8, so the main render target gets its stencil buffer once a mod takes a bit
     * ({@link #reserveStencilBit}). The 1.21 target has none by default.
     */
    public static int getStencilBits() {
        return 8;
    }

    public static int reserveStencilBit() {
        int bit = stencilBits.nextSetBit(0);
        if (bit >= 0) {
            stencilBits.clear(bit);
            mcc$ensureStencil();
        }
        return bit;
    }

    private static volatile boolean mcc$stencilRequested;

    /** Gives the main render target a stencil buffer (on the render thread; from another thread, at its next frame). */
    private static void mcc$ensureStencil() {
        if (mcc$stencilRequested || net.neoforged.fml.loading.FMLEnvironment.dist == null || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        mcc$stencilRequested = true;
        if (!mcc$Stencil.request()) mcc$stencilRequested = false;
    }

    /** The client-only part, in its own class: a dedicated server never loads it, nor verifies this class against the render target. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class mcc$Stencil {
        static boolean request() {
            if (net.minecraft.client.Minecraft.getInstance() == null) return false;
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) enable();
            else com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(mcc$Stencil::enable);
            return true;
        }

        private static void enable() {
            try {
                var target = net.minecraft.client.Minecraft.getInstance().getMainRenderTarget();
                if (target != null && !target.isStencilEnabled()) target.enableStencil();
            } catch (ThreadDeath | VirtualMachineError fatal) {
                throw fatal;
            } catch (Throwable t) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Framebuffer").warn("Could not give the main render target a stencil buffer", t);
            }
        }
    }

    public static void releaseStencilBit(int bit) {
        if (bit >= 0 && bit < 8) stencilBits.set(bit);
    }
}
