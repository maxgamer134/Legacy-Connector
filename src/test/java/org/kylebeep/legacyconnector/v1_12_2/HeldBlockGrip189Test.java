package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.lang.reflect.Field;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;
import org.kylebeep.legacyconnector.v1_8_9.bridge.HeldBlockGrip189;

/**
 * A 1.8 block drawn by its tile entity renderer lies in the hand where 1.8 held it: every corner, from the arm on, against the steps of Minecraft 1.8.9's
 * LayerHeldItem, ItemRenderer.renderItem and RenderItem.renderItem.
 */
public class HeldBlockGrip189Test {
    @BeforeAll
    public static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
    }

    private static float rad(double degrees) {
        return (float) Math.toRadians(degrees);
    }

    /** 1.8.9 from the arm on; the model's transform turns by y, x, z. */
    private static Matrix4f old(float[] r, float[] t, float s, boolean entity) {
        Matrix4f m = new Matrix4f().translate(-0.0625F, 0.4375F, 0.0625F)
                .translate(0, 0.1875F, -0.3125F).rotateX(rad(20)).rotateY(rad(45)).scale(-0.375F, -0.375F, 0.375F)
                .scale(2)
                .translate(t[0] / 16, t[1] / 16, t[2] / 16).rotateY(rad(r[1])).rotateX(rad(r[0])).rotateZ(rad(r[2])).scale(s)
                .scale(0.5F);
        if (entity) m.rotateY(rad(180));
        return m.translate(-0.5F, -0.5F, -0.5F);
    }

    /** 1.21.1 from the arm on: ItemInHandLayer, what is put in, the model's converted transform (turns by x, y, z). */
    private static Matrix4f now(Matrix4f grip, String model) {
        JsonObject json = JsonParser.parseString(model).getAsJsonObject();
        assertTrue(Assets1122.convertDisplay18(json, true, p -> null));
        JsonObject d = json.getAsJsonObject("display").getAsJsonObject("thirdperson_righthand");
        float[] r = floats(d, "rotation"), t = floats(d, "translation"), s = floats(d, "scale");
        return new Matrix4f().rotateX(rad(-90)).rotateY(rad(180)).translate(0.0625F, 0.125F, -0.625F).mul(grip)
                .translate(t[0] / 16, t[1] / 16, t[2] / 16).rotateXYZ(rad(r[0]), rad(r[1]), rad(r[2])).scale(s[0], s[1], s[2]).translate(-0.5F, -0.5F, -0.5F);
    }

    private static float[] floats(JsonObject o, String key) {
        var a = o.getAsJsonArray(key);
        return new float[] {a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
    }

    private static void same(Matrix4f want, Matrix4f got) {
        for (int i = 0; i < 8; i++) {
            Vector3f corner = new Vector3f(i & 1, i >> 1 & 1, i >> 2);
            Vector3f w = want.transformPosition(new Vector3f(corner)), g = got.transformPosition(new Vector3f(corner));
            assertTrue(w.distance(g) < 2.0E-3F, corner + " belongs at " + w + ", was at " + g);
        }
    }

    @Test
    void everyCornerLiesWhere18HeldIt() {
        Matrix4f grip = HeldBlockGrip189.grip(false);
        same(old(new float[3], new float[3], 1, true), now(grip, "{\"parent\":\"builtin/entity\"}"));
        same(old(new float[3], new float[3], 1, false), now(grip, "{\"parent\":\"block/cube_all\"}"));
        same(old(new float[] {10, -45, 170}, new float[] {0, 1.5F, -2.75F}, 1.7F, false),
                now(grip, "{\"elements\":[],\"display\":{\"thirdperson\":{\"rotation\":[10,-45,170],\"translation\":[0,1.5,-2.75],\"scale\":[1.7,1.7,1.7]}}}"));
    }

    @Test
    void theLeftHandIsTheMirrorImage() {
        Vector3f right = HeldBlockGrip189.grip(false).transformPosition(new Vector3f(0.1F, 0.2F, 0.3F));
        Vector3f left = HeldBlockGrip189.grip(true).transformPosition(new Vector3f(-0.1F, 0.2F, 0.3F));
        assertEquals(0, new Vector3f(-right.x, right.y, right.z).distance(left), 1.0E-5F);
    }

    private static class Machine extends Block {
        private final EnumBlockRenderType type;

        Machine(EnumBlockRenderType type) {
            super(Material.ROCK);
            this.type = type;
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) {
            return type;
        }
    }

    private static ItemStack stack(String name, EnumBlockRenderType type) {
        Block block = new Machine(type);
        block.setRegistryName(name);
        Item item = new ItemBlock(block);
        item.setRegistryName(name);
        return new ItemStack(new Legacy1122Item(item, 0, new net.minecraft.world.item.Item.Properties()));
    }

    private static LegacyModRecord mod(String id, String source) {
        var meta = new JsonObject();
        meta.addProperty("modernId", id);
        meta.addProperty("name", id);
        meta.addProperty("version", "1");
        if (source != null) meta.addProperty("sourceVersion", source);
        return new LegacyModRecord("1.12.2", id, "example.Main", null, null, meta);
    }

    /** The mob layer's GL calls end where the matrix does, and leave the normals at length one. */
    private static void theLayersStepsPutItAtTheSamePlace() {
        ItemStack held = stack("oldgrip:held", EnumBlockRenderType.ENTITYBLOCK_ANIMATED);
        for (HumanoidArm arm : HumanoidArm.values()) {
            float side = arm == HumanoidArm.LEFT ? -1 : 1;
            var pose = new com.mojang.blaze3d.vertex.PoseStack();
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.beginWorld(pose, type -> null, 0, 0);
            try {
                HeldBlockGrip189.inArm(held, arm);
            } finally {
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.end();
            }
            Matrix4f place = new Matrix4f().rotateX(rad(-90)).rotateY(rad(180)).translate(side / 16, 0.125F, -0.625F);
            same(new Matrix4f(place).mul(HeldBlockGrip189.of(held, arm)), new Matrix4f(pose.last().pose()).mul(place));
            assertEquals(1, pose.last().normal().transform(new Vector3f(0, 1, 0)).length(), 1.0E-4F);
        }
    }

    public interface Held {
        void run(ItemStack stack) throws Exception;
    }

    /** Runs {@code test} with such a block's item of a 1.8 mod; this class's boot() comes first. */
    public static void withOldBlock(Held test) throws Exception {
        withMods(() -> test.run(stack("oldgrip:drawn", EnumBlockRenderType.ENTITYBLOCK_ANIMATED)));
    }

    @SuppressWarnings("unchecked")
    private static void withMods(org.junit.jupiter.api.function.Executable test) throws Exception {
        Field list = LegacyMods.class.getDeclaredField("MODS");
        list.setAccessible(true);
        List<LegacyModRecord> mods = (List<LegacyModRecord>) list.get(null);
        List<LegacyModRecord> before = List.copyOf(mods);
        var items = OpenItemRegistry.open();
        try {
            mods.clear();
            mods.add(mod("oldgrip", "1.8.9"));
            mods.add(mod("newgrip", null));
            test.execute();
        } catch (Exception | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new AssertionError(e);
        } finally {
            items.restore();
            mods.clear();
            mods.addAll(before);
        }
    }

    @Test
    void onlyA18ModsBlockOfThatKindIsGripped() throws Exception {
        withMods(() -> {
            assertNotNull(HeldBlockGrip189.of(stack("oldgrip:machine", EnumBlockRenderType.ENTITYBLOCK_ANIMATED), HumanoidArm.RIGHT));
            theLayersStepsPutItAtTheSamePlace();
            assertNull(HeldBlockGrip189.of(stack("oldgrip:stone", EnumBlockRenderType.MODEL), HumanoidArm.RIGHT));
            Block broken = new Machine(null) {
                @Override
                public EnumBlockRenderType getRenderType(IBlockState state) {
                    if (getRegistryName() != null) throw new IllegalStateException("asks for a world");
                    return super.getRenderType(state);
                }
            };
            broken.setRegistryName("oldgrip:broken");
            Item brokenItem = new ItemBlock(broken);
            brokenItem.setRegistryName("oldgrip:broken");
            assertNull(HeldBlockGrip189.of(new ItemStack(new Legacy1122Item(brokenItem, 0, new net.minecraft.world.item.Item.Properties())), HumanoidArm.RIGHT));
            assertNull(HeldBlockGrip189.of(stack("newgrip:machine", EnumBlockRenderType.ENTITYBLOCK_ANIMATED), HumanoidArm.RIGHT));
            assertNull(HeldBlockGrip189.of(new ItemStack(net.minecraft.world.item.Items.CHEST), HumanoidArm.RIGHT));
        });
    }
}
