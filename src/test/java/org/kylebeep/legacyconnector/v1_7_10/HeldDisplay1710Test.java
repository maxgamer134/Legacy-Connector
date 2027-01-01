package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;

/**
 * An item is held where 1.7.10 held it. Each case runs the original's steps (ItemRenderer.renderItemInFirstPerson and renderItem, RenderPlayer's
 * and RenderBiped's grips, RenderBlocks.renderBlockAsItem) and the game's own steps with the model's transform, and compares where the corners land.
 */
class HeldDisplay1710Test {
    private static final float[][] SWINGS = {{0F, 1F}, {0.25F, 1F}, {0.6F, 1F}, {0F, 0.5F}};

    private static OpenItemRegistry items;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        items = OpenItemRegistry.open();
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    // ---- the original

    private static PoseStack oldFirst(float swing, float equipped) {
        PoseStack p = new PoseStack();
        float root = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        p.translate(-root * 0.4F, Mth.sin(Mth.sqrt(swing) * Mth.PI * 2F) * 0.2F, -Mth.sin(swing * Mth.PI) * 0.2F);
        p.translate(0.7F * 0.8F, -0.65F * 0.8F - (1F - equipped) * 0.6F, -0.9F * 0.8F);
        p.mulPose(Axis.YP.rotationDegrees(45F));
        p.mulPose(Axis.YP.rotationDegrees(-Mth.sin(swing * swing * Mth.PI) * 20F));
        p.mulPose(Axis.ZP.rotationDegrees(-root * 20F));
        p.mulPose(Axis.XP.rotationDegrees(-root * 80F));
        p.scale(0.4F, 0.4F, 0.4F);
        return p;
    }

    /** From RenderPlayer's {@code bipedRightArm.postRender} on. */
    private static PoseStack oldThird(boolean full3d, boolean turned) {
        PoseStack p = new PoseStack();
        p.translate(-0.0625F, 0.4375F, 0.0625F);
        if (full3d) {
            if (turned) {
                p.mulPose(Axis.ZP.rotationDegrees(180F));
                p.translate(0F, -0.125F, 0F);
            }
            p.translate(0F, 0.1875F, 0F);
            p.scale(0.625F, -0.625F, 0.625F);
            p.mulPose(Axis.XP.rotationDegrees(-100F));
            p.mulPose(Axis.YP.rotationDegrees(45F));
        } else {
            p.translate(0.25F, 0.1875F, -0.1875F);
            p.scale(0.375F, 0.375F, 0.375F);
            p.mulPose(Axis.ZP.rotationDegrees(60F));
            p.mulPose(Axis.XP.rotationDegrees(-90F));
            p.mulPose(Axis.ZP.rotationDegrees(20F));
        }
        return p;
    }

    private static PoseStack oldThirdBlock() {
        PoseStack p = new PoseStack();
        p.translate(-0.0625F, 0.4375F, 0.0625F);
        p.translate(0F, 0.1875F, -0.3125F);
        p.mulPose(Axis.XP.rotationDegrees(20F));
        p.mulPose(Axis.YP.rotationDegrees(45F));
        p.scale(-0.375F, -0.375F, 0.375F);
        return p;
    }

    private static PoseStack oldIcon(PoseStack p) {
        p.translate(0F, -0.3F, 0F);
        p.scale(1.5F, 1.5F, 1.5F);
        p.mulPose(Axis.YP.rotationDegrees(50F));
        p.mulPose(Axis.ZP.rotationDegrees(335F));
        p.translate(-0.9375F, -0.0625F, 0F);
        return p;
    }

    // ---- the game

