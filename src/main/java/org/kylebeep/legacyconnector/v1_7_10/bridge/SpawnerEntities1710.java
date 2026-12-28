package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.function.UnaryOperator;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes.RangedAttribute;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import org.kylebeep.legacyconnector.core.OldKeys;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * The data a 1.7.10 spawner spawned its mob with ({@code Properties} of a spawn entry: held items and armour, a name, health, effects, what kind of
 * skeleton or horse it is) in the form the game's spawner makes the mob from. A mod's own mob gets the data as it is and reads it itself.
 */
public final class SpawnerEntities1710 {
    /** A dropped item, a rocket, what a horse wears. */
    private static final String[] STACKS = {"Item", "FireworksItem", "SaddleItem", "ArmorItem"};

    /** By the number 1.7.10 gave them; the game's data fixer makes the same of them. */
    private static final String[] PROFESSIONS = {"farmer", "librarian", "cleric", "armorer", "butcher", "nitwit"};

    private SpawnerEntities1710() {}

    /** The entity as the modern spawn data names it: its id and its data. */
    public static CompoundTag entity(EntityType<?> type, CompoundTag properties) {
        CompoundTag out = properties == null ? new CompoundTag() : legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$present(properties.copy(), null);
        out.putString("id", EntityType.getKey(kind(type, out)).toString());
        if (!EntityType.getKey(type).getNamespace().equals("minecraft")) return out;
        if (org.kylebeep.legacyconnector.core.SavedName.isOld(out)) {
            out = org.kylebeep.legacyconnector.core.SavedName.present(out, RegistryAccess.EMPTY);
        } else if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "CustomName", Tag.TAG_STRING)) {
            String name = out.getStringOr("CustomName", "");
            if (name.isEmpty()) out.remove("CustomName");
            else out.putString("CustomName", Component.Serializer.toJson(Component.literal(name), RegistryAccess.EMPTY));
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "HealF", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) {
            out.putFloat("Health", out.getFloatOr("HealF", 0.0F));
            out.remove("HealF");
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "Equipment", Tag.TAG_LIST)) {
            // held, feet, legs, chest, head
            ListTag old = org.kylebeep.legacyconnector.core.OldNbt.list(out, "Equipment", Tag.TAG_COMPOUND), hands = new ListTag(), armour = new ListTag();
            // what a mod left alone, and the off hand, are in the present lists
            ListTag nowHands = org.kylebeep.legacyconnector.core.OldNbt.list(out, "HandItems", Tag.TAG_COMPOUND), nowArmour = org.kylebeep.legacyconnector.core.OldNbt.list(out, "ArmorItems", Tag.TAG_COMPOUND);
            hands.add(OldKeys.kept(old.getCompoundOrEmpty(0)) ? nowHands.getCompoundOrEmpty(0) : item(old.getCompoundOrEmpty(0)));
            hands.add(nowHands.getCompoundOrEmpty(1));
            for (int i = 1; i <= 4; i++) armour.add(OldKeys.kept(old.getCompoundOrEmpty(i)) ? nowArmour.getCompoundOrEmpty(i - 1) : item(old.getCompoundOrEmpty(i)));
            out.put("HandItems", hands);
            out.put("ArmorItems", armour);
            out.remove("Equipment");
        }
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, "DropChances", Tag.TAG_LIST)) {
            ListTag old = org.kylebeep.legacyconnector.core.OldNbt.list(out, "DropChances", Tag.TAG_FLOAT), hands = new ListTag(), armour = new ListTag();
            ListTag now = org.kylebeep.legacyconnector.core.OldNbt.list(out, "HandDropChances", Tag.TAG_FLOAT);
            for (int i = 0; i < 6; i++) (i < 2 ? hands : armour).add(FloatTag.valueOf(i == 1 && now.size() > 1 ? now.getFloatOr(1, 0.0F) : i == 1 || i > old.size() ? 0.085F : old.getFloatOr(Math.max(0, i - 1), 0.0F)));
            out.put("HandDropChances", hands);
            out.put("ArmorDropChances", armour);
            out.remove("DropChances");
        }
        for (String key : STACKS) if (org.kylebeep.legacyconnector.core.OldNbt.contains(out, key, Tag.TAG_COMPOUND)) out.put(key, item(out.getCompoundOrEmpty(key)));
        if (type == EntityType.TNT && out.contains("Fuse")) {
            out.put("fuse", out.get("Fuse"));
            out.remove("Fuse");
        }
        if (type == EntityType.VILLAGER && org.kylebeep.legacyconnector.core.OldNbt.contains(out, "Profession", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) {
            int job = out.getIntOr("Profession", 0);
            CompoundTag data = new CompoundTag();
            data.putString("profession", "minecraft:" + (job < 0 || job >= PROFESSIONS.length ? "none" : PROFESSIONS[job]));
            data.putString("type", "minecraft:plains");
            data.putInt("level", 1);
            out.put("VillagerData", data);
            out.remove("Profession");
        }
        list(out, "Attributes", "attributes", SpawnerEntities1710::attribute);
        list(out, "ActiveEffects", "active_effects", SpawnerEntities1710::effect);
        return out;
    }

    /** The kinds of one mob that are entities of their own since. */
    private static EntityType<?> kind(EntityType<?> type, CompoundTag data) {
        if (type == EntityType.SKELETON && data.getByteOr("SkeletonType", (byte) 0) == 1) return EntityType.WITHER_SKELETON;
        if (type == EntityType.ZOMBIE && data.getBooleanOr("IsVillager", false)) return EntityType.ZOMBIE_VILLAGER;
        if (type != EntityType.HORSE) return type;
        return switch (data.getIntOr("Type", 0)) {
            case 1 -> EntityType.DONKEY;
            case 2 -> EntityType.MULE;
            case 3 -> EntityType.ZOMBIE_HORSE;
            case 4 -> EntityType.SKELETON_HORSE;
            default -> type;
        };
    }

    private static void list(CompoundTag entity, String old, String now, UnaryOperator<CompoundTag> form) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(entity, old, Tag.TAG_LIST)) return;
        ListTag from = org.kylebeep.legacyconnector.core.OldNbt.list(entity, old, Tag.TAG_COMPOUND), to = org.kylebeep.legacyconnector.core.OldNbt.list(entity, now, Tag.TAG_COMPOUND).copy();
        for (int i = 0; i < from.size(); i++) {
            CompoundTag made = form.apply(from.getCompoundOrEmpty(i));
            if (made != null) to.add(made);
        }
        entity.remove(old);
        entity.put(now, to);
    }

    private static CompoundTag item(CompoundTag old) {
        ItemStack stack = old.isEmpty() ? null : ItemStack.loadItemStackFromNBT(new NBTTagCompound(old.copy()));
        var modern = stack == null ? null : ItemStack.mcc$toModern(stack);
        return modern == null || modern.isEmpty() ? new CompoundTag() : (CompoundTag) org.kylebeep.legacyconnector.core.OldStacks.save(modern, MigrateContext.registries());
    }

    private static CompoundTag attribute(CompoundTag old) {
        var attribute = SharedMonsterAttributes.mcc$modern(new RangedAttribute(old.getStringOr("Name", ""), 0.0D, 0.0D, Double.MAX_VALUE));
        if (attribute == null) return null;
        CompoundTag out = new CompoundTag();
        out.putString("id", attribute.unwrapKey().orElseThrow().identifier().toString());
        out.putDouble("base", old.getDoubleOr("Base", 0.0));
        ListTag modifiers = new ListTag();
        for (Tag t : org.kylebeep.legacyconnector.core.OldNbt.list(old, "Modifiers", Tag.TAG_COMPOUND)) {
            int operation = ((CompoundTag) t).getIntOr("Operation", 0);
            if (operation < 0 || operation > 2) continue; // no such modifier can be made
            modifiers.add(SharedMonsterAttributes.readAttributeModifierFromNBT(new NBTTagCompound((CompoundTag) t)).mcc$modern().save());
        }
        if (!modifiers.isEmpty()) out.put("modifiers", modifiers);
        return out;
    }

    private static CompoundTag effect(CompoundTag old) {
        PotionEffect effect = PotionEffect.readCustomPotionEffectFromNBT(new NBTTagCompound(old));
        var modern = effect == null ? null : effect.mcc$modern();
        return modern == null ? null : (CompoundTag) modern.save();
    }
}
