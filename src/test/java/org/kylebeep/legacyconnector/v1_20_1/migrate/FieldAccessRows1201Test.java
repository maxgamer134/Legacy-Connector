package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.ForwardStage;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165;

/**
 * A 1.16 field 1.21.1 no longer has, looked up by name, answers as a direct read of it does: through the helper of its access row (survey r29's
 * reflection audit: Quark's {@code PotionBrewing.POTION_MIXES} in a class initializer, Sophisticated Backpacks' {@code SpawnEggItem.color1}).
 */
class FieldAccessRows1201Test {
    /**
     * A game class as the tests' stand-in: no game class can be built in this JVM without FML's mod list (Bootstrap). Its fields are gone, as
     * 1.16's SpawnEggItem.color1 is; the rows the test adds point at its helpers, as an access row of a stage table does.
     */
    public static final class Egg {
        int background = 0x112233;
        String name = "pig";
    }

    public static int eggBackground(Egg egg) {
        return egg.background;
    }

    public static void setEggBackground(Egg egg, int value) {
        egg.background = value;
    }

    public static String eggName(Egg egg) {
        return egg.name;
    }

    private static final String OWNER = Egg.class.getName().replace('.', '/');

    @org.junit.jupiter.api.BeforeAll
    static void rows() {
        String helpers = FieldAccessRows1201Test.class.getName();
        // a field with a getter and a setter row ($get$color1, $set$color1) and a final one with a getter only
        FieldAccessRows1201.rows().put(OWNER + ".color1", first(new FieldAccessRows1201.Row(OWNER, helpers, "eggBackground", null, helpers, "setEggBackground", null)));
        FieldAccessRows1201.rows().put(OWNER + ".nameId", first(new FieldAccessRows1201.Row(OWNER, helpers, "eggName", null, null, null, null)));
    }

    /** A row of the first stage only (a 1.16 field). */
    private static FieldAccessRows1201.Row[] first(FieldAccessRows1201.Row row) {
        FieldAccessRows1201.Row[] staged = new FieldAccessRows1201.Row[FieldAccessRows1201.STAGES.size()];
        staged[0] = row;
        return staged;
    }

    /** An instance field by name, each way a 1.16 mod reads one: findField + getInt / get (rewritten to Early1201), and getPrivateValue. */
    @Test
    void instanceFieldByName() throws Exception {
        Egg egg = new Egg();
        var color1 = Round7Compat.findField(Egg.class, "color1");
        assertSame(ReflectedFields1165.class, color1.getDeclaringClass());
        assertEquals(0x112233, legacyconnector.v1_20_1.Early1201.fieldGetInt(color1, egg));
        assertEquals(0x112233, ReflectiveFields1201.getPrivateValue(Egg.class, egg, "color1"));
        // the setter row: a write by name reaches it, each way
        legacyconnector.v1_20_1.Early1201.fieldSetInt(color1, egg, 5);
        assertEquals(5, egg.background);
        Round7Compat.setPrivateValue(Egg.class, egg, 6, "color1");
        assertEquals(6, egg.background);
        // the stage D setPrivateValue row's helper (the one translated mods call) too
        StairBases1201.setPrivateValue(Egg.class, egg, 7, "color1");
        assertEquals(7, egg.background);
        Round7Compat.setPrivateValue(Egg.class, egg, 6, "color1");
        // two lookups of two fields: each copy stands for its own
        var name = Round7Compat.findField(Egg.class, "nameId");
        assertEquals(6, legacyconnector.v1_20_1.Early1201.fieldGet(color1, egg));
        assertEquals("pig", legacyconnector.v1_20_1.Early1201.fieldGet(name, egg));
        var handle = ReflectedFields1165.unreflectGetter(java.lang.invoke.MethodHandles.lookup(), name);
        try {
            assertEquals("pig", handle.invoke(egg));
        } catch (Throwable t) {
            throw new AssertionError(t);
        }
    }

