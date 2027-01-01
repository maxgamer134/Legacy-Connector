package org.kylebeep.legacyconnector.compat.forestry.machines;

import legacyconnector.v1_7_10.cpw.mods.fml.client.registry.ClientRegistry;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer;
import legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** Forestry 4's models of an engine ({@code RenderEngine}) and of a machine with two tanks ({@code RenderMachine}), with Forestry CE's pictures. */
final class MachineLooks {
    private static final float PIXEL = 0.0625F;
    private static final float QUARTER = (float) Math.PI / 2;

    private MachineLooks() {}

    /** The list of items beside a window keeps clear of the owner's tab. */
    static void windows() {
        legacyconnector.v1_7_10.codechicken.nei.api.API.registerNEIGuiHandler(new legacyconnector.v1_7_10.codechicken.nei.api.INEIGuiHandler() {
            @Override
            public boolean hideItemPanelSlot(legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer gui, int x, int y, int w, int h) {
                return gui instanceof MachineScreen screen && screen.overTab(x, y, w, h);
            }
        });
    }

    static void register(Item engine, Item generator) {
        Engine engines = new Engine();
        Generator generators = new Generator();
        ClientRegistry.bindTileEntitySpecialRenderer(ElectricalEngineTile.class, engines);
        ClientRegistry.bindTileEntitySpecialRenderer(GeneratorTile.class, generators);
        MinecraftForgeClient.registerItemRenderer(engine, new InHand(engines));
        MinecraftForgeClient.registerItemRenderer(generator, new InHand(generators));
    }

    private abstract static class Look extends TileEntitySpecialRenderer {
        final ModelBase model = new ModelBase() {};

        ModelRenderer box(float x, float y, float z, int w, int h, int d) {
            ModelRenderer part = new ModelRenderer(model, 0, 0);
            part.addBox(x, y, z, w, h, d);
            part.rotationPointX = part.rotationPointY = part.rotationPointZ = 8;
            return part;
        }

        void draw(ResourceLocation picture, ModelRenderer... parts) {
            bindTexture(picture);
            for (ModelRenderer part : parts) part.render(PIXEL);
        }

        /** As the item shows it. */
        abstract void alone();
    }

    private static ResourceLocation picture(String name) {
        return new ResourceLocation("forestry:textures/block/" + name + ".png");
    }

    private static void turn(float x, float y, float z, ModelRenderer... parts) {
        for (ModelRenderer part : parts) {
            part.rotateAngleX = x;
            part.rotateAngleY = y;
            part.rotateAngleZ = z;
        }
    }

    private static final class Engine extends Look {
        private static final ResourceLocation BASE = picture("engine_tin_base"), PISTON = picture("engine_tin_piston"), EXTENSION = picture("engine_tin_extension");
        private static final ResourceLocation[] TRUNK = {picture("engine_trunk_low"), picture("engine_trunk_medium"), picture("engine_trunk_high"),
                picture("engine_trunk_higher"), picture("engine_trunk_highest")};

        private final ModelRenderer boiler = box(-8, -8, -8, 16, 6, 16), trunk = box(-4, -4, -4, 8, 12, 8), piston = box(-6, -2, -6, 12, 4, 12),
                extension = box(-5, -3, -5, 10, 2, 10);

        @Override
        public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
            ElectricalEngineTile engine = (ElectricalEngineTile) tile;
            float progress = engine.core.progress;
            if (engine.core.stage != 0) progress += engine.core.speed * partialTicks;
            render(engine.core.temperature(), progress > 1 ? 1 : progress, engine.getOrientation(), x, y, z);
        }

        @Override
        void alone() {
            render(EngineCore.Temperature.COOL, 0.25F, ForgeDirection.UP, 0, 0, 0);
        }

