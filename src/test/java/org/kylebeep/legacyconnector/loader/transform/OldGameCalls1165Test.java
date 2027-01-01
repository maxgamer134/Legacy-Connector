package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationFrame;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.TrimPattern;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.IntRange;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.event.LootTableLoadEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.testsupport.SmallLevel;
import org.kylebeep.legacyconnector.v1_16_5.client.InterpolationData1165;
import org.kylebeep.legacyconnector.v1_16_5.client.SpriteInfo1165;
import org.kylebeep.legacyconnector.v1_16_5.client.Sprites1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyInterpolationData1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DroppedItemLook1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyDyeableArmorItem;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyLeashTicker;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Calls of the game that 1.16.5 and 1.20.1 mods make and that threw or did nothing, each made as the mod's class makes it. */
public class OldGameCalls1165Test implements Opcodes {
    private static final String V = "1.16.5";
    private static final String BE = "net/minecraft/world/level/block/entity/";
    private static final String TAG = "Lnet/minecraft/nbt/CompoundTag;";
    private static final String STATE_TAG = "(Lnet/minecraft/world/level/block/state/BlockState;" + TAG + ")V";
    private static final String ENTITY = "Lnet/minecraft/world/entity/Entity;";
    private static final String ME = "org/kylebeep/legacyconnector/loader/transform/OldGameCalls1165Test";
    private static final String RANGE = "net/minecraft/world/level/storage/loot/IntRange";
    private static final String SPRITE = "net/minecraft/client/renderer/texture/TextureAtlasSprite";
    private static final String ANIMATION = "net/minecraft/client/resources/metadata/animation/AnimationMetadataSection";
    private static int made;

    /** What the made classes tell. */
    public static String told;

    public static void loaded(CompoundTag tag) {
        told = (told == null ? "" : told + " ") + "load " + tag.getInt("rateLimit");
    }