    private static PoseStack newFirst(float swing, float equipped, int side) {
        PoseStack p = new PoseStack();
        float root = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        p.translate(side * -0.4F * root, 0.2F * Mth.sin(Mth.sqrt(swing) * Mth.PI * 2F), -0.2F * Mth.sin(swing * Mth.PI));
        p.translate(side * 0.56F, -0.52F + (1F - equipped) * -0.6F, -0.72F);
        p.mulPose(Axis.YP.rotationDegrees(side * (45F + Mth.sin(swing * swing * Mth.PI) * -20F)));
        p.mulPose(Axis.ZP.rotationDegrees(side * root * -20F));
        p.mulPose(Axis.XP.rotationDegrees(root * -80F));
        p.mulPose(Axis.YP.rotationDegrees(side * -45F));
        return p;
    }

    /** ItemInHandLayer, from the arm bone on. */
    private static PoseStack newThird(int side) {
        PoseStack p = new PoseStack();
        p.mulPose(Axis.XP.rotationDegrees(-90F));
        p.mulPose(Axis.YP.rotationDegrees(180F));
        p.translate(side / 16F, 0.125F, -0.625F);
        return p;
    }

    private static PoseStack shown(PoseStack p, JsonObject display, String context, boolean left) {
        JsonObject t = display.getAsJsonObject(context);
        new ItemTransform(vector(t, "rotation"), vector(t, "translation").mul(1 / 16F), vector(t, "scale")).apply(left, p);
        p.translate(-0.5F, -0.5F, -0.5F);
        return p;
    }