        private void render(EngineCore.Temperature heat, float progress, ForgeDirection to, double x, double y, double z) {
            GL11.glPushMatrix();
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glColor3f(1, 1, 1);
            GL11.glTranslated(x, y, z);
            float step = (progress > 0.5F ? 1 - (progress - 0.5F) * 2 : progress * 2) * 5.99F;
            float moved = step / 16;
            float turnX = to == ForgeDirection.SOUTH ? QUARTER : to == ForgeDirection.NORTH ? -QUARTER : 0;
            float turnZ = to == ForgeDirection.EAST ? -QUARTER : to == ForgeDirection.WEST ? QUARTER : to == ForgeDirection.DOWN ? 2 * QUARTER : 0;
            turn(turnX, 0, turnZ, boiler, trunk, piston, extension);
            draw(BASE, boiler);
            GL11.glPushMatrix();
            GL11.glTranslatef(to.offsetX * moved, to.offsetY * moved, to.offsetZ * moved);
            draw(PISTON, piston);
            GL11.glPopMatrix();
            draw(TRUNK[switch (heat) {
                case COOL -> 0;
                case WARMED_UP -> 1;
                case OPERATING_TEMPERATURE -> 2;
                case RUNNING_HOT -> 3;
                default -> 4;
            }], trunk);
            if (step > 0) {
                GL11.glPushMatrix();
                for (int i = 0; i <= step + 2; i += 2) {
                    draw(EXTENSION, extension);
                    GL11.glTranslatef(to.offsetX * 0.125F, to.offsetY * 0.125F, to.offsetZ * 0.125F);
                }
                GL11.glPopMatrix();
            }
            GL11.glPopMatrix();
        }
    }

    private static final class Generator extends Look {
        private static final ResourceLocation BASE = picture("generator_base"), RESOURCE = picture("generator_tank_resource_empty"),
                PRODUCT = picture("generator_tank_product_empty");
        private static final ResourceLocation[] LEVEL = {null, picture("machine_tank_low"), picture("machine_tank_medium"), picture("machine_tank_high"),
                picture("machine_tank_maximum")};

        private final ModelRenderer front = box(-8, -8, -8, 16, 4, 16), back = box(-8, 4, -8, 16, 4, 16), resource = box(-6, -8, -6, 12, 16, 6),
                product = box(-6, -8, 0, 12, 16, 6);

        @Override
        public void renderTileEntityAt(TileEntity tile, double x, double y, double z, float partialTicks) {
            GeneratorTile generator = (GeneratorTile) tile;
            FluidStack fluid = generator.tank.getFluid();
            render(fluid, fluid == null ? 0 : generator.level(), generator.getOrientation(), x, y, z);
        }

        @Override
        void alone() {
            render(null, 0, ForgeDirection.SOUTH, 0, 0, 0);
        }

        private void render(FluidStack fluid, int level, ForgeDirection to, double x, double y, double z) {
            GL11.glPushMatrix();
            GL11.glColor3f(1, 1, 1);
            GL11.glTranslated(x, y, z);
            switch (to) {
                case EAST -> turn(0, 2 * QUARTER, -QUARTER, front, back, resource, product);
                case WEST -> turn(0, 0, QUARTER, front, back, resource, product);
                case DOWN -> turn(0, 0, 2 * QUARTER, front, back, resource, product);
                case SOUTH -> turn(QUARTER, 0, QUARTER, front, back, resource, product);
                case NORTH -> turn(-QUARTER, 0, QUARTER, front, back, resource, product);
                default -> turn(0, 0, 0, front, back, resource, product);
            }
            draw(BASE, front, back);
            draw(RESOURCE, resource);
            if (level > 0) {
                int color = fluid.getFluid().getColor(fluid);
                GL11.glColor3f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F);
                draw(LEVEL[level], resource);
                GL11.glColor3f(1, 1, 1);
            }
            draw(PRODUCT, product);
            GL11.glPopMatrix();
        }
    }

    private record InHand(Look look) implements IItemRenderer {
        @Override
        public boolean handleRenderType(ItemStack item, ItemRenderType type) {
            return type == ItemRenderType.ENTITY || type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON || type == ItemRenderType.INVENTORY;
        }

        @Override
        public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
            return true;
        }

        @Override
        public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
            GL11.glPushMatrix();
            // the held item's cube begins at its corner, the others' are around the middle
            if (type == ItemRenderType.ENTITY || type == ItemRenderType.INVENTORY) GL11.glTranslatef(-0.5F, -0.5F, -0.5F);
            look.alone();
            GL11.glPopMatrix();
        }
    }
}