    /** A final field (a getter row only, static or instance): a write by name changes nothing, the read still answers. */
    @Test
    void finalFieldIgnoresWrites() throws Exception {
        var mixes = Round7Compat.findField(net.minecraft.world.item.alchemy.PotionBrewing.class, "POTION_MIXES");
        legacyconnector.v1_20_1.Early1201.fieldSet(mixes, null, List.of());
        Round7Compat.setPrivateValue(net.minecraft.world.item.alchemy.PotionBrewing.class, null, List.of(), "POTION_MIXES");
        assertSame(LegacyBrewing.potionMixes(), ReflectedFields1165.get(mixes, null));
        Egg egg = new Egg();
        Round7Compat.setPrivateValue(Egg.class, egg, "cow", "nameId");
        legacyconnector.v1_20_1.Early1201.fieldSet(Round7Compat.findField(Egg.class, "nameId"), egg, "cow");
        assertEquals("pig", ReflectiveFields1201.getPrivateValue(Egg.class, egg, "nameId"));
    }

    /** Fields whose job 1.21.1 does itself (RemovedFields1201): Blue Skies' forceChunkAddition write, Abnormals Core's recentlyRegistered list. */
    /** 1.20.1's {@code DisconnectedScreen.reason}, looked up by reflection (a reconnect helper's class initializer): the screen's details' reason. */
    @Test
    void disconnectedScreenReasonByName() throws Exception {
        var field = legacyconnector.v1_20_1.Early1201.classGetDeclaredField(net.minecraft.client.gui.screens.DisconnectedScreen.class, "reason");
        assertSame(ReflectedFields1165.class, field.getDeclaringClass());
        var reason = net.minecraft.network.chat.Component.literal("kicked");
        var screen = new net.minecraft.client.gui.screens.DisconnectedScreen(null, net.minecraft.network.chat.Component.literal("title"), reason);
        assertSame(reason, legacyconnector.v1_20_1.Early1201.fieldGet(field, screen));
    }

    @Test
    void removedFieldsAnswerNeutrally() {
        var force = FieldAccessRows1201.find(net.minecraft.world.entity.Entity.class, "forceChunkAddition");
        assertNotNull(force);
        assertTrue(force.instance());
        force.set(null, true);
        assertEquals(false, force.get(null));
        var recent = FieldAccessRows1201.find(net.minecraft.server.packs.resources.ReloadableResourceManager.class, "recentlyRegistered");
        assertNotNull(recent);
        @SuppressWarnings("unchecked")
        List<Object> list = (List<Object>) recent.get(null);
        list.add(new Object());
        assertEquals(List.of(), recent.get(null), "additions change nothing");
    }

    /**
     * ItemPredicate's old fields (Mekanism rebuilds loot predicates from them by name): a 1.16 caller gets 1.16's types, a 1.20.1 caller 1.20.1's
     * where they differ ({@code tag}: an ITag then, a TagKey later); the shared ones from the 1.20.1 rows. The record itself cannot be built here.
     */
    @Test
    void itemPredicateFieldsByCallerVersion() {
        Class<?> predicate = net.minecraft.advancements.critereon.ItemPredicate.class;
        assertEquals("itemPredicateTag", info(FieldAccessRows1201.find(predicate, "tag", 0).getter()).getName());
        assertEquals(org.kylebeep.legacyconnector.v1_16_5.migrate.BlockItem1165.class, info(FieldAccessRows1201.find(predicate, "tag", 0).getter()).getDeclaringClass());
        assertEquals(PredicateCompat.class, info(FieldAccessRows1201.find(predicate, "tag", FieldAccessRows1201.stageOf("1.20.1")).getter()).getDeclaringClass());
        assertNotNull(FieldAccessRows1201.find(predicate, "item", 0));
        for (String name : List.of("durability", "enchantments", "storedEnchantments", "potion", "nbt")) {
            var accessor = FieldAccessRows1201.find(predicate, name, 0);
            assertNotNull(accessor, name);
            assertTrue(accessor.instance(), name);
            assertEquals(PredicateCompat.class, info(accessor.getter()).getDeclaringClass(), name);
        }
        assertEquals("1.16.5", FieldAccessRows1201.STAGES.get(FieldAccessRows1201.stageOf("1.16.5"))[0]);
        assertEquals("1.20.1", FieldAccessRows1201.STAGES.get(FieldAccessRows1201.stageOf("1.20.1"))[0]); // not the Fabric stage in front of it
        assertEquals(0, FieldAccessRows1201.stageOf(""));
    }