    private static Vector3f vector(JsonObject t, String key) {
        var a = t.getAsJsonArray(key);
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    // ---- where things land

    /** renderItemIn2D draws the icon's right edge at x 0, the model's square has it at x 1; both are a sixteenth thick, compared at its middle. */
    private static double icons(PoseStack before, PoseStack now, float mirror) {
        double far = 0;
        for (int i = 0; i < 4; i++) {
            float right = i & 1, up = i >> 1;
            Vector3f a = before.last().pose().transformPosition(new Vector3f(1 - right, up, -1 / 32F)).mul(mirror, 1, 1);
            far = Math.max(far, a.distance(now.last().pose().transformPosition(new Vector3f(right, up, 0.5F))));
        }
        return far;
    }

    private static double cubes(PoseStack before, PoseStack now) {
        before.translate(-0.5F, -0.5F, -0.5F);
        double far = 0;
        for (int i = 0; i < 8; i++) {
            Vector3f corner = new Vector3f(i & 1, i >> 1 & 1, i >> 2);
            far = Math.max(far, before.last().pose().transformPosition(new Vector3f(corner)).distance(now.last().pose().transformPosition(corner)));
        }
        return far;
    }

    private static void iconIsHeldAsBefore(JsonObject display, boolean full3d, boolean turned) {
        for (float[] s : SWINGS) {
            for (int side : new int[] {1, -1}) {
                PoseStack before = oldFirst(s[0], s[1]);
                if (turned) before.mulPose(Axis.YP.rotationDegrees(180F));
                assertEquals(0, icons(oldIcon(before), shown(newFirst(s[0], s[1], side), display, "firstperson_" + (side > 0 ? "right" : "left") + "hand", side < 0), side),
                        1e-3, "first person, swing " + s[0] + " equipped " + s[1] + " side " + side);
            }
        }
        for (int side : new int[] {1, -1}) {
            assertEquals(0, icons(oldIcon(oldThird(full3d, turned)), shown(newThird(side), display, "thirdperson_" + (side > 0 ? "right" : "left") + "hand", side < 0), side),
                    1e-3, "third person, side " + side);
        }
    }

    private static void cubeIsHeldAsBefore(JsonObject display, boolean turned) {
        for (float[] s : SWINGS) {
            PoseStack before = oldFirst(s[0], s[1]);
            if (turned) before.mulPose(Axis.YP.rotationDegrees(90F));
            assertEquals(0, cubes(before, shown(newFirst(s[0], s[1], 1), display, "firstperson_righthand", false)), 1e-3, "first person, swing " + s[0]);
        }
        PoseStack before = oldThirdBlock();
        if (turned) before.mulPose(Axis.YP.rotationDegrees(90F));
        assertEquals(0, cubes(before, shown(newThird(1), display, "thirdperson_righthand", false)), 1e-3, "third person");
    }

    /** The sides of a cube that look at the viewer in the first person; in the left hand those of the mirror image, east for west. */
    private static String seen(JsonObject display, boolean left) {
        var pose = shown(newFirst(0, 1, left ? -1 : 1), display, "firstperson_" + (left ? "left" : "right") + "hand", left).last().pose();
        var out = new StringBuilder();
        for (var side : net.minecraft.core.Direction.values()) {
            var middle = pose.transformPosition(0.5F + side.getStepX() * 0.5F, 0.5F + side.getStepY() * 0.5F, 0.5F + side.getStepZ() * 0.5F, new org.joml.Vector3f());
            var out3 = pose.transformDirection(side.getStepX(), side.getStepY(), side.getStepZ(), new org.joml.Vector3f());
            if (middle.dot(out3) < 0) out.append(left && side.getAxis() == net.minecraft.core.Direction.Axis.X ? side.getOpposite() : side).append(' ');
        }
        return out.toString();
    }

    @Test
    void theLeftHandShowsTheSidesTheRightOneShows() {
        for (boolean turned : new boolean[] {true, false}) {
            JsonObject display = new JsonObject();
            HeldDisplay1710.block(display, turned);
            assertEquals(seen(display, false), seen(display, true), "turned " + turned);
            assertEquals(turned, seen(display, false).contains("north"), "a furnace's front is seen, right hand");
        }
    }

    // ---- the models the pack gets

    private static JsonObject modelOf(Item item) {
        item.mcc$variants.put(0, new LegacyItemAdapter(item, 0, new net.minecraft.world.item.Item.Properties()));
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        Assets1710.itemModels(item, false, out);
        assertEquals(1, out.size());
        return JsonParser.parseString(new String(out.values().iterator().next().get(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static class Thing extends Item {
        private final boolean tool, turned;

        Thing(boolean tool, boolean turned) {
            this.tool = tool;
            this.turned = turned;
            itemIcon = new Icon();
        }

        @Override
        public boolean isFull3D() {
            return tool;
        }

        @Override
        public boolean shouldRotateAroundWhenRendering() {
            return turned;
        }
    }

    private static final class Icon implements IIcon {
        @Override public int getIconWidth() { return 16; }
        @Override public int getIconHeight() { return 16; }
        @Override public float getMinU() { return 0; }
        @Override public float getMaxU() { return 1; }
        @Override public float getInterpolatedU(double u) { return 0; }
        @Override public float getMinV() { return 0; }
        @Override public float getMaxV() { return 1; }
        @Override public float getInterpolatedV(double v) { return 0; }
        @Override public String getIconName() { return "testmod:thing"; }
    }

    @Test
    void aFlatItem() {
        JsonObject model = modelOf(new Thing(false, false));
        assertEquals("minecraft:item/generated", model.get("parent").getAsString());
        iconIsHeldAsBefore(model.getAsJsonObject("display"), false, false);
        assertFalse(model.getAsJsonObject("display").has("gui"), "slots, frames and drops stay the parent's");
    }

    @Test
    void aTool() {
        iconIsHeldAsBefore(modelOf(new Thing(true, false)).getAsJsonObject("display"), true, false);
    }

    @Test
    void aRod() {
        iconIsHeldAsBefore(modelOf(new Thing(true, true)).getAsJsonObject("display"), true, true);
    }

    /** RenderPlayer asked shouldRotateAroundWhenRendering inside its isFull3D branch, the first person always. */
    @Test
    void aFlatItemThatTurns() {
        iconIsHeldAsBefore(modelOf(new Thing(false, true)).getAsJsonObject("display"), false, true);
    }

    /** Icons chosen by the stack are drawn by LegacyItemRenderer in the same square. */
    @Test
    void anIconDrawnByTheLayer() {
        iconIsHeldAsBefore(Assets1710.builtinDisplay(false, false, false, true, false), true, false);
        iconIsHeldAsBefore(Assets1710.builtinDisplay(false, false, false, false, false), false, false);
    }

    @Test
    void aBlock() {
        cubeIsHeldAsBefore(modelOf(new legacyconnector.v1_7_10.net.minecraft.item.ItemBlock(
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace)).getAsJsonObject("display"), true);
    }

    /** 1.2.5's renderBlockAsItem (vl.a(pb,int,float)) calls no glRotatef; its RenderPlayer turned a block on the head by 180 degrees, not 90. */
    @Test
    void aBlockOf125() {
        JsonObject model = new JsonObject();
        Assets1710.heldBlock(model, legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace, true);
        JsonObject display = model.getAsJsonObject("display");
        cubeIsHeldAsBefore(display, false);
        assertEquals(display.getAsJsonObject("firstperson_righthand"), display.getAsJsonObject("firstperson_lefthand"));
        JsonObject later = new JsonObject();
        Assets1710.heldBlock(later, legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace, false);
        cubeIsHeldAsBefore(later.getAsJsonObject("display"), true);
        assertEquals(later.getAsJsonObject("display").get("head"), display.get("head"));
    }

    /** What is filled in the hand: the boxes renderBlockAsItem drew without a turn, against the elements of the model the item has today. */
    @Test
    void shapesAreHeldAsBefore() throws Exception {
        Object[][] shapes = {{10, "stairs"}, {11, "fence_inventory"}, {21, "template_fence_gate"}, {27, "dragon_egg"}, {32, "wall_inventory"}};
        for (Object[] shape : shapes) {
            var block = new legacyconnector.v1_7_10.net.minecraft.block.Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.wood) {
                @Override
                public int getRenderType() {
                    return (Integer) shape[0];
                }
            };
            JsonObject model = new JsonObject();
            Assets1710.heldBlock(model, block);
            assertEquals(true, model.has("display"), shape[1] + " keeps today's place");
            double[][] now = elements((String) shape[1]), old = org.kylebeep.legacyconnector.v1_7_10.client.ItemBlockShapes.boxes((Integer) shape[0]);
            for (boolean first : new boolean[] {true, false}) {
                int[] wrong = new int[4];
                for (int quarter = 0; quarter < 4; quarter++) {
                    PoseStack before = first ? oldFirst(0, 1) : oldThirdBlock();
                    before.mulPose(Axis.YP.rotationDegrees(90F * quarter)); // 0: the original; the others show that the comparison tells them apart
                    before.translate(-0.5F, -0.5F, -0.5F);
                    PoseStack shown = shown(first ? newFirst(0, 1, 1) : newThird(1), model.getAsJsonObject("display"), (first ? "first" : "third") + "person_righthand", false);
                    var toOld = new org.joml.Matrix4f(before.last().pose()).invert().mul(shown.last().pose());
                    for (int i = 0; i < 20 * 16 * 20; i++) {
                        Vector3f at = new Vector3f((i % 20 - 1.5F) / 16F, (i / 20 % 16 + 0.5F) / 16F, (i / 320 - 1.5F) / 16F);
                        boolean filled = within(now, at);
                        if (filled != within(old, toOld.transformPosition(at))) wrong[quarter]++;
                    }
                }
                String what = shape[1] + (first ? ", first person " : ", third person ") + java.util.Arrays.toString(wrong);
                boolean same = (Integer) shape[0] == 10 || (Integer) shape[0] == 32; // the other models differ from the old boxes by a pixel here and there
                assertEquals(true, same ? wrong[0] == 0 : wrong[0] <= Math.min(wrong[1], Math.min(wrong[2], wrong[3])), what);
                if ((Integer) shape[0] != 27) assertEquals(true, wrong[0] < wrong[1], what);
            }
        }
    }

    private static boolean within(double[][] boxes, Vector3f p) {
        for (double[] b : boxes) if (p.x > b[0] && p.y > b[1] && p.z > b[2] && p.x < b[3] && p.y < b[4] && p.z < b[5]) return true;
        return false;
    }

    private static double[][] elements(String model) throws Exception {
        try (var in = net.minecraft.world.level.block.Block.class.getResourceAsStream("/assets/minecraft/models/block/" + model + ".json")) {
            var elements = JsonParser.parseReader(new java.io.InputStreamReader(in)).getAsJsonObject().getAsJsonArray("elements");
            double[][] boxes = new double[elements.size()][6];
            for (int i = 0; i < boxes.length; i++) {
                for (int axis = 0; axis < 3; axis++) {
                    boxes[i][axis] = elements.get(i).getAsJsonObject().getAsJsonArray("from").get(axis).getAsDouble() / 16;
                    boxes[i][axis + 3] = elements.get(i).getAsJsonObject().getAsJsonArray("to").get(axis).getAsDouble() / 16;
                }
            }
            return boxes;
        }
    }

    /**
     * The slot view of stairs, walls and gates, whose boxes renderBlockAsItem drew without a turn: the top of each shape lands where RenderItem's steps
     * put it (210 about x, 45 and -90 about y). The old boxes are those of renderBlockAsItem, today's those of the game's models.
     */
    @Test
    void theSlotViewOfStairsWallsAndGates() throws Exception {
        for (int type : new int[] {10, 32, 21}) assertEquals(true, Assets1710.slotTurned(type));
        for (int type : new int[] {0, 11, 13}) assertFalse(Assets1710.slotTurned(type)); // a fence's view is right as it is
        for (Object[] shape : new Object[][] {{"stairs", 1, new double[] {0, 0, 0, 1, 1, 0.5}}, {"wall_inventory", 1, new double[] {0, 0, 0.3125, 1, 0.8125, 0.6875}},
                {"template_fence_gate", 0, new double[] {0.4375, 0.3, 0.875, 0.5625, 1, 1}}}) {
            double[] now = elements((String) shape[0])[(Integer) shape[1]];
            assertEquals(tops((double[]) shape[2], true), tops(now, false), (String) shape[0]);
        }
    }

    /** The slot's pixels of a box's four upper corners, in tenths. */
    private static java.util.TreeSet<String> tops(double[] box, boolean old) {
        var gui = Assets1710.slotDisplay().getAsJsonObject("gui");
        PoseStack p = new PoseStack();
        if (old) {
            p.scale(10F, 10F, 10F);
            p.scale(1F, 1F, -1F);
            p.mulPose(Axis.XP.rotationDegrees(210F));
            p.mulPose(Axis.YP.rotationDegrees(45F));
            p.mulPose(Axis.YP.rotationDegrees(-90F));
        } else {
            var turn = gui.getAsJsonArray("rotation");
            float size = gui.getAsJsonArray("scale").get(0).getAsFloat();
            p.scale(16F, -16F, 16F);
            p.mulPose(new org.joml.Quaternionf().rotationXYZ(turn.get(0).getAsFloat() * Mth.DEG_TO_RAD, turn.get(1).getAsFloat() * Mth.DEG_TO_RAD, 0F));
            p.scale(size, size, size);
        }
        var found = new java.util.TreeSet<String>();
        for (int i = 0; i < 4; i++) {
            var at = p.last().pose().transformPosition(new Vector3f((float) box[(i & 1) * 3] - 0.5F, (float) box[4] - 0.5F, (float) box[2 + (i >> 1) * 3] - 0.5F));
            found.add(Math.round(at.x * 10) + " " + Math.round(at.y * 10));
        }
        return found;
    }

    /** CustomHeadLayer, from the head bone on, and the model's transform. */
    private static PoseStack newHead(JsonObject display) {
        PoseStack p = new PoseStack();
        p.translate(0F, -0.25F, 0F);
        p.mulPose(Axis.YP.rotationDegrees(180F));
        p.scale(0.625F, -0.625F, -0.625F);
        return shown(p, display, "head", false);
    }

    private static PoseStack oldHeadBlock() {
        PoseStack p = new PoseStack();
        p.translate(0F, -0.25F, 0F);
        p.mulPose(Axis.YP.rotationDegrees(90F));
        p.scale(0.625F, -0.625F, -0.625F);
        return p;
    }

    /** RenderPlayer's and RenderBiped's renderEquippedItems: a block on the head faced forward, a flat one was the icon at the head's joint. */
    @Test
    void aBlockOnTheHead() {
        PoseStack before = oldHeadBlock();
        before.mulPose(Axis.YP.rotationDegrees(90F));
        assertEquals(0, cubes(before, newHead(modelOf(new legacyconnector.v1_7_10.net.minecraft.item.ItemBlock(
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace)).getAsJsonObject("display"))), 1e-3);
        assertEquals(0, cubes(oldHeadBlock(), newHead(Assets1710.builtinDisplay(true, false, false, false, false))), 1e-3, "a renderer of its own");
        JsonObject flat = new JsonObject();
        HeldDisplay1710.headIcon(flat);
        assertEquals(0, icons(oldIcon(new PoseStack()), newHead(flat), 1), 1e-3);
    }

    @Test
    void anythingElseIsNotShownOnAHead() {
        Item thing = new Thing(false, false);
        assertEquals(true, org.kylebeep.legacyconnector.v1_7_10.client.LegacyArmorLayer.notOnHeads(new LegacyItemAdapter(thing, 0, new net.minecraft.world.item.Item.Properties())));
        assertFalse(org.kylebeep.legacyconnector.v1_7_10.client.LegacyArmorLayer.notOnHeads(net.minecraft.world.item.Items.DIAMOND));
        assertFalse(org.kylebeep.legacyconnector.v1_7_10.client.LegacyArmorLayer.notOnHeads(new LegacyItemAdapter(new legacyconnector.v1_7_10.net.minecraft.item.ItemBlock(
                legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace), 0, new net.minecraft.world.item.Item.Properties())));
    }

    /** An item renderer that draws the dropped item alone: the hands and the head show the block, as ItemRenderer.renderItem did. */
    @Test
    void aBlockWhoseItemRendererDeclinesTheHand() {
        Item block = new legacyconnector.v1_7_10.net.minecraft.item.ItemBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.furnace);
        Item tool = new Thing(false, false);
        for (Item item : new Item[] {block, tool}) legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.registerItemRenderer(item, dropped);
        // the file is written for a renderer that draws; its answer comes with the first draw (LateHeldDisplay1710Test)
        assertEquals(new Assets1710.BuiltinLook(true, true, false, false).display(true, true), modelOf(block).get("display"));
        assertEquals(new Assets1710.BuiltinLook(false, false, false, false).display(true, true), modelOf(tool).get("display"));
        JsonObject display = new Assets1710.BuiltinLook(true, true, false, false).display(false, false);
        cubeIsHeldAsBefore(display, false); // renderBlockAsItem makes the quarter turn
        assertEquals(0, cubes(oldHeadBlock(), newHead(display)), 1e-3);
        iconIsHeldAsBefore(new Assets1710.BuiltinLook(false, false, false, false).display(false, false), false, false);
    }

    private static final legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer dropped = new legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer() {
        @Override
        public boolean handleRenderType(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, ItemRenderType type) {
            return type == ItemRenderType.ENTITY;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, ItemRendererHelper helper) {
            return false;
        }

        @Override public void renderItem(ItemRenderType type, legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack, Object... data) {}
    };

    /** A mod's block renderer makes renderBlockAsItem's quarter turn itself. */
    @Test
    void aBlockWithARendererOfItsOwn() {
        cubeIsHeldAsBefore(Assets1710.builtinDisplay(true, false, false, false, false), false);
    }
}
