package org.kylebeep.legacyconnector.compat.backport;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The data of a copy's tile entity as the game's own block entity saves it (keys read from the mod's {@code writeToNBT} and the game's {@code loadAdditional}). */
final class BackportTiles {
    private BackportTiles() {}

    /** The block entity of {@code state}, or null when it has none. */
    static CompoundTag convert(BlockState state, BlockPos pos, CompoundTag old, HolderLookup.Provider registries) {
        BlockEntity be = state.getBlock() instanceof EntityBlock b ? b.newBlockEntity(pos, state) : null;
        if (be == null) return null;
        CompoundTag out = new CompoundTag();
        out.putString("id", BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).toString());
        out.putInt("x", pos.getX());
        out.putInt("y", pos.getY());
        out.putInt("z", pos.getZ());
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(old, "Items", Tag.TAG_LIST)) out.put("Items", items(org.kylebeep.legacyconnector.core.OldNbt.list(old, "Items", Tag.TAG_COMPOUND), registries));
        if (!old.getStringOr("CustomName", "").isEmpty()) out.putString("CustomName", text(old.getStringOr("CustomName", ""), registries));
        switch (be) {
            case AbstractFurnaceBlockEntity f -> {
                out.putInt("BurnTime", old.getShortOr("BurnTime", (short) 0));
                out.putInt("CookTime", old.getShortOr("CookTime", (short) 0));
                out.putInt("CookTimeTotal", 100); // the mod's smoker and blast furnace, and the recipes of both
            }
            case BrewingStandBlockEntity s -> {
                out.putShort("BrewTime", old.getShortOr("BrewTime", (short) 0));
                out.putByte("Fuel", (byte) Math.clamp(old.getIntOr("Fuel", 0), 0, 127));
            }
            case BannerBlockEntity b -> out.put("patterns", patterns(org.kylebeep.legacyconnector.core.OldNbt.list(old, "Patterns", Tag.TAG_COMPOUND)));
            case SignBlockEntity s -> out.put("front_text", signText(old, registries));
            case BeaconBlockEntity b -> {
                effect(out, "primary_effect", old.getIntOr("Primary", 0));
                effect(out, "secondary_effect", old.getIntOr("Secondary", 0));
                out.putInt("Levels", old.getIntOr("Levels", 0));
            }
            case BeehiveBlockEntity h -> hive(out, old, registries);
            default -> {
            }
        }
        return out;
    }

    static ListTag items(ListTag old, HolderLookup.Provider registries) {
        ListTag out = new ListTag();
        for (int i = 0; i < old.size(); i++) {
            CompoundTag made = item(old.getCompoundOrEmpty(i), registries);
            if (made == null) continue;
            made.putByte("Slot", old.getCompoundOrEmpty(i).getByteOr("Slot", (byte) 0));
            out.add(made);
        }
        return out;
    }

    /** A stack as legacy code saved it, in the game's form; null for none. */
    static CompoundTag item(CompoundTag old, HolderLookup.Provider registries) {
        NBTTagCompound view = new NBTTagCompound(old);
        ItemStack stack = BackportItems.legacy(view, () -> registries);
        if (stack == null) stack = ItemStack.loadItemStackFromNBT(view);
        var modern = ItemStack.mcc$toModern(stack);
        return modern.isEmpty() ? null : (CompoundTag) org.kylebeep.legacyconnector.core.OldStacks.save(modern, registries);
    }

    static String text(String plain, HolderLookup.Provider registries) {
        return Component.Serializer.toJson(Component.literal(plain), registries);
    }

    private static CompoundTag signText(CompoundTag old, HolderLookup.Provider registries) {
        ListTag lines = new ListTag();
        for (int i = 1; i <= 4; i++) lines.add(StringTag.valueOf(text(old.getStringOr("Text" + i, ""), registries)));
        CompoundTag out = new CompoundTag();
        out.put("messages", lines);
        out.putString("color", "black");
        out.putBoolean("has_glowing_text", false);
        return out;
    }

    /** 1.7.10's potion number: the game's effects keep that order. */
    private static void effect(CompoundTag out, String key, int potion) {
        var id = potion <= 0 ? null : BuiltInRegistries.MOB_EFFECT.get(potion - 1).orElse(null);
        if (id != null) out.putString(key, id.key().identifier().toString());
    }

    /** The pattern codes the mod saves, which are those of 1.8 ({@code BannerPatternFormatFix}). */
    static final Map<String, String> PATTERNS = Map.ofEntries(Map.entry("b", "base"), Map.entry("bl", "square_bottom_left"), Map.entry("br", "square_bottom_right"),
            Map.entry("tl", "square_top_left"), Map.entry("tr", "square_top_right"), Map.entry("bs", "stripe_bottom"), Map.entry("ts", "stripe_top"),
            Map.entry("ls", "stripe_left"), Map.entry("rs", "stripe_right"), Map.entry("cs", "stripe_center"), Map.entry("ms", "stripe_middle"),
            Map.entry("drs", "stripe_downright"), Map.entry("dls", "stripe_downleft"), Map.entry("ss", "small_stripes"), Map.entry("cr", "cross"),
            Map.entry("sc", "straight_cross"), Map.entry("bt", "triangle_bottom"), Map.entry("tt", "triangle_top"), Map.entry("bts", "triangles_bottom"),
            Map.entry("tts", "triangles_top"), Map.entry("ld", "diagonal_left"), Map.entry("rd", "diagonal_up_right"), Map.entry("lud", "diagonal_up_left"),
            Map.entry("rud", "diagonal_right"), Map.entry("mc", "circle"), Map.entry("mr", "rhombus"), Map.entry("vh", "half_vertical"),
            Map.entry("hh", "half_horizontal"), Map.entry("vhr", "half_vertical_right"), Map.entry("hhb", "half_horizontal_bottom"), Map.entry("bo", "border"),
            Map.entry("cbo", "curly_border"), Map.entry("gra", "gradient"), Map.entry("gru", "gradient_up"), Map.entry("bri", "bricks"), Map.entry("cre", "creeper"),
            Map.entry("sku", "skull"), Map.entry("flo", "flower"), Map.entry("moj", "mojang"));

    static ListTag patterns(ListTag old) {
        ListTag out = new ListTag();
        for (int i = 0; i < old.size(); i++) {
            String pattern = PATTERNS.get(old.getCompoundOrEmpty(i).getStringOr("Pattern", ""));
            if (pattern == null) continue; // the mod draws nothing for a code it does not know
            CompoundTag layer = new CompoundTag();
            layer.putString("pattern", "minecraft:" + pattern);
            layer.putString("color", DyeColor.byId(old.getCompoundOrEmpty(i).getIntOr("Color", 0)).getName());
            out.add(layer);
        }
        return out;
    }

    static ListTag bees(ListTag before, HolderLookup.Provider registries) {
        ListTag bees = new ListTag();
        for (int i = 0; i < before.size(); i++) {
            CompoundTag bee = new CompoundTag(), was = before.getCompoundOrEmpty(i);
            bee.put("entity_data", bee(was.getCompoundOrEmpty("EntityData"), registries));
            bee.putInt("ticks_in_hive", was.getIntOr("TicksInHive", 0));
            bee.putInt("min_ticks_in_hive", was.getIntOr("MinOccupationTicks", 0));
            bees.add(bee);
        }
        return bees;
    }

    private static void hive(CompoundTag out, CompoundTag old, HolderLookup.Provider registries) {
        out.put("bees", bees(org.kylebeep.legacyconnector.core.OldNbt.list(old, "Bees", Tag.TAG_COMPOUND), registries));
        if (old.contains("FlowerPos")) out.put("flower_pos", NbtUtils.writeBlockPos(position(old.getCompoundOrEmpty("FlowerPos"))));
    }

    static BlockPos position(CompoundTag old) {
        return new BlockPos(old.getIntOr("X", 0), old.getIntOr("Y", 0), old.getIntOr("Z", 0));
    }

    /** A bee inside a hive: without its place and the hive's, as the game keeps them. */
    static CompoundTag bee(CompoundTag old, HolderLookup.Provider registries) {
        CompoundTag out = new CompoundTag();
        out.putString("id", "minecraft:bee");
        for (String key : new String[] {"HasNectar", "HasStung", "TicksSincePollination", "CannotEnterHiveTicks", "CropsGrownSincePollination", "Age"}) {
            if (old.contains(key)) out.put(key, old.get(key).copy());
        }
        if (old.contains("HealF")) out.putFloat("Health", old.getFloatOr("HealF", 0.0F));
        if (!old.getStringOr("CustomName", "").isEmpty()) out.putString("CustomName", text(old.getStringOr("CustomName", ""), registries));
        return out;
    }
}