    /** A name no row answers fails as before: NeoForge's UnableToFindFieldException, from every by-name route. */
    @Test
    void fieldWithoutARowStillFails() {
        assertThrows(net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindFieldException.class,
                () -> Round7Compat.findField(Egg.class, "noSuchField"));
        assertThrows(net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindFieldException.class,
                () -> ReflectiveFields1201.getPrivateValue(Egg.class, new Egg(), "noSuchField"));
        assertThrows(net.neoforged.fml.util.ObfuscationReflectionHelper.UnableToFindFieldException.class,
                () -> Round7Compat.setPrivateValue(Egg.class, new Egg(), 1, "noSuchField"));
        assertNull(ReflectedFields1165.standIn(Egg.class, "noSuchField"));
        // a real field is found as itself, never through a row
        assertEquals("background", Round7Compat.findField(Egg.class, "background").getName());
    }

    @Test
    void stagesAreTheLoadersForwardStages() {
        assertEquals(ForwardStage.ALL.stream().map(s -> s.dir() + "|" + s.helperPackage().replace('/', '.')).toList(),
                FieldAccessRows1201.STAGES.stream().map(s -> s[0] + "|" + s[1]).toList());
    }

    @Test
    void everyAccessRowNamesAnExistingHelper() {
        int checked = 0;
        List<String> missing = new java.util.ArrayList<>();
        for (var e : FieldAccessRows1201.rows().entrySet()) {
            for (var row : e.getValue()) {
                if (row == null || row.owner().equals(OWNER)) continue;
                if (row.getter() != null) {
                    if (FieldAccessRows1201.helper(row.owner(), row.getterClass(), row.getter(), row.getterDesc(), 0) == null)
                        missing.add("get " + e.getKey() + " -> " + row.getterClass() + "." + row.getter() + " " + row.getterDesc());
                    checked++;
                }
                if (row.setter() != null && FieldAccessRows1201.helper(row.owner(), row.setterClass(), row.setter(), row.setterDesc(), 1) == null)
                    missing.add("set " + e.getKey() + " -> " + row.setterClass() + "." + row.setter() + " " + row.setterDesc());
            }
        }
        assertEquals(List.of(), missing);
        assertTrue(checked > 10, "rows read: " + checked);
    }

    @Test
    void staticFieldReadsAsItsHelper() throws Throwable {
        Class<?> brewing = net.minecraft.world.item.alchemy.PotionBrewing.class;
        var field = Round7Compat.findField(brewing, "POTION_MIXES");
        assertSame(ReflectedFields1165.class, field.getDeclaringClass());
        assertSame(LegacyBrewing.potionMixes(), ReflectedFields1165.get(field, null));
        // Quark: lookup().unreflectGetter(field).asType(()List)
        var handle = ReflectedFields1165.unreflectGetter(java.lang.invoke.MethodHandles.lookup(), field)
                .asType(java.lang.invoke.MethodType.methodType(List.class));
        assertSame(LegacyBrewing.potionMixes(), (List<?>) handle.invokeExact());
    }

    @Test
    void instanceFieldTakesItsObject() {
        var accessor = FieldAccessRows1201.find(net.minecraft.world.item.SpawnEggItem.class, "color1");
        assertNotNull(accessor);
        assertTrue(accessor.instance());
        var trident = FieldAccessRows1201.find(net.minecraft.world.entity.projectile.ThrownTrident.class, "tridentItem");
        assertNotNull(trident);
        assertTrue(trident.instance());
        // a mod sets the stack of a trident it built (setPrivateValue): the write goes to AbstractArrow's pickup stack
        assertNotNull(trident.setter());
    }

    @Test
    void craftingContainerMenuAndItemsByName() {
        for (var cls : new Class<?>[] {net.minecraft.world.inventory.CraftingContainer.class, net.minecraft.world.inventory.TransientCraftingContainer.class}) {
            assertNotNull(FieldAccessRows1201.find(cls, "menu", 0), cls.getName());
            assertNotNull(ReflectedFields1165.standIn(cls, "menu"), cls.getName());
        }
    }

    @Test
    void onlyFieldsWithARow() {
        assertNull(FieldAccessRows1201.find(net.minecraft.world.item.SpawnEggItem.class, "noSuchField"));
        assertNull(ReflectedFields1165.standIn(Object.class, "color1"));
        assertFalse(FieldAccessRows1201.find(net.minecraft.world.item.alchemy.PotionBrewing.class, "POTION_MIXES").instance());
    }

