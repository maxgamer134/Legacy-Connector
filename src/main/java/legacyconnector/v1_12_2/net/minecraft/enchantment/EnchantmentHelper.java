package legacyconnector.v1_12_2.net.minecraft.enchantment;

import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;

/** The enchantments of a stack, read from and written to its {@code ench} list (an enchanted book's {@code StoredEnchantments}). */
public class EnchantmentHelper {
    private static boolean isBook(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.ENCHANTED_BOOK;
    }

    private static NBTTagList list(ItemStack stack) {
        if (isBook(stack)) {
            NBTTagCompound tag = stack.getTagCompound();
            return tag != null ? tag.getTagList("StoredEnchantments", 10) : new NBTTagList();
        }
        return stack.getEnchantmentTagList();
    }

    /** 1.8: the enchantment by numeric id. */
    public static int getEnchantmentLevel(int id, ItemStack stack) {
        Enchantment e = Enchantment.getEnchantmentByID(id);
        return e == null ? 0 : getEnchantmentLevel(e, stack);
    }

    /** 1.8: the highest level of the enchantment with that id on any of the stacks; 0 for no stacks. */
    public static int getMaxEnchantmentLevel(int id, ItemStack[] stacks) {
        if (stacks == null) return 0;
        int max = 0;
        for (ItemStack stack : stacks) {
            // an array of a 1.8 mod has null for an empty place
            if (stack != null) max = Math.max(max, getEnchantmentLevel(id, stack));
        }
        return max;
    }

    public static int getEnchantmentLevel(Enchantment enchantment, ItemStack stack) {
        if (stack.isEmpty() || enchantment == null) return 0;
        int level = mcc$ownLevel(enchantment, stack);
        // coremod hook site (no-op unless listed)
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesResults1122.ENCHANTMENT_LEVEL.listed()
                ? org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesResults1122.legacyLevel(level, enchantment, stack) : level;
    }