    public static void entered(Entity bee, boolean hasNectar, int ticks) {
        told = "entered " + hasNectar + " " + ticks;
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static ClassNode subclass(String of) {
        ClassNode node = new ClassNode();
        node.version = V17;
        node.access = ACC_PUBLIC;
        node.name = "testmod/OldGame" + ++made;
        node.superName = of;
        return node;
    }

    private static MethodNode method(ClassNode in, String name, String desc) {
        MethodNode m = new MethodNode(ACC_PUBLIC, name, desc, null, null);
        in.methods.add(m);
        return m;
    }

    /** The method that only calls its super method. */
    private static void callsSuper(ClassNode in, String name, String desc) {
        MethodNode m = method(in, name, desc);
        m.instructions.add(new VarInsnNode(ALOAD, 0));
        int slot = 1;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, in.superName, name, desc, false));
        m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(IRETURN)));
        m.maxStack = m.maxLocals = slot;
    }

    /** {@code new owner(args)} as a mod writes it. */
    private static Object construct(String version, String owner, String desc, Object... args) throws Exception {
        ClassNode node = subclass("java/lang/Object");
        String all = desc.substring(0, desc.length() - 1) + "L" + owner + ";";
        MethodNode m = method(node, "run", all);
        m.access |= ACC_STATIC;
        m.instructions.add(new TypeInsnNode(NEW, owner));
        m.instructions.add(new InsnNode(DUP));
        int slot = 0;
        for (Type t : Type.getArgumentTypes(desc)) {
            m.instructions.add(new VarInsnNode(t.getOpcode(ILOAD), slot));
            slot += t.getSize();
        }
        m.instructions.add(new MethodInsnNode(INVOKESPECIAL, owner, "<init>", desc, false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = m.maxLocals = slot + 2;
        for (var r : OneCall1201.define(version, node).getDeclaredMethods()) if (r.getName().equals("run")) return r.invoke(null, args);
        throw new AssertionError("no run");
    }

    /** A block entity whose class loads itself in 1.16.5's {@code load(state, tag)} and hands Forge's {@code deserializeNBT} on to its super class. */
    @Test
    void forgesDeserializeLoadsTheBlockEntity() throws Exception {
        ClassNode node = subclass(BE + "BarrelBlockEntity");
        MethodNode load = method(node, "load", STATE_TAG);
        load.instructions.add(new VarInsnNode(ALOAD, 2));
        load.instructions.add(new MethodInsnNode(INVOKESTATIC, ME, "loaded", "(" + TAG + ")V", false));
        load.instructions.add(new InsnNode(RETURN));
        load.maxStack = 1;
        load.maxLocals = 3;
        callsSuper(node, "deserializeNBT", STATE_TAG);
        Object be = Allocated.of(OneCall1201.define(V, node));
        CompoundTag tag = new CompoundTag();
        tag.putInt("rateLimit", 250);
        told = null;
        OneCall1201.virtual(V, BE + "BlockEntity", "deserializeNBT", STATE_TAG, be, null, tag);
        assertEquals("load 250", told);
        told = null;
        be.getClass().getMethod("deserializeNBT", BlockState.class, CompoundTag.class).invoke(be, null, tag);
        assertEquals("load 250", told, "through the class's own method and its super call");
        // the barrel of the game: what it held
        told = null;
        BarrelBlockEntity barrel = new BarrelBlockEntity(BlockPos.ZERO, Blocks.BARREL.defaultBlockState());
        CompoundTag named = new CompoundTag();
        named.putString("CustomName", "\"Old\"");
        OneCall1201.virtual(V, BE + "BaseContainerBlockEntity", "deserializeNBT", STATE_TAG, barrel, null, named);
        assertEquals("Old", barrel.getCustomName().getString());
    }

    /** Something that enters a hive, made without its constructor (which asks NeoForge's fluid types). */
    private static final class HiveVisitor extends Marker {
        boolean saved;
        boolean gone;

        private HiveVisitor() {
            super(EntityType.MARKER, SmallLevel.make());
        }

        @Override
        public void stopRiding() {}

        @Override
        public void ejectPassengers() {}

        @Override
        public boolean save(CompoundTag tag) {
            tag.putString("id", "minecraft:marker");
            return saved = true;
        }

        @Override
        public void remove(RemovalReason reason) {
            gone = true;
        }
    }

    @Test
    void aBeeEntersAHive() throws Exception {
        for (String version : List.of(V, "1.20.1")) {
            BeehiveBlockEntity hive = new BeehiveBlockEntity(BlockPos.ZERO, Blocks.BEEHIVE.defaultBlockState());
            HiveVisitor bee = Allocated.of(HiveVisitor.class);
            OneCall1201.virtual(version, BE + "BeehiveBlockEntity", "addOccupant", "(" + ENTITY + "Z)V", hive, bee, true);
            assertEquals(1, hive.getOccupantCount(), version);
            assertTrue(bee.saved && bee.gone, version);
        }
    }

    /** A mod's hive that overrides only {@code addOccupantWithPresetTicks}: a mod's call and the game's own way in reach it. */
    @Test
    void aHiveOfAModIsAsked() throws Exception {
        ClassNode node = subclass(BE + "BeehiveBlockEntity");
        MethodNode m = method(node, "addOccupantWithPresetTicks", "(" + ENTITY + "ZI)V");
        m.instructions.add(new VarInsnNode(ALOAD, 1));
        m.instructions.add(new VarInsnNode(ILOAD, 2));
        m.instructions.add(new VarInsnNode(ILOAD, 3));
        m.instructions.add(new MethodInsnNode(INVOKESTATIC, ME, "entered", "(" + ENTITY + "ZI)V", false));
        m.instructions.add(new InsnNode(RETURN));
        m.maxStack = 3;
        m.maxLocals = 4;
        BeehiveBlockEntity hive = (BeehiveBlockEntity) Allocated.of(OneCall1201.define(V, node));
        told = null;
        OneCall1201.virtual(V, BE + "BeehiveBlockEntity", "addOccupant", "(" + ENTITY + "Z)V", hive, null, true);
        assertEquals("entered true 0", told);
        told = null;
        OneCall1201.virtual(V, BE + "BeehiveBlockEntity", "addOccupantWithPresetTicks", "(" + ENTITY + "ZI)V", hive, null, false, 40);
        assertEquals("entered false 40", told);
        told = null;
        hive.addOccupant(null);
        assertEquals("entered false 0", told, "1.21.1's bee goal");
    }

    @Test
    void aLootFunctionHasItsBounds() throws Exception {
        assertEquals(RANGE, Mc1201Tables.forSource(V).classes.get("net/minecraft/world/level/storage/loot/IntLimiter"));
        IntRange both = (IntRange) OneCall1201.ofStatic(V, RANGE, "clamp", "(II)L" + RANGE + ";", 2, 4);
        // as the jar has it, before its classes are renamed
        String old = "net/minecraft/world/level/storage/loot/IntLimiter";
        assertEquals("range", Mc1201Tables.forSource(V).renamedMember(old, "clamp", "(II)L" + old + ";"));
        int[] counts = {1, 3, 9}, wanted = {2, 3, 4};
        for (int i = 0; i < counts.length; i++) assertEquals(wanted[i], OneCall1201.virtual(V, RANGE, "applyAsInt", "(I)I", both, counts[i]));
        IntRange least = (IntRange) OneCall1201.ofStatic(V, RANGE, "lowerBound", "(I)L" + RANGE + ";", 1);
        assertEquals(1, OneCall1201.virtual(V, RANGE, "applyAsInt", "(I)I", least, -3));
        assertNotNull(OneCall1201.ofStatic(V, "net/minecraft/world/level/storage/loot/functions/LimitCount", "limitCount",
                "(L" + RANGE + ";)Lnet/minecraft/world/level/storage/loot/functions/LootItemConditionalFunction$Builder;", both));
    }

    @Test
    void aLootTableEventAModPosts() throws Exception {
        ResourceLocation name = ResourceLocation.parse("m:chests/old");
        String location = "Lnet/minecraft/resources/ResourceLocation;", table = "Lnet/minecraft/world/level/storage/loot/LootTable;";
        LootTableLoadEvent old = (LootTableLoadEvent) construct(V, "net/neoforged/neoforge/event/LootTableLoadEvent",
                "(" + location + table + "Lorg/kylebeep/legacyconnector/v1_20_1/migrate/LegacyLootData;)V", name, LootTable.EMPTY, null);
        assertEquals(name, old.getName());
        assertSame(LootTable.EMPTY, old.getTable());
        LootTableLoadEvent later = (LootTableLoadEvent) construct("1.20.1", "net/neoforged/neoforge/event/LootTableLoadEvent", "(" + location + table + ")V", name, LootTable.EMPTY);
        assertEquals(name, later.getName());
    }

    /** The first call the made method holds after the pass. */
    private static MethodInsnNode firstCall(String version, ClassNode node, String method) {
        Mc1201Migration.apply(node, new Mc1201Hierarchy().add(node), Mc1201Tables.forSource(version));
        for (MethodNode m : node.methods) {
            if (!m.name.equals(method)) continue;
            for (var in : m.instructions) if (in instanceof MethodInsnNode call) return call;
        }
        throw new AssertionError("no call");
    }

    @Test
    void theDrawnRegionIsAskedForABlockEntity() throws Exception {
        String region = "net/minecraft/client/renderer/chunk/RenderChunkRegion", pos = "Lnet/minecraft/core/BlockPos;", kind = "Lnet/minecraft/world/level/chunk/LevelChunk$EntityCreationType;";
        ClassNode node = subclass("java/lang/Object");
        MethodNode m = method(node, "run", "(L" + region + ";" + pos + kind + ")L" + BE + "BlockEntity;");
        for (int i = 1; i <= 3; i++) m.instructions.add(new VarInsnNode(ALOAD, i));
        m.instructions.add(new MethodInsnNode(INVOKEVIRTUAL, region, "getBlockEntity", "(" + pos + kind + ")L" + BE + "BlockEntity;", false));
        m.instructions.add(new InsnNode(ARETURN));
        m.maxStack = m.maxLocals = 4;
        MethodInsnNode call = firstCall(V, node, "run");
        assertEquals(region + ".getBlockEntity(" + pos + ")L" + BE + "BlockEntity;", call.owner + "." + call.name + call.desc);
    }

    @Test
    void dyeableArmourKnowsItsSlot() throws Exception {
        LegacyDyeableArmorItem boots = Allocated.of(LegacyDyeableArmorItem.class);
        Allocated.set(boots, ArmorItem.class, "type", ArmorItem.Type.BOOTS);
        String slot = "()Lnet/minecraft/world/entity/EquipmentSlot;";
        for (String version : List.of(V, "1.18.2", "1.19.2")) {
            assertEquals(EquipmentSlot.FEET, OneCall1201.virtual(version, "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyDyeableArmorItem", "getSlot", slot, boots), version);
        }
    }

    // ---- sprites

    public static class Sprite extends TextureAtlasSprite {
        Sprite(SpriteContents contents) {
            super(ResourceLocation.parse("minecraft:textures/atlas/blocks.png"), contents, 64, 64, 0, 0);
        }
    }

    public static class OwnSteps extends Sprite {
        int steps;

        OwnSteps(SpriteContents contents) {
            super(contents);
        }

        public void cycleFrames() {
            steps++;
        }

        public boolean isAnimation() {
            return true;
        }
    }

    private static SpriteContents contents(int height, AnimationMetadataSection animation) {
        return Sprites1165.contents(new SpriteInfo1165(ResourceLocation.parse("m:block/pulse"), 2, 2, animation), 0, new NativeImage(2, height, true));
    }

    @Test
    void anAnimationAnswersForItsFrames() throws Exception {
        AnimationMetadataSection animation = new AnimationMetadataSection(List.of(new AnimationFrame(1, 7), new AnimationFrame(0)), 2, 2, 5, false);
        assertEquals(2, OneCall1201.virtual(V, ANIMATION, "getFrameCount", "()I", animation));
        assertEquals(1, OneCall1201.virtual(V, ANIMATION, "getFrameIndex", "(I)I", animation, 0));
        assertEquals(7, OneCall1201.virtual(V, ANIMATION, "getFrameTime", "(I)I", animation, 0));
        assertEquals(5, OneCall1201.virtual(V, ANIMATION, "getFrameTime", "(I)I", animation, 1), "a frame without a time of its own");
    }

    @Test
    void aSpriteStepsThroughItsFrames() throws Exception {
        // twice the same picture: the step from one to the other uploads nothing
        AnimationMetadataSection twice = new AnimationMetadataSection(List.of(new AnimationFrame(0, 3), new AnimationFrame(0, 1)), 2, 2, 1, false);
        SpriteContents moving = contents(4, twice), still = contents(2, AnimationMetadataSection.EMPTY);
        try {
            Sprite sprite = new Sprite(moving);
            assertEquals(true, OneCall1201.virtual(V, SPRITE, "isAnimation", "()Z", sprite));
            assertEquals(false, OneCall1201.virtual(V, SPRITE, "isAnimation", "()Z", new Sprite(still)));
            int[][] wanted = {{0, 1}, {0, 2}, {1, 0}, {0, 0}, {0, 1}};
            for (int[] w : wanted) {
                OneCall1201.virtual(V, SPRITE, "cycleFrames", "()V", sprite);
                assertEquals(w[0], Sprites1165.frame(sprite));
                assertEquals(w[1], Sprites1165.subFrame(sprite));
            }
            OwnSteps own = new OwnSteps(still);
            OneCall1201.virtual(V, SPRITE, "cycleFrames", "()V", own);
            assertEquals(1, own.steps, "a sprite class's own step");
            assertEquals(true, OneCall1201.virtual(V, SPRITE, "isAnimation", "()Z", own));
        } finally {
            moving.close();
            still.close();
        }
    }

    /** The blend of two frames changed its shape in 1.17: each version's sprite classes extend their own. */
    @Test
    void theBlendOfASpriteIsTheOneOfItsVersion() throws Exception {
        String blend = SPRITE + "$InterpolationData";
        assertEquals(Type.getInternalName(InterpolationData1165.class), Mc1201Tables.forSource(V).classes.get(blend));
        for (String later : List.of("1.17.1", "1.18.2")) {
            assertEquals(Type.getInternalName(LegacyInterpolationData1192.class), Mc1201Tables.forSource(later).classes.get(blend), later);
        }
    }

    // ---- 1.20.1 as well

    @Test
    void aDroppedItemRendererDecidesWhetherItBobs() throws Exception {
        String renderer = "net/minecraft/client/renderer/entity/ItemEntityRenderer";
        ItemEntityRenderer plain = Allocated.of(ItemEntityRenderer.class);
        ClassNode node = subclass(renderer);
        MethodNode m = method(node, "shouldBob", "()Z");
        m.instructions.add(new InsnNode(ICONST_0));
        m.instructions.add(new InsnNode(IRETURN));
        m.maxStack = m.maxLocals = 1;
        for (String version : List.of(V, "1.20.1")) {
            assertEquals(true, OneCall1201.virtual(version, renderer, "shouldBob", "()Z", plain), version);
            assertEquals(true, OneCall1201.virtual(version, renderer, "shouldSpreadItems", "()Z", plain), version);
            ClassNode copy = new ClassNode();
            node.accept(copy);
            copy.name = "testmod/OldGame" + ++made;
            Object still = Allocated.of(OneCall1201.define(version, copy));
            assertFalse(assertInstanceOf(DroppedItemLook1201.Bob.class, still).shouldBob(), version);
            assertEquals(false, OneCall1201.virtual(version, renderer, "shouldBob", "()Z", still), version);
        }
    }

    public static class Joined extends PlayerList {
        Object[] with;

        Joined() {
            super(null, null, null, 1);
        }

        @Override
        public void placeNewPlayer(Connection connection, ServerPlayer player, CommonListenerCookie cookie) {
            with = new Object[] {connection, player, cookie};
        }
    }

    public static class Guest extends ServerPlayer {
        static final GameProfile PROFILE = new GameProfile(new UUID(1, 2), "Guest");

        Guest() {
            super(null, null, null, null);
        }

        @Override
        public GameProfile getGameProfile() {
            return PROFILE;
        }
    }

    @Test
    void aModLetsAPlayerJoin() throws Exception {
        Joined list = Allocated.of(Joined.class);
        Guest guest = Allocated.of(Guest.class);
        OneCall1201.virtual("1.20.1", "net/minecraft/server/players/PlayerList", "placeNewPlayer",
                "(Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;)V", list, null, guest);
        assertSame(guest, list.with[1]);
        assertSame(Guest.PROFILE, ((CommonListenerCookie) list.with[2]).gameProfile());
    }

    @Test
    void aTrimPatternHasNoDecal() throws Exception {
        ResourceLocation id = ResourceLocation.parse("m:old");
        Holder<?> template = Items.STICK.builtInRegistryHolder();
        TrimPattern made = (TrimPattern) construct("1.20.1", "net/minecraft/world/item/armortrim/TrimPattern",
                "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/core/Holder;Lnet/minecraft/network/chat/Component;)V", id, template, Component.literal("Old"));
        assertEquals(id, made.assetId());
        assertSame(template, made.templateItem());
        assertFalse(made.decal());
    }

    public static class Leashed extends Wolf implements LegacyLeashTicker {
        int ticks;

        Leashed() {
            super(null, null);
        }

        @Override
        public void tickLeash() {
            ticks++;
        }
    }

    @Test
    void aLeashIsTicked() throws Exception {
        for (String version : List.of(V, "1.20.1")) {
            Leashed wolf = Allocated.of(Leashed.class);
            OneCall1201.virtual(version, "net/minecraft/world/entity/Mob", "tickLeash", "()V", wolf);
            assertEquals(1, wolf.ticks, version);
            // the super call of a tamable animal finds the row of Mob
            ClassNode node = subclass("net/minecraft/world/entity/TamableAnimal");
            callsSuper(node, "tickLeash", "()V");
            assertFalse(firstCall(version, node, "tickLeash").owner.startsWith("net/minecraft/"), version);
        }
    }
}