    /**
     * A field 1.21.1 kept by name with another type (#659: a mod cast {@code ItemOverrides.overrides} and {@code ModelPart.cubes} to 1.16's lists): the row
     * of the mod's stage or a later one answers, an older stage's does not, and a field whose value still fits stays the real one.
     */
    @Test
    void aRetypedFieldIsAnsweredInTheOldType() throws Exception {
        int stage1165 = FieldAccessRows1201.stageOf("1.16.5"), stage1201 = FieldAccessRows1201.stageOf("1.20.1");
        var overrides = net.minecraft.client.renderer.block.model.ItemOverrides.class.getDeclaredField("overrides");
        var cubes = net.minecraft.client.model.geom.ModelPart.class.getDeclaredField("cubes");
        var children = net.minecraft.client.model.geom.ModelPart.class.getDeclaredField("children");
        assertEquals("overrides", info(FieldAccessRows1201.retyped(overrides, stage1165).getter()).getName());
        assertEquals("cubes", info(FieldAccessRows1201.retyped(cubes, stage1165).getter()).getName());
        assertEquals("children", info(FieldAccessRows1201.retyped(children, stage1165).getter()).getName());
        for (var f : List.of(overrides, cubes, children)) assertNull(FieldAccessRows1201.retyped(f, stage1201), f.getName());
        // 1.16's List is still what a NonNullList is
        assertNull(FieldAccessRows1201.retyped(net.minecraft.world.inventory.AbstractContainerMenu.class.getDeclaredField("slots"), stage1165));
        // the loot lists have their own conversion, which knows Forge 36's lists from 1.20.1's arrays
        assertNull(FieldAccessRows1201.retyped(net.minecraft.world.level.storage.loot.LootPool.class.getDeclaredField("entries"), stage1165));
        // the layer's own lookups (no translated mod on the stack) get the real field
        assertSame(net.minecraft.client.model.geom.ModelPart.class, Round7Compat.findField(net.minecraft.client.model.geom.ModelPart.class, "cubes").getDeclaringClass());
    }

    /** 1.16's {@code TrackedEntity.seenBy} held players, today's holds connections: the erased type is the same, so only the caller's version tells. */
    @Test
    void aFieldWithOtherElementsAnswersOldCallersByItsRow() throws ReflectiveOperationException {
        var seenBy = Class.forName("net.minecraft.server.level.ChunkMap$TrackedEntity", false, getClass().getClassLoader()).getDeclaredField("seenBy");
        for (String version : List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5")) {
            var accessor = FieldAccessRows1201.retyped(seenBy, FieldAccessRows1201.stageOf(version));
            assertEquals("(Lnet/minecraft/server/level/ChunkMap$TrackedEntity;)Ljava/util/Set;", accessor.getter().type().toMethodDescriptorString(), version);
            assertEquals("(Lnet/minecraft/server/level/ChunkMap$TrackedEntity;Ljava/util/Set;)V", accessor.setter().type().toMethodDescriptorString(), version);
        }
        for (String version : List.of("1.17.1", "1.18.2", "1.19.2", "1.20.1")) assertNull(FieldAccessRows1201.retyped(seenBy, FieldAccessRows1201.stageOf(version)), version);
    }