    private static int mcc$ownLevel(Enchantment enchantment, ItemStack stack) {
        NBTTagCompound tag = isBook(stack) ? stack.getTagCompound() : null;
        boolean storedList = tag != null && tag.hasKey("StoredEnchantments", 9);
        if (!storedList) {
            int modern = mcc$modernLevel(enchantment, stack);
            if (modern > 0) return modern;
        }
        NBTTagList list = list(stack);
        int id = Enchantment.getEnchantmentID(enchantment);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound e = list.getCompoundTagAt(i);
            if (e.getShort("id") == id) return e.getShort("lvl");
        }
        return 0;
    }

    public static Map<Enchantment, Integer> getEnchantments(ItemStack stack) {
        Map<Enchantment, Integer> out = new LinkedHashMap<>();
        NBTTagList list = list(stack);
        // coremod hook site (no-op unless listed)
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.ENCHANTMENT_LIST.listed()) list = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyEnchantmentList(list, stack);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound e = list.getCompoundTagAt(i);
            Enchantment enchantment = Enchantment.getEnchantmentByID(e.getShort("id"));
            if (enchantment != null) out.put(enchantment, (int) e.getShort("lvl"));
        }
        // coremod hook site (no-op unless listed)
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesResults1122.ENCHANTMENT_MAP.listed()) return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesResults1122.legacyMap(out, stack);
        return out;
    }

    public static void setEnchantments(Map<Enchantment, Integer> enchantments, ItemStack stack) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<Enchantment, Integer> entry : enchantments.entrySet()) {
            if (entry.getKey() == null) continue;
            NBTTagCompound e = new NBTTagCompound();
            e.setShort("id", (short) Enchantment.getEnchantmentID(entry.getKey()));
            e.setShort("lvl", (short) (int) entry.getValue());
            list.appendTag(e);
        }
        if (list.tagCount() == 0) {
            if (stack.hasTagCompound()) stack.getTagCompound().removeTag(isBook(stack) ? "StoredEnchantments" : "ench");
        } else {
            stack.setTagInfo(isBook(stack) ? "StoredEnchantments" : "ench", list);
        }
    }

    /** 1.12 names of vanilla enchantments the modern game renamed. */
    private static final Map<String, String> RENAMED = Map.of("sweeping", "sweeping_edge");

    /**
     * The level of an enchantment on the modern stack a view stands for (modern stacks keep enchantments in a component, not the
     * {@code ench} tag; mod enchantments are data-driven ones of their modern id, see Enchantments1122); 0 for plain stacks.
     */
    private static int mcc$modernLevel(Enchantment enchantment, ItemStack stack) {
        var backing = stack.mcc$backing();
        var name = enchantment.getRegistryName();
        // a stack converted from a modern one without being its view (a slot read through the layer) carries the components along
        var carried = backing == null ? stack.mcc$modernExtra : null;
        if (backing == null && carried == null || name == null) return 0;
        String namespace = "minecraft";
        String path;
        if ("minecraft".equals(name.getNamespace())) {
            path = RENAMED.getOrDefault(name.getPath(), name.getPath());
        } else {
            var id = org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.modernId(name);
            if (id == null) return 0;
            namespace = id.getNamespace();
            path = id.getPath();
        }
        var type = isBook(stack) ? net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS : net.minecraft.core.component.DataComponents.ENCHANTMENTS;
        net.minecraft.world.item.enchantment.ItemEnchantments enchants = null;
        if (backing != null) enchants = backing.get(type);
        else if (carried.getPatch(type) != null) enchants = carried.getPatch(type).orElse(null);
        if (enchants == null) return 0;
        for (var e : enchants.entrySet()) {
            var key = e.getKey().unwrapKey();
            if (key.isPresent() && key.get().identifier().getNamespace().equals(namespace) && key.get().identifier().getPath().equals(path)) return e.getIntValue();
        }
        return 0;
    }

    /** The highest level of the enchantment on the entity's equipment that it applies to. */
    public static int getMaxEnchantmentLevel(Enchantment enchantment, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        if (enchantment == null) return 0;
        int max = 0;
        for (ItemStack s : enchantment.getEntityEquipment(entity)) max = Math.max(max, getEnchantmentLevel(enchantment, s));
        return max;
    }

    /** The plain level of a vanilla enchantment, without what mods' hooks make of the getters below. */
    public static int mcc$level(String name, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return getMaxEnchantmentLevel(Enchantment.getEnchantmentByLocation(name), entity);
    }

    public static int getKnockbackModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return mcc$level("knockback", entity);
    }

    public static int getFireAspectModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return mcc$level("fire_aspect", entity);
    }

    public static int getEfficiencyModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return mcc$level("efficiency", entity);
    }

    public static int getLootingModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return mcc$level("looting", entity);
    }

    public static int getRespirationModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return mcc$level("respiration", entity);
    }

    public static int getDepthStriderModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return mcc$level("depth_strider", entity);
    }

    public static boolean getAquaAffinityModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return mcc$level("aqua_affinity", entity) > 0;
    }

    public static boolean hasFrostWalkerEnchantment(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return mcc$level("frost_walker", entity) > 0;
    }

    public static float getSweepingDamageRatio(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        int i = mcc$level("sweeping", entity);
        return i > 0 ? 1.0F - 1.0F / (float) (i + 1) : 0.0F;
    }

    public static boolean hasBindingCurse(ItemStack stack) {
        return getEnchantmentLevel(Enchantment.getEnchantmentByLocation("binding_curse"), stack) > 0;
    }

    public static boolean hasVanishingCurse(ItemStack stack) {
        return getEnchantmentLevel(Enchantment.getEnchantmentByLocation("vanishing_curse"), stack) > 0;
    }

    /** {@code ItemEnchantedBook.getEnchantedItemStack}: an enchanted book storing the enchantment. */
    public static ItemStack mcc$enchantedBook(EnchantmentData data) {
        ItemStack book = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.ENCHANTED_BOOK);
        Map<Enchantment, Integer> stored = new LinkedHashMap<>();
        stored.put(data.enchantment, data.enchantmentLevel);
        setEnchantments(stored, book);
        return book;
    }

    /** The extra melee damage of the stack's enchantments against a kind of creature. */
    public static float getModifierForCreature(ItemStack stack, legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureAttribute creatureAttribute) {
        float total = 0.0F;
        for (Map.Entry<Enchantment, Integer> e : getEnchantments(stack).entrySet()) {
            if (e.getKey() != null) total += e.getKey().calcDamageByCreature(e.getValue(), creatureAttribute);
        }
        // coremod hook site (no-op unless listed)
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyCreatureDamage(total, stack, creatureAttribute);
    }

    /** The equipment of the entity (held items and armour) whose enchantments react to it being hurt or hurting. */
    private static java.util.List<ItemStack> mcc$equipment(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (var slot : legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.values()) {
            ItemStack s = entity.getItemStackFromSlot(slot);
            if (s != null && !s.isEmpty()) out.add(s);
        }
        return out;
    }

    /**
     * The stack's enchantments for a hook. In the engine's own call ({@code EnchantmentCalls}) vanilla's are left out, 1.21.1 runs theirs from their data,
     * and a failing enchantment does not stop the others.
     */
    private static void mcc$each(ItemStack stack, boolean engine, java.util.function.ObjIntConsumer<Enchantment> hook) {
        if (isBook(stack)) return; // a book in the hand only stores its enchantments
        for (Map.Entry<Enchantment, Integer> e : getEnchantments(stack).entrySet()) {
            Enchantment enchantment = e.getKey();
            if (enchantment == null) continue;
            if (engine) org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.engineCall(enchantment, () -> hook.accept(enchantment, e.getValue()));
            else hook.accept(enchantment, e.getValue());
        }
    }

    /**
     * Thorns-like enchantments of the hurt entity's equipment answer the attacker ({@code Enchantment.onUserHurt}). Each piece answers once: 1.12.2 asked
     * the hurt entity's main hand a second time when the attacker was a player, on top of the whole equipment.
     */
    public static void applyThornEnchantments(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase user, legacyconnector.v1_12_2.net.minecraft.entity.Entity attacker) {
        if (user == null) return;
        boolean engine = org.kylebeep.legacyconnector.core.EnchantmentCalls.take(user);
        for (ItemStack stack : mcc$equipment(user)) mcc$each(stack, engine, (e, level) -> e.onUserHurt(user, attacker, level));
    }

    /** Bane-of-arthropods-like enchantments of the attacker's equipment act on the target ({@code Enchantment.onEntityDamaged}), each piece once. */
    public static void applyArthropodEnchantments(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase user, legacyconnector.v1_12_2.net.minecraft.entity.Entity target) {
        if (user == null) return;
        boolean engine = org.kylebeep.legacyconnector.core.EnchantmentCalls.take(user);
        for (ItemStack stack : mcc$equipment(user)) mcc$each(stack, engine, (e, level) -> e.onEntityDamaged(user, target, level));
    }

    /**
     * The total protection the entity's armour gives against a damage source ({@code Enchantment.calcModifierDamage}), capped as vanilla does at the caller.
     * In the engine's call the points of 1.8.9 mods' enchantments are rolled, as 1.8.9 did.
     */
    public static int getEnchantmentModifierDamage(Iterable<ItemStack> stacks, legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        boolean engine = org.kylebeep.legacyconnector.core.EnchantmentCalls.take(stacks);
        int[] total = new int[2];
        for (ItemStack stack : stacks) {
            mcc$each(stack, engine, (e, level) -> {
                int points = e.calcModifierDamage(level, source);
                total[engine && org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122.rolledProtection(e) ? 1 : 0] += points;
            });
        }
        // the engine's result goes through the coremod site of the modern method
        if (engine) return total[0] + (total[1] > 0 ? org.kylebeep.legacyconnector.core.EnchantmentCalls.roll(total[1], java.util.concurrent.ThreadLocalRandom.current()::nextInt) : total[1]);
        // coremod hook site (no-op unless listed)
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyProtection(total[0], stacks, source);
    }

    /** A random piece of the entity's equipment carrying the enchantment (EMPTY when none does). */
    public static ItemStack getEnchantedItem(Enchantment enchantment, legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        if (enchantment == null) return ItemStack.EMPTY;
        java.util.List<ItemStack> list = enchantment.getEntityEquipment(entity);
        if (list.isEmpty()) return ItemStack.EMPTY;
        java.util.List<ItemStack> with = new java.util.ArrayList<>();
        for (ItemStack s : list) if (!s.isEmpty() && getEnchantmentLevel(enchantment, s) > 0) with.add(s);
        return with.isEmpty() ? ItemStack.EMPTY : with.get(entity.getRNG().nextInt(with.size()));
    }

    public static int getFishingSpeedBonus(ItemStack stack) {
        return getEnchantmentLevel(Enchantment.getEnchantmentByLocation("lure"), stack);
    }

    public static int getFishingLuckBonus(ItemStack stack) {
        return getEnchantmentLevel(Enchantment.getEnchantmentByLocation("luck_of_the_sea"), stack);
    }

    /** The enchanting table level offered in a row (0, 1, 2) for a bookshelf power, as 1.12 rolled it. */
    public static int calcItemStackEnchantability(java.util.Random rand, int enchantNum, int power, ItemStack stack) {
        int enchantability = stack.getItem().getItemEnchantability(stack);
        if (enchantability <= 0) return 0;
        if (power > 15) power = 15;
        int j = rand.nextInt(8) + 1 + (power >> 1) + rand.nextInt(power + 1);
        if (enchantNum == 0) return Math.max(j / 3, 1);
        return enchantNum == 1 ? j * 2 / 3 + 1 : Math.max(j, power * 2);
    }

    /** Enchants the stack as the enchanting table would at a level (a book becomes an enchanted book). */
    public static ItemStack addRandomEnchantment(java.util.Random random, ItemStack stack, int level, boolean allowTreasure) {
        java.util.List<EnchantmentData> list = buildEnchantmentList(random, stack, level, allowTreasure);
        boolean book = stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.BOOK;
        if (book) {
            stack = new ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.ENCHANTED_BOOK);
            Map<Enchantment, Integer> stored = new LinkedHashMap<>();
            for (EnchantmentData d : list) stored.put(d.enchantment, d.enchantmentLevel);
            setEnchantments(stored, stack);
        } else {
            for (EnchantmentData d : list) stack.addEnchantment(d.enchantment, d.enchantmentLevel);
        }
        return stack;
    }

    /** The enchantments the enchanting table would roll for the stack at a level. */
    public static java.util.List<EnchantmentData> buildEnchantmentList(java.util.Random randomIn, ItemStack itemStackIn, int level, boolean allowTreasure) {
        java.util.List<EnchantmentData> list = new java.util.ArrayList<>();
        int enchantability = itemStackIn.getItem().getItemEnchantability(itemStackIn);
        if (enchantability <= 0) return list;
        level = level + 1 + randomIn.nextInt(enchantability / 4 + 1) + randomIn.nextInt(enchantability / 4 + 1);
        float f = (randomIn.nextFloat() + randomIn.nextFloat() - 1.0F) * 0.15F;
        level = Math.max(1, Math.round((float) level + (float) level * f));
        java.util.List<EnchantmentData> candidates = getEnchantmentDatas(level, itemStackIn, allowTreasure);
        if (!candidates.isEmpty()) {
            list.add(legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom.getRandomItem(randomIn, candidates));
            while (randomIn.nextInt(50) <= level) {
                removeIncompatible(candidates, list.get(list.size() - 1));
                if (candidates.isEmpty()) break;
                list.add(legacyconnector.v1_12_2.net.minecraft.util.WeightedRandom.getRandomItem(randomIn, candidates));
                level /= 2;
            }
        }
        return list;
    }

    public static void removeIncompatible(java.util.List<EnchantmentData> list, EnchantmentData data) {
        // coremod hook site (no-op unless listed)
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyRemoveIncompatible(list, data)) return;
        list.removeIf(e -> !data.enchantment.isCompatibleWith(e.enchantment));
    }

    /** Every enchantment (at the highest fitting level) the table may put on the stack at a level. */
    public static java.util.List<EnchantmentData> getEnchantmentDatas(int level, ItemStack stack, boolean allowTreasure) {
        // coremod hook site (no-op unless listed)
        java.util.List<EnchantmentData> hooked = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.legacyTableCandidates(level, stack, allowTreasure);
        if (hooked != null) return hooked;
        java.util.List<EnchantmentData> list = new java.util.ArrayList<>();
        boolean book = stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.BOOK;
        Enchantment.getEnchantmentByID(0); // vanilla constants registered
        for (Enchantment enchantment : Enchantment.REGISTRY) {
            if (enchantment == null || enchantment.isTreasureEnchantment() && !allowTreasure) continue;
            if (!enchantment.canApplyAtEnchantingTable(stack) && !(book && enchantment.isAllowedOnBooks())) continue;
            for (int i = enchantment.getMaxLevel(); i > enchantment.getMinLevel() - 1; --i) {
                if (level >= enchantment.getMinEnchantability(i) && level <= enchantment.getMaxEnchantability(i)) {
                    list.add(new EnchantmentData(enchantment, i));
                    break;
                }
            }
        }
        return list;
    }

    // ------------------------------------------------------------------ 1.8 forms: the tool in the hand

    public static boolean getSilkTouchModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return entity != null && getEnchantmentLevel(Enchantment.getEnchantmentByLocation("silk_touch"), entity.getHeldItemMainhand()) > 0;
    }

    public static int getFortuneModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase entity) {
        return entity == null ? 0 : getEnchantmentLevel(Enchantment.getEnchantmentByLocation("fortune"), entity.getHeldItemMainhand());
    }

    public static ItemStack addRandomEnchantment(java.util.Random random, ItemStack stack, int level) {
        return addRandomEnchantment(random, stack, level, false);
    }

    public static int getEnchantmentModifierDamage(ItemStack[] stacks, legacyconnector.v1_12_2.net.minecraft.util.DamageSource source) {
        java.util.List<ItemStack> all = new java.util.ArrayList<>();
        for (ItemStack s : stacks) if (s != null && !s.isEmpty()) all.add(s);
        return getEnchantmentModifierDamage(all, source);
    }

    /** 1.8: asked with the player. */
    public static int getLuckOfSeaModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase player) {
        return getFishingLuckBonus(player.getHeldItemMainhand());
    }

    /** 1.8: asked with the player. */
    public static int getLureModifier(legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase player) {
        return getFishingSpeedBonus(player.getHeldItemMainhand());
    }
}
