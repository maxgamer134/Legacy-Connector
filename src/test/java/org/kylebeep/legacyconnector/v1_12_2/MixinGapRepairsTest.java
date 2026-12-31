package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.crafting.CraftingHelper;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.util.MergedHandlers;
import org.kylebeep.legacyconnector.v1_12_2.adapter.HarvestSpeed;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

class MixinGapRepairsTest {
    public static final class Saved extends TileEntity {
    }

    static final class Plain {
        void canHarvestBlock() {}
    }

    /** A class as Mixin leaves it: {@code @MixinMerged} cannot be written in source. */
    private static Class<?> merged() {
        var w = new org.objectweb.asm.ClassWriter(0);
        w.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC, "org/kylebeep/legacyconnector/v1_12_2/Merged", null, "java/lang/Object", null);
        var m = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PRIVATE, "handler$a$canHarvestBlock", "()V", null, null);
        m.visitAnnotation(org.objectweb.asm.Type.getDescriptor(MixinMerged.class), true).visitEnd();
        m.visitCode();
        m.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        m.visitMaxs(0, 1);
        m.visitEnd();
        byte[] bytes = w.toByteArray();
        return new ClassLoader(MixinGapRepairsTest.class.getClassLoader()) {
            Class<?> define() {
                return defineClass("org.kylebeep.legacyconnector.v1_12_2.Merged", bytes, 0, bytes.length);
            }
        }.define();
    }

    @Test
    void forgesFactoriesAreRegisteredAndStillAnswer() {
        CraftingHelper.init();
        CraftingHelper.init();
        var json = new com.google.gson.JsonObject();
        json.addProperty("type", "forge:false");
        assertFalse(CraftingHelper.getCondition(json, null).getAsBoolean());
        var not = new com.google.gson.JsonObject();
        not.addProperty("type", "forge:not");
        not.add("value", json);
        assertTrue(CraftingHelper.getCondition(not, null).getAsBoolean());
    }

    @Test
    void theRecipeFilesAreReadOnce() throws Exception {
        var read = CraftingHelper.class.getDeclaredField("mcc$recipeFilesRead");
        read.setAccessible(true);
        read.set(null, false);
        var loader = legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader.instance();
        var before = loader.activeModContainer();
        var data = new com.google.gson.JsonObject();
        for (String key : new String[] {"modernId", "name", "version"}) data.addProperty(key, "recipesonce");
        var mod = new LegacyModContainer1122(new org.kylebeep.legacyconnector.core.LegacyModRecord("1.12.2", "recipesonce", "x.Y", null, null, data));
        try {
            loader.setActiveModContainer(mod);
            CraftingHelper.loadRecipes(false);
            assertTrue(read.getBoolean(null));
            org.junit.jupiter.api.Assertions.assertNull(loader.activeModContainer(), "the files are read for no mod in particular");
            loader.setActiveModContainer(mod);
            CraftingHelper.loadRecipes(true);
            org.junit.jupiter.api.Assertions.assertSame(mod, loader.activeModContainer(), "the second call does nothing");
        } finally {
            loader.setActiveModContainer(before);
        }
    }

    @Test
    void aTileEntityIsSavedUnderItsIdAndMadeFromIt() {
        TileEntity.register("test:saved", Saved.class);
        assertEquals(new ResourceLocation("test:saved"), TileEntity.REGISTRY.getNameForObject(Saved.class));
        NBTTagCompound tag = new Saved().writeToNBT(new NBTTagCompound());
        assertEquals("test:saved", tag.getString("id"));
        assertNotNull(TileEntity.create(null, tag));
    }

    @Test
    void theIdLookupSitsWhereMixinsRedirectIt() throws Exception {
        assertNotNull(TileEntity.class.getDeclaredMethod("writeInternal", NBTTagCompound.class));
    }

    /** A block model at the root of models/, as a mod's own variant type let 1.12 name it. */
    @Test
    void aModelOnlyAtTheModelsRootIsFound(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        for (String file : new String[] {"assets/rootmodels/models/glass.json", "assets/rootmodels/models/both.json", "assets/rootmodels/models/block/both.json",
                "assets/rootmodels/models/item/glass.json"}) {
            java.nio.file.Path p = dir.resolve(file);
            java.nio.file.Files.createDirectories(p.getParent());
            java.nio.file.Files.writeString(p, "{\"parent\":\"minecraft:block/cube_all\"}");
        }
        var thread = Thread.currentThread();
        var before = thread.getContextClassLoader();
        try (var loader = new java.net.URLClassLoader(new java.net.URL[] {dir.toUri().toURL()}, before)) {
            thread.setContextClassLoader(loader);
            assertEquals("rootmodels:glass", convertedModel("rootmodels:glass", "mod:root_model"));
            assertEquals("rootmodels:block/both", convertedModel("rootmodels:both", "mod:root_model"));
            // the game's own variants mean block/ whatever lies at the root
            org.junit.jupiter.api.Assertions.assertNotEquals("rootmodels:glass", convertedModel("rootmodels:glass", null));
        } finally {
            thread.setContextClassLoader(before);
        }
    }

    private static String convertedModel(String named, String type) throws Exception {
        var convert = Assets1122.class.getDeclaredMethod("plainModels", com.google.gson.JsonObject.class, net.minecraft.resources.ResourceLocation.class,
                String.class, java.util.Map.class);
        convert.setAccessible(true);
        var variant = new com.google.gson.JsonObject();
        variant.addProperty("model", named);
        if (type != null) variant.addProperty("type", type);
        var out = (com.google.gson.JsonObject) convert.invoke(null, variant,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("rootmodels", "glass"), "normal", new java.util.HashMap<>());
        return out == null ? null : out.get("model").getAsString();
    }

    @Test
    void onlyAMergedHandlerChangesWhoIsAsked() {
        assertFalse(MergedHandlers.in(Plain.class));
        assertTrue(MergedHandlers.in(merged()));
    }

    @Test
    void theBreakingSpeedFollowsTheOtherAnswer() {
        assertEquals(0.3F, HarvestSpeed.of(0.3F, true, true));
        assertEquals(1.0F, HarvestSpeed.of(0.3F, true, false), 1.0E-6F);
        assertEquals(0.3F, HarvestSpeed.of(1.0F, false, true), 1.0E-6F);
    }

    @Test
    void theContainerScreenCanAskTheSlotHover() throws Exception {
        assertNotNull(legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiContainer.class.getDeclaredMethod("mcc$overSlot",
                legacyconnector.v1_12_2.net.minecraft.inventory.Slot.class, int.class, int.class));
    }

    @Test
    void theModernScreenStillHasTheTestTheSlotHoverMixinTargets() throws Exception {
        assertNotNull(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredMethod("isHovering",
                net.minecraft.world.inventory.Slot.class, double.class, double.class));
    }
}