    /** Fields of an unchanged erased type whose elements, or whose readers, are others now: what a mod of the version reads by reflection is its row's answer. */
    @Test
    void keptTypesWithOtherElementsAnswerByTheirRow() throws ReflectiveOperationException {
        var wrong = new java.util.ArrayList<String>();
        for (String[] c : new String[][] {
                {"1.16.5", "net.minecraft.client.renderer.DimensionSpecialEffects", "EFFECTS", "effects", null},
                {"1.18.2", "net.minecraft.client.renderer.DimensionSpecialEffects", "EFFECTS", "effects", null},
                {"1.19.2", "net.minecraft.client.renderer.DimensionSpecialEffects", "EFFECTS", null, null},
                {"1.20.1", "net.minecraft.client.color.block.BlockColors", "blockColors", "blockColorsByHolder", null},
                {"1.20.1", "net.minecraft.client.color.item.ItemColors", "itemColors", "itemColorsByHolder", null},
                {"1.20.1", "net.minecraft.client.gui.screens.recipebook.RecipeCollection", "recipes", "recipesField", null},
                {"1.20.1", "net.minecraft.client.gui.screens.recipebook.RecipeCollection", "craftable", "craftable", null},
                {"1.20.1", "net.minecraft.client.gui.screens.recipebook.RecipeCollection", "fitsDimensions", "fitsDimensions", null},
                {"1.20.1", "net.minecraft.client.gui.screens.recipebook.RecipeCollection", "known", "known", null},
                {"1.20.1", "net.minecraft.client.Camera", "rotation", "rotation", "setRotation"},
                {"1.16.5", "net.minecraft.client.Camera", "xRot", "xRot", "setXRot"},
                {"1.18.2", "net.minecraft.client.Camera", "yRot", "yRot", "setYRot"},
                {"1.20.4", "net.minecraft.client.Camera", "yRot", null, null},
                {"1.19.2", "net.minecraft.client.renderer.entity.EntityRenderDispatcher", "cameraOrientation", "cameraOrientation", "overrideCameraOrientation"},
                {"1.16.5", "net.minecraft.client.renderer.entity.EntityRenderDispatcher", "renderers", "renderers", null},
                {"1.17.1", "net.minecraft.client.renderer.entity.EntityRenderDispatcher", "renderers", null, null},
                {"1.16.5", "net.minecraft.client.renderer.entity.EntityRenderDispatcher", "playerRenderers", "playerRenderers", null},
                {"1.16.5", "net.minecraft.client.renderer.texture.TextureAtlas", "animatedTextures", "animatedTextures", null},
                {"1.18.2", "net.minecraft.client.gui.components.ChatComponent", "trimmedMessages", "trimmedMessages", null},
                {"1.20.1", "net.minecraft.client.resources.model.ModelManager", "bakedRegistry", "bakedRegistry", null},
                {"1.20.1", "net.minecraft.client.resources.model.ModelBakery", "topLevelModels", "topLevelModels", null},
                {"1.16.5", "net.minecraft.world.entity.LivingEntity", "activeEffects", "of", null},
                {"1.20.1", "net.minecraft.world.entity.ai.attributes.AttributeSupplier", "instances", "instances", null},
                {"1.16.5", "net.minecraft.world.level.biome.BiomeGenerationSettings", "features", "get", "set"}}) {
            var field = Class.forName(c[1], false, getClass().getClassLoader()).getDeclaredField(c[2]);
            var accessor = FieldAccessRows1201.retyped(field, FieldAccessRows1201.stageOf(c[0]));
            String getter = accessor == null ? null : info(accessor.getter()).getName(), setter = accessor == null || accessor.setter() == null ? null : info(accessor.setter()).getName();
            if (!java.util.Objects.equals(c[3], getter) || !java.util.Objects.equals(c[4], setter)) wrong.add(c[0] + " " + c[1] + "." + c[2] + ": " + getter + ", " + setter);
        }
        assertEquals(java.util.List.of(), wrong);
    }

    /** The common way of 1.16.5 mods to add their dimension's sky: the private map by reflection, then a put. The game's manager answers it. */
    @Test
    void aSkyPutThroughReflectionIsTheDimensions() throws ReflectiveOperationException {
        var field = net.minecraft.client.renderer.DimensionSpecialEffects.class.getDeclaredField("EFFECTS");
        var id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("examplemod", "reflected_sky");
        var mine = new net.minecraft.client.renderer.DimensionSpecialEffects.EndEffects();
        var effects = org.kylebeep.legacyconnector.v1_16_5.client.DimensionEffects1165.effects();
        try {
            var accessor = FieldAccessRows1201.retyped(field, FieldAccessRows1201.stageOf("1.16.5"));
            @SuppressWarnings("unchecked")
            var map = (java.util.Map<Object, Object>) accessor.get(null);
            map.put(id, mine);
            assertSame(mine, org.kylebeep.legacyconnector.v1_16_5.client.DimensionEffects1165.put(id));
        } finally {
            effects.remove(id);
        }
    }

    /** The hoe's map looked up by name is the 1.16 one for the mods written for it, as a direct read of the field is; a write goes there too. */
    @Test
    void theHoesMapByName() throws ReflectiveOperationException {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var real = net.minecraft.world.item.HoeItem.class.getDeclaredField("TILLABLES");
        var before = org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165.tillables();
        try {
            for (String version : List.of("1.14.4", "1.15.2", "1.16.5")) {
                var accessor = FieldAccessRows1201.retyped(real, FieldAccessRows1201.stageOf(version));
                assertNotNull(accessor, version);
                assertFalse(accessor.instance());
                assertSame(org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165.tillables(), accessor.get(null), version);
                var mine = new java.util.HashMap<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.state.BlockState>();
                accessor.set(null, mine);
                assertSame(mine, org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165.tillables(), version);
            }
        } finally {
            org.kylebeep.legacyconnector.v1_16_5.migrate.Harvest1165.setTillables(before);
        }
        for (String version : List.of("1.18.2", "1.19.2", "1.20.1")) assertNull(FieldAccessRows1201.retyped(real, FieldAccessRows1201.stageOf(version)), version);
    }

