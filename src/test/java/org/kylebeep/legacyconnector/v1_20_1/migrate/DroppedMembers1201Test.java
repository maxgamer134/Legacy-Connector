package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.blaze3d.font.SheetGlyphInfo;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.function.Predicate;
import legacyconnector.v1_20_1.ForgeApiTail1201;
import net.minecraft.advancements.critereon.TameAnimalTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.energy.EnergyStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Expected answers read from the bytecode of 1.20.1 and Forge 47.4.0. */
class DroppedMembers1201Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    @Test
    void aTriggerMadeFromTheGamesReadsItsConditions() {
        assertTrue(DroppedMembers1201.superCreateInstance(new TameAnimalTrigger(), new JsonObject(), null) instanceof TameAnimalTrigger.TriggerInstance);
        JsonObject wrong = new JsonObject();
        wrong.addProperty("entity", 5);
        assertThrows(JsonSyntaxException.class, () -> DroppedMembers1201.superCreateInstance(new TameAnimalTrigger(), wrong, null));
    }

    @Test
    void damagePredicates() {
        assertEquals(RemovedMembers1201.damageAny(), DroppedMembers1201.damageFromJson(null));
        assertTrue(DroppedMembers1201.damageToJson(RemovedMembers1201.damageAny()).isJsonNull());
        JsonObject json = new JsonObject();
        json.addProperty("blocked", true);
        assertTrue(DroppedMembers1201.damageToJson(DroppedMembers1201.damageFromJson(json)).getAsJsonObject().get("blocked").getAsBoolean());
    }

    @Test
    void theFlightTimeLeavesTheExplosions() {
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        FireworkExplosion star = new FireworkExplosion(FireworkExplosion.Shape.STAR, IntList.of(1), IntList.of(), true, false);
        rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(star)));
        DroppedMembers1201.setFireworkDuration(rocket, (byte) 3);
        assertEquals(new Fireworks(3, List.of(star)), rocket.get(DataComponents.FIREWORKS));
    }

    @Test
    void aShapeIsReadByItsNameThenByItsNumber() {
        CompoundTag tag = new CompoundTag();
        DroppedMembers1201.saveFireworkShape(FireworkExplosion.Shape.CREEPER, tag);
        assertEquals(3, tag.getByte("Type"));
        assertEquals("CREEPER", tag.getString("forge:shape_type"));
        tag.putByte("Type", (byte) 0);
        assertSame(FireworkExplosion.Shape.CREEPER, DroppedMembers1201.fireworkShape(tag), "the name counts");
        tag.putString("forge:shape_type", "GONE");
        tag.putByte("Type", (byte) 2);
        assertSame(FireworkExplosion.Shape.SMALL_BALL, DroppedMembers1201.fireworkShape(tag), "an unknown name is a small ball");
        tag.remove("forge:shape_type");
        assertSame(FireworkExplosion.Shape.STAR, DroppedMembers1201.fireworkShape(tag));
        CompoundTag vanilla = new CompoundTag();
        DroppedMembers1201.writeFireworkShape(FireworkExplosion.Shape.BURST, vanilla);
        assertFalse(vanilla.contains("forge:shape_type"), "the game wrote its own shapes by number");
    }

    @Test
    void whatASubclassPassedIsHandedOnOnce() {
        BlockPos pos = new BlockPos(1, 2, 3);
        assertSame(BlockEntityType.HANGING_SIGN, DroppedMembers1201.hangingSignType(BlockEntityType.HANGING_SIGN));
        assertSame(pos, DroppedMembers1201.keepSignType(pos, BlockEntityType.SIGN));
        assertSame(BlockEntityType.SIGN, DroppedMembers1201.hangingSignType(BlockEntityType.HANGING_SIGN));
        assertSame(BlockEntityType.HANGING_SIGN, DroppedMembers1201.hangingSignType(BlockEntityType.HANGING_SIGN));
        Predicate<PathfinderMob> own = mob -> true;
        assertNotNull(DroppedMembers1201.keepPanic(own));
        assertSame(own, DroppedMembers1201.takePanic());
        assertNull(DroppedMembers1201.takePanic());
        assertNotEquals(DroppedMembers1201.ownPaintingId(), DroppedMembers1201.ownPaintingId());
    }

    /** As the loader leaves a mod's storage that adds to Forge's own reading and writing. */
    private static class OwnStorage extends EnergyStorage {
        private int read;

        private OwnStorage() {
            super(100, 100, 100, 7);
        }

        public Tag serializeNBT() {
            return ForgeApiTail1201.superEnergySerialize(this);
        }

        public void deserializeNBT(Tag tag) {
            read++;
            ForgeApiTail1201.superEnergyDeserialize(this, tag);
        }
    }

    @Test
    void anEnergyStoragesSuperCalls() {
        OwnStorage storage = new OwnStorage();
        assertEquals(IntTag.valueOf(7), storage.serializeNBT());
        storage.deserializeNBT(IntTag.valueOf(42));
        assertEquals(42, storage.getEnergyStored());
        assertEquals(1, storage.read);
        assertThrows(IllegalArgumentException.class, () -> storage.deserializeNBT(StringTag.valueOf("42")));
    }

    /** Forge kept suppliers in the list, vanilla instances: both become possible effects with their chance. */
    @Test
    void aFoodsOwnEffects() {
        var speed = new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 40);
        java.util.function.Supplier<net.minecraft.world.effect.MobEffectInstance> made = () -> speed;
        var out = RecordFactories1201.possibleEffects(java.util.List.of(com.mojang.datafixers.util.Pair.of(speed, 0.5F), com.mojang.datafixers.util.Pair.of(made, 1F)));
        assertEquals(2, out.size());
        assertEquals(0.5F, out.get(0).probability());
        assertEquals(speed, out.get(0).effect());
        assertEquals(speed, out.get(1).effect());
        assertTrue(RecordFactories1201.possibleEffects(null).isEmpty());
    }

    @Test
    void aLootModifiersJson() {
        com.google.gson.JsonPrimitive json = new com.google.gson.JsonPrimitive("a");
        assertSame(json, ForgeApiTail1201.lootModifierJson(new com.mojang.serialization.Dynamic<>(com.mojang.serialization.JsonOps.INSTANCE, json)));
        assertEquals(json, ForgeApiTail1201.lootModifierJson(new com.mojang.serialization.Dynamic<Tag>(net.minecraft.nbt.NbtOps.INSTANCE, StringTag.valueOf("a"))));
    }

    /** 1.20.1's defaults: bearing 3, down = up + height / oversample. */
    @Test
    void glyphBounds() {
        SheetGlyphInfo glyph = new SheetGlyphInfo() {
            @Override
            public int getPixelWidth() {
                return 6;
            }

            @Override
            public int getPixelHeight() {
                return 16;
            }

            @Override
            public void upload(int x, int y) {}

            @Override
            public boolean isColored() {
                return false;
            }

            @Override
            public float getOversample() {
                return 2.0F;
            }
        };
        assertEquals(3.0F, MiddleClientCompat.glyphUp(glyph));
        assertEquals(3.0F, MiddleClientCompat.glyphBearingY(glyph));
        assertEquals(11.0F, MiddleClientCompat.glyphDown(glyph));
    }

    @Test
    void aStackTakesAnotherItemInPlace() {
        ItemStack stack = new ItemStack(Items.IRON_PICKAXE, 1);
        ItemStackNbt.getOrCreateTag(stack).putString("mark", "kept");
        ItemStackNbt.setDelegate(stack, Items.DIAMOND_SWORD.builtInRegistryHolder());
        ItemStackNbt.forgeInit(stack);
        assertSame(Items.DIAMOND_SWORD, stack.getItem());
        assertSame(Items.DIAMOND_SWORD.builtInRegistryHolder(), ItemStackNbt.delegate(stack));
        assertEquals("kept", ItemStackNbt.getTag(stack).getString("mark"));
        assertEquals(new ItemStack(Items.DIAMOND_SWORD).getMaxDamage(), stack.getMaxDamage());
    }

    @Test
    void theSuppliersOfABucket() {
        assertSame(net.minecraft.world.level.material.Fluids.LAVA, ShadowMembers1201.fluidSupplier((net.minecraft.world.item.BucketItem) Items.LAVA_BUCKET).get());
        var cod = (net.minecraft.world.item.MobBucketItem) Items.COD_BUCKET;
        assertSame(net.minecraft.world.entity.EntityType.COD, ShadowMembers1201.entityTypeSupplier(cod).get());
        assertSame(net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_FISH, ShadowMembers1201.emptySoundSupplier(cod).get());
    }

    @Test
    void theJukeboxCountsFromTheStartOfTheSong() {
        var jukebox = new net.minecraft.world.level.block.entity.JukeboxBlockEntity(BlockPos.ZERO, net.minecraft.world.level.block.Blocks.JUKEBOX.defaultBlockState());
        assertEquals(0, Jukebox1201.tickCount(jukebox) - Jukebox1201.recordStartedTick(jukebox));
        assertEquals(0, Jukebox1201.ticksSinceLastEvent(jukebox));
    }

    @Test
    void anImageWidgetTakesAnotherPicture() {
        var first = net.minecraft.resources.ResourceLocation.parse("a:one.png");
        var second = net.minecraft.resources.ResourceLocation.parse("a:two.png");
        var widget = CallGapsClient1201.imageWidget(8, 8, first);
        assertEquals(first, CallGapsClient1201.imageLocation(widget));
        CallGapsClient1201.setImageLocation(widget, second);
        assertEquals(second, CallGapsClient1201.imageLocation(widget));
    }

    @legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$HasResult
    public static class Asked extends net.neoforged.bus.api.Event {}

    public static class AskedToo extends Asked {}

    public static class Told extends net.neoforged.bus.api.Event {}

    /** EventListenerHelper.hasAnnotation: the class or one above it; Event itself has no result. */
    @Test
    void anEventOfAModsOwnHasAResultWhenItsClassSaysSo() throws ReflectiveOperationException {
        assertTrue(legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(new Asked()));
        assertTrue(legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(new AskedToo()));
        assertFalse(legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(new Told()));
        assertTrue(legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(Allocated.of(org.kylebeep.legacyconnector.v1_16_5.migrate.UseHoeEvent1165.class)));
        assertTrue(legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(new org.kylebeep.legacyconnector.v1_14_4.migrate.ConfigChangedEvent1144.OnConfigChangedEvent("a", null, false, false)));
        assertFalse(legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(Allocated.of(org.kylebeep.legacyconnector.v1_16_5.migrate.PlayerVisibility1165.class)));
    }

    /** Forge's hasResult() is the annotation of the event's class: a tick has no result, a mob griefing question has one. */
    @Test
    void onlyEventsWithAResultSaySo() throws ReflectiveOperationException {
        assertFalse(legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(Allocated.of(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class)));
        assertTrue(legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(Allocated.of(net.neoforged.neoforge.event.entity.EntityMobGriefingEvent.class)));
        assertTrue(legacyconnector.v1_20_1.ForgeApi1201.eventHasResult(Allocated.of(net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre.class)));
    }

    /** The Midnight reads all of Forge's registry fields when it loads: one missing, or of another type, ended its construction. */
    @Test
    void forgesRegistryFields() throws Exception {
        var forge = legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.class;
        for (String name : List.of("DISPLAY_CONTEXTS", "ENTITY_DATA_SERIALIZERS", "GLOBAL_LOOT_MODIFIER_SERIALIZERS", "BIOME_MODIFIER_SERIALIZERS",
                "STRUCTURE_MODIFIER_SERIALIZERS", "FLUID_TYPES", "HOLDER_SET_TYPES")) {
            assertSame(java.util.function.Supplier.class, forge.getField(name).getType(), name);
        }
        assertSame(net.minecraft.core.registries.Registries.CHUNK_STATUS, legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.Keys.CHUNK_STATUS);
    }

    @Test
    void olderForgeReadsTheSerializerRegistryItself() {
        assertSame(net.neoforged.neoforge.registries.NeoForgeRegistries.ENTITY_DATA_SERIALIZERS.key(),
                org.kylebeep.legacyconnector.v1_19_2.migrate.DataSerializers1192.registry().getRegistryKey());
    }

    @Test
    void anAbsentChannelIsNotRequired() {
        assertFalse(legacyconnector.v1_20_1.net.minecraftforge.network.NetworkRegistry.ABSENT_DATA.required());
    }
}
