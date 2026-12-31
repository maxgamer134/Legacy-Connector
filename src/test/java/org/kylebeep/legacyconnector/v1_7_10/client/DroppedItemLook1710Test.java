package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderItem;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.client.ForgeHooksClient;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Items a mod draws itself: how often, where and by whom, as RenderItem and ForgeHooksClient of 1.7.10 did it. */
class DroppedItemLook1710Test {
    private static Item item;
    private final Drawn drawn = new Drawn();

    private static final class Drawn implements IItemRenderer {
        final List<Vector3f> at = new ArrayList<>();
        final List<Object[]> data = new ArrayList<>();
        ItemRendererHelper asksFor = ItemRendererHelper.BLOCK_3D;

        @Override public boolean handleRenderType(ItemStack stack, ItemRenderType type) { return type == ItemRenderType.ENTITY; }
        @Override public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) { return helper == asksFor; }
        @Override public void renderItem(ItemRenderType type, ItemStack stack, Object... d) {
            at.add(RenderContext.pose().last().pose().getTranslation(new Vector3f()));
            data.add(d);
        }
    }

    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        // the renderer holds the game object, which asks for the game folder
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        item = new Item();
    }

    @BeforeEach
    void begin() {
        MinecraftForgeClient.registerItemRenderer(item, drawn);
        RenderContext.beginItem(new PoseStack(), null, 0, 0);
    }

    @AfterEach
    void end() {
        RenderContext.endItem();
        MinecraftForgeClient.registerItemRenderer(item, null);
    }

    private static ItemStack stack() {
        return new ItemStack(item, 1, 0);
    }

    /** The test's item is in no registry: an entity's own stack would come back as the stone of an empty one. */
    private static EntityItem dropped() {
        return new EntityItem(null, 0, 0, 0) {
            @Override public ItemStack getEntityItem() { return stack(); }
        };
    }

    @Test
    void theHookDrawsEveryCopyApart() {
        RenderBlocks blocks = new RenderBlocks();
        EntityItem entity = new EntityItem(null, 0, 0, 0, stack());
        assertTrue(ForgeHooksClient.renderEntityItem(entity, stack(), 0.15F, 0, new Random(187L), null, blocks, 3));
        assertEquals(3, drawn.at.size());
        assertEquals(new Vector3f(0, -0.15F, 0), drawn.at.get(0), "a renderer that does not ask for the bobbing does not bob");
        Random r = new Random(187L);
        for (int i = 1; i < 3; i++) {
            Vector3f p = new Vector3f((r.nextFloat() * 2 - 1) * 0.2F, (r.nextFloat() * 2 - 1) * 0.2F - 0.15F, (r.nextFloat() * 2 - 1) * 0.2F);
            assertTrue(p.distance(drawn.at.get(i)) < 1.0E-5F, p + " and " + drawn.at.get(i));
        }
        assertArrayEquals(new Object[] {blocks, entity}, drawn.data.get(0));
    }

    @Test
    void aFlatOneIsDrawnOnceAndBobsWhenItAsks() {
        drawn.asksFor = IItemRenderer.ItemRendererHelper.ENTITY_BOBBING;
        assertTrue(ForgeHooksClient.renderEntityItem(null, stack(), 0.15F, 0, new Random(187L), null, null, 5));
        assertEquals(List.of(new Vector3f()), drawn.at);
    }

    @Test
    void withoutARendererTheCallerDraws() {
        MinecraftForgeClient.registerItemRenderer(item, null);
        assertFalse(ForgeHooksClient.renderEntityItem(null, stack(), 0, 0, new Random(), null, null, 1));
    }

    @Test
    void theRendererSaysHowOftenAndWhetherItBobs() {
        List<Byte> asked = new ArrayList<>();
        RenderItem own = new RenderItem() {
            @Override public boolean shouldBob() { return false; }
            @Override public byte getMiniBlockCount(ItemStack stack, byte original) {
                asked.add(original);
                return 2;
            }
        };
        EntityItem entity = new EntityItem(null, 0, 0, 0) {
            @Override public ItemStack getEntityItem() { return new ItemStack(item, 21, 0); }
        };
        DroppedItemLook.draw(own, entity, 1, 2, 3, 0, null, null);
        assertEquals(List.of((byte) 4), asked);
        assertEquals(2, drawn.at.size());
        assertEquals(new Vector3f(1, 2, 3), drawn.at.get(0));
        drawn.at.clear();
        EntityItem.mcc$set$hoverStart(entity, 0);
        DroppedItemLook.draw(new RenderItem(), entity, 1, 2, 3, 0, null, null);
        assertEquals(4, drawn.at.size());
        assertTrue(new Vector3f(1, 2, 3).distance(drawn.at.get(0)) < 1.0E-5F, "the renderer did not ask for the bobbing");
    }

    @Test
    void aDropInTheWorldTurnsAndBobsOnlyWhenTheRendererAsks() {
        List<org.joml.Matrix4f> drawnAt = new ArrayList<>();
        MinecraftForgeClient.registerItemRenderer(item, new IItemRenderer() {
            @Override public boolean handleRenderType(ItemStack stack, ItemRenderType type) { return type == ItemRenderType.ENTITY; }
            @Override public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) { return false; }
            @Override public void renderItem(ItemRenderType type, ItemStack stack, Object... d) {
                drawnAt.add(new org.joml.Matrix4f(RenderContext.pose().last().pose()));
            }
        });
        EntityItem entity = dropped();
        EntityItem.mcc$set$hoverStart(entity, 1.0F); // would turn and lift it
        assertTrue(LegacyItemRenderer.drawDropped(entity, 0, new PoseStack(), null, 0));
        // 1/8 up (the entity's own position), then the half size of a flat one; no turn, no bob
        assertTrue(new org.joml.Matrix4f().translate(0, 0.125F, 0).scale(0.5F).equals(drawnAt.get(0), 1.0E-5F), drawnAt.get(0).toString());
    }

    /**
     * RenderItemFrame drew the item 0.18 below the frame's middle; RenderItem raised it by the bob of a new entity (0.1), Forge took that back unless asked for.
     * A map's renderer takes the item only while {@code renderInFrame} is set.
     */
    @Test
    void anItemInAFrameIsDrawnAsOneInAFrame() {
        for (IItemRenderer.ItemRendererHelper asks : new IItemRenderer.ItemRendererHelper[] {null, IItemRenderer.ItemRendererHelper.ENTITY_BOBBING,
                IItemRenderer.ItemRendererHelper.BLOCK_3D}) {
            List<org.joml.Matrix4f> drawnAt = new ArrayList<>();
            MinecraftForgeClient.registerItemRenderer(item, new IItemRenderer() {
                @Override public boolean handleRenderType(ItemStack stack, ItemRenderType type) { return RenderItem.renderInFrame && type == ItemRenderType.ENTITY; }
                @Override public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) { return helper == asks; }
                @Override public void renderItem(ItemRenderType type, ItemStack stack, Object... d) {
                    drawnAt.add(new org.joml.Matrix4f(RenderContext.pose().last().pose()));
                    throw new IllegalStateException("a renderer that fails");
                }
            });
            EntityItem entity = dropped();
            EntityItem.mcc$set$hoverStart(entity, 0);
            PoseStack pose = new PoseStack();
            // a frame on the north side of a block to its south, facing out to the south: ItemFrameRenderer turns by 180 - 0, RenderItemFrame turned by 180 + 180
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
            pose.scale(0.5F, 0.5F, 0.5F); // the game's half size
            assertFalse(LegacyItemRenderer.drawDropped(entity, 0, pose, null, 0), "on the ground it is the game's");
            assertTrue(LegacyItemRenderer.drawFramed(entity, pose, null, 0));
            assertFalse(RenderItem.renderInFrame);
            var want = new org.joml.Matrix4f();
            if (asks == null) want.translate(0, -0.18F, 0).scale(0.5F);
            else if (asks == IItemRenderer.ItemRendererHelper.ENTITY_BOBBING) want.translate(0, -0.08F, 0).scale(0.5F);
            else want.translate(0, -0.1175F, 0).rotateY((float) -Math.PI / 2).scale(0.625F);
            assertEquals(1, drawnAt.size());
            assertTrue(want.equals(drawnAt.get(0), 1.0E-5F), asks + ": " + drawnAt.get(0));
        }
    }

    @Test
    void theFramedItemIsForgottenWithItsWorld() throws Exception {
        var kept = LegacyItemRenderer.class.getDeclaredField("framed");
        var level = LegacyItemRenderer.class.getDeclaredField("framedLevel");
        kept.setAccessible(true);
        level.setAccessible(true);
        kept.set(null, dropped());
        level.set(null, new Object());
        org.kylebeep.legacyconnector.core.WorldStateReset.clientLoggedOut();
        assertEquals(null, kept.get(null));
        assertEquals(null, level.get(null));
    }

    @Test
    void aDropWithoutARendererIsTheGames() {
        MinecraftForgeClient.registerItemRenderer(item, null);
        assertFalse(LegacyItemRenderer.drawDropped(dropped(), 0, new PoseStack(), null, 0));
    }

    /** A 1.4.7 renderer draws tile numbers of the item's own sheet: binding the item atlas first must not lose it. */
    @Test
    @SuppressWarnings("unchecked")
    void aRendererOfTileNumbersHasItsSheet() throws ReflectiveOperationException {
        var cut = org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.class.getDeclaredField("CUT");
        cut.setAccessible(true);
        var known = (java.util.Map<String, Boolean>) cut.get(null);
        String sheet = "/somemod/items.png";
        Item numbered = new Item() {
            @Override public String getTextureFile() { return sheet; }
        };
        List<String> sheets = new ArrayList<>();
        MinecraftForgeClient.registerItemRenderer(numbered, new IItemRenderer() {
            @Override public boolean handleRenderType(ItemStack stack, ItemRenderType type) { return true; }
            @Override public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) { return false; }
            @Override public void renderItem(ItemRenderType type, ItemStack stack, Object... d) { sheets.add(RenderContext.sheet()); }
        });
        known.put(sheet, true);
        try {
            var textures = org.kylebeep.legacyconnector.Allocated.of(Textures.class);
            assertTrue(ForgeHooksClient.renderEntityItem(null, new ItemStack(numbered, 1, 0), 0, 0, new Random(), textures, null, 1));
        } finally {
            known.remove(sheet);
            MinecraftForgeClient.registerItemRenderer(numbered, null);
        }
        assertEquals(List.of(sheet), sheets);
        assertNull(RenderContext.sheet());
    }

    /** Binds as the texture manager does, without the game's. */
    private static class Textures extends legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager {
        Textures() {
            super();
        }

        @Override
        public void bindTexture(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation location) {
            RenderContext.setSheet(null);
        }
    }

    @Test
    void filtersComeBack() {
        assertArrayEquals(new int[] {9987, 9729}, filters(true, true));
        assertArrayEquals(new int[] {9729, 9729}, filters(true, false));
        assertArrayEquals(new int[] {9986, 9728}, filters(false, true));
        assertArrayEquals(new int[] {9728, 9728}, filters(false, false));
        var texture = new net.minecraft.client.renderer.texture.SimpleTexture(net.minecraft.resources.ResourceLocation.withDefaultNamespace("x"));
        assertNull(LegacyTextureFilters.of(texture));
        LegacyTextureFilters.record(texture, 0x2801, 9729);
        int[] before = LegacyTextureFilters.of(texture);
        LegacyTextureFilters.record(texture, 0x2801, 9728);
        LegacyTextureFilters.restore(texture, before);
        assertArrayEquals(new int[] {9729, 0}, LegacyTextureFilters.of(texture));
        LegacyTextureFilters.restore(texture, null);
        assertNull(LegacyTextureFilters.of(texture));
    }

    private static int[] filters(boolean blur, boolean mipmap) {
        try {
            var m = legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureUtil.class.getDeclaredMethod("mcc$filters", boolean.class, boolean.class);
            m.setAccessible(true);
            return (int[]) m.invoke(null, blur, mipmap);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