    /** The buffer source's map kept its type and holds other values: a mod's reflective read casts them to builders, in every version. */
    @Test
    void theBufferSourcesMapAnswersBuildersToEveryOldCaller() throws ReflectiveOperationException {
        var fixed = net.minecraft.client.renderer.MultiBufferSource.BufferSource.class.getDeclaredField("fixedBuffers");
        for (String version : List.of("1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1")) {
            var accessor = FieldAccessRows1201.retyped(fixed, FieldAccessRows1201.stageOf(version));
            assertEquals("bufferSourceFixed", info(accessor.getter()).getName(), version);
        }
    }

    @Test
    void fitsByName() {
        assertTrue(FieldAccessRows1201.fits(java.util.ArrayList.class, "Ljava/util/List;"));
        assertFalse(FieldAccessRows1201.fits(java.util.Map.class, "Ljava/util/List;"));
        assertTrue(FieldAccessRows1201.fits(String[].class, "[Ljava/lang/CharSequence;"));
        assertFalse(FieldAccessRows1201.fits(java.util.List.class, "[Ljava/lang/String;"));
        assertFalse(FieldAccessRows1201.fits(String[].class, "Ljava/util/List;"));
    }

    private static java.lang.invoke.MethodHandleInfo info(java.lang.invoke.MethodHandle handle) {
        return java.lang.invoke.MethodHandles.lookup().revealDirect(handle);
    }

    /** 1.14's and 1.15's {@code ItemTags.resetCount} (Forge's {@code getGeneration()}), which mods look up by name: an int that can be read. */
    @Test
    void theTagCountersAreFoundByName() throws ReflectiveOperationException {
        for (Class<?> tags : new Class<?>[] {net.minecraft.tags.ItemTags.class, net.minecraft.tags.BlockTags.class, net.minecraft.tags.FluidTags.class, net.minecraft.tags.EntityTypeTags.class}) {
            java.lang.reflect.Field field = legacyconnector.v1_20_1.Early1201.classGetDeclaredField(tags, "resetCount");
            FieldAccessRows1201.Accessor accessor = FieldAccessRows1201.find(tags, "resetCount");
            org.junit.jupiter.api.Assertions.assertNotNull(field);
            org.junit.jupiter.api.Assertions.assertEquals(int.class, accessor.type());
            org.junit.jupiter.api.Assertions.assertInstanceOf(Integer.class, accessor.get(null));
        }
    }

    /** A table that is there and cannot be read counts, so that no map without its rows is kept; one a stage does not have is no fault. */
    @Test
    void aTableThatCannotBeReadIsNotTakenForAnEmptyOne() {
        int before = FieldAccessRows1201.unread();
        ClassLoader own = FieldAccessRows1201.class.getClassLoader();
        assertEquals(List.of(), FieldAccessRows1201.table(own, "no-such-stage", "mc-members.tsv"));
        assertEquals(before, FieldAccessRows1201.unread());
        assertFalse(FieldAccessRows1201.table(own, "1.20.1", "mc-members.tsv").isEmpty());
        assertEquals(before, FieldAccessRows1201.unread());
        ClassLoader shut = new ClassLoader(own) {
            @Override
            public java.io.InputStream getResourceAsStream(String name) {
                return null;   // what a class loader answers when opening the file fails
            }
        };
        assertEquals(List.of(), FieldAccessRows1201.table(shut, "1.20.1", "mc-members.tsv"));
        assertEquals(before + 1, FieldAccessRows1201.unread());
        ClassLoader breaking = new ClassLoader(own) {
            @Override
            public java.io.InputStream getResourceAsStream(String name) {
                return new java.io.InputStream() {
                    @Override
                    public int read() throws java.io.IOException {
                        throw new java.io.IOException("for the test");
                    }
                };
            }
        };
        assertEquals(List.of(), FieldAccessRows1201.table(breaking, "1.20.1", "mc-members.tsv"));
        assertEquals(before + 2, FieldAccessRows1201.unread());
    }
}
