package legacyconnector.v1_7_10.net.minecraft.item;

/**
 * Generated shell of the 1.7.10 class {@code net.minecraft.item.ItemPotion}: correct type hierarchy for {@code instanceof} checks and
 * subclassing, legacy constructors, inherited default behaviour. Vanilla-specific logic is not ported yet.
 * Regenerate with tools/gen_vanilla_shims.py; replace with a hand-written class to add behaviour.
 */
public class ItemPotion extends legacyconnector.v1_7_10.net.minecraft.item.Item {
    public ItemPotion(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaInfo info) {
        super(info);
    }

    public static boolean isSplash(int meta) {
        return (meta & 16384) != 0;
    }

    /** {@code field_77836_a}: effects per potion value, as the brewing tables give them. */
    private java.util.HashMap effectCache = new java.util.HashMap();

    /** The effects of a potion value (the 1.7.10 brewing tables of {@code PotionHelper}); null when it has none. */
    @SuppressWarnings("unchecked")
    public java.util.List<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect> getEffects(int meta) {
        synchronized (effectCache) {
            Object cached = effectCache.get(meta);
            if (cached == null && !effectCache.containsKey(meta)) {
                cached = legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper.getPotionEffects(meta, false);
                effectCache.put(meta, cached);
            }
            return (java.util.List<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect>) cached;
        }
    }

    /** The liquid colour of a potion value. */
    public int getColorFromDamage(int meta) {
        return legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper.func_77915_a(meta, false);
    }

    /** Pass 0 is the liquid (the potion's colour), pass 1 the bottle (untinted). Modern potions are tinted by their contents. */
    public int getColorFromItemStack(ItemStack stack, int pass) {
        if (pass > 0) return 16777215;
        // (a mod's own potion says its colour by its damage, whatever a modern component would)
        var contents = stack == null || mcc$vanilla == null ? null : ItemStack.mcc$toModern(stack).get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        if (contents != null) return contents.getColor() & 0xFFFFFF;
        return getColorFromDamage(stack == null ? 0 : stack.getItemDamage());
    }

    /** Whether the potion value has an instant effect (healing, harming). */
    public boolean isEffectInstant(int meta) {
        java.util.List<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect> effects = getEffects(meta);
        if (effects == null) return false;
        for (var effect : effects) {
            var types = legacyconnector.v1_7_10.net.minecraft.potion.Potion.potionTypes;
            int id = effect.getPotionID();
            var potion = id >= 0 && id < types.length ? types[id] : null;
            if (potion != null && potion.isInstant()) return true;
        }
        return false;
    }

    /** Vanilla's potion icons by their short names ("bottle_drinkable", "bottle_splash", "overlay"); null for others. */
    public static legacyconnector.v1_7_10.net.minecraft.util.IIcon func_94589_d(String name) {
        String texture = switch (name) {
            case "bottle_drinkable" -> "potion_bottle_drinkable";
            case "bottle_splash" -> "potion_bottle_splash";
            case "overlay" -> "potion_overlay";
            default -> null;
        };
        return texture == null ? null : IconHolder.ICONS.mcc$vanillaIcon(texture);
    }

    private static final class IconHolder {
        static final legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap ICONS =
                new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(1, "textures/items");
    }

    protected ItemPotion() {
        super();
        setMaxStackSize(1);
        setHasSubtypes(true);
        setMaxDamage(0);
        setCreativeTab(legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.tabBrewing);
    }

    private legacyconnector.v1_7_10.net.minecraft.util.IIcon mcc$drinkable, mcc$splash, mcc$liquid;

    /** A mod's potion: {@code <name>_bottle_drinkable}, {@code <name>_bottle_splash} and the liquid {@code <name>_overlay} (1.5.2: vanilla's three). */
    @Override
    public void registerIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister register) {
        if (mcc$vanilla != null) {
            super.registerIcons(register);
            return;
        }
        mcc$drinkable = register.registerIcon(org.kylebeep.legacyconnector.v1_7_10.Assets1710.partIcon(this, getIconString(), "_bottle_drinkable", "potion_bottle_drinkable"));
        mcc$splash = register.registerIcon(org.kylebeep.legacyconnector.v1_7_10.Assets1710.partIcon(this, getIconString(), "_bottle_splash", "potion_bottle_splash"));
        mcc$liquid = register.registerIcon(org.kylebeep.legacyconnector.v1_7_10.Assets1710.partIcon(this, getIconString(), "_overlay", "potion_overlay"));
    }

    @Override
    public boolean requiresMultipleRenderPasses() {
        return mcc$drinkable != null || mcc$vanillaShell() || super.requiresMultipleRenderPasses();
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIconFromDamage(int damage) {
        // vanilla's potion: the bottle, never the liquid (the modern model's first layer)
        if (mcc$vanilla != null && iconIndex < 0 && net.neoforged.fml.loading.FMLEnvironment.dist.isClient())
            return func_94589_d(isSplash(damage) ? "bottle_splash" : "bottle_drinkable");
        if (mcc$drinkable == null || iconIndex >= 0) return super.getIconFromDamage(damage);
        return isSplash(damage) ? mcc$splash : mcc$drinkable;
    }

    /** The first pass is the liquid, which {@link #getColorFromItemStack} tints, the second the bottle. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.util.IIcon getIconFromDamageForRenderPass(int damage, int pass) {
        if (pass == 0 && iconIndex < 0) {
            if (mcc$liquid != null) return mcc$liquid;
            if (mcc$vanilla != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return func_94589_d("overlay");
        }
        return pass > 0 && mcc$vanilla != null ? getIconFromDamage(damage) : super.getIconFromDamageForRenderPass(damage, pass);
    }

    /** {@code field_77835_b}: one potion value per distinct effect list, in 1.7.10's order. */
    private static final java.util.Map<java.util.List<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect>, Integer> mcc$subPotions =
            new java.util.LinkedHashMap<>();

    /**
     * 1.7.10's listing: the water bottle, then one drinkable or splash value per distinct effect list the brewing tables give (every
     * modern potion is one item, so the generic vanilla listing found only the water bottle).
     */
    @Override
    @SuppressWarnings("unchecked")
    public void getSubItems(Item item, legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs tab, java.util.List list) {
        list.add(new ItemStack(item, 1, 0));
        synchronized (mcc$subPotions) {
            if (mcc$subPotions.isEmpty()) {
                for (int i = 0; i <= 15; i++) {
                    for (int splash = 0; splash <= 1; splash++) {
                        int base = splash == 0 ? i | 8192 : i | 16384;
                        for (int variant = 0; variant <= 2; variant++) {
                            int meta = variant == 0 ? base : variant == 1 ? base | 32 : base | 64;
                            var effects = legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper.getPotionEffects(meta, false);
                            if (effects != null && !effects.isEmpty()) mcc$subPotions.put(effects, meta);
                        }
                    }
                }
            }
            for (int meta : mcc$subPotions.values()) list.add(new ItemStack(item, 1, meta));
        }
    }

    /**
     * The effects of a potion stack: its {@code CustomPotionEffects} tag, a modern potion's contents, or else the effects of its
     * damage value.
     */
    public java.util.List<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect> getEffects(ItemStack stack) {
        if (stack == null) return null;
        if (stack.hasTagCompound() && stack.getTagCompound().hasKey("CustomPotionEffects", 9)) {
            java.util.List<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect> out = new java.util.ArrayList<>();
            var list = stack.getTagCompound().getTagList("CustomPotionEffects", 10);
            for (int i = 0; i < list.tagCount(); ++i) {
                var effect = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.readCustomPotionEffectFromNBT(list.getCompoundTagAt(i));
                if (effect != null) out.add(effect);
            }
            return out;
        }
        var contents = ItemStack.mcc$toModern(stack).get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
        // by the damage value, as 1.7.10 (a splash potion lasts three quarters of the time there); a potion that has none is asked itself
        if (contents == null || contents.customEffects().isEmpty()) {
            var byDamage = getEffects(stack.getItemDamage());
            if (byDamage != null && !byDamage.isEmpty()) return byDamage;
        }
        if (contents != null && contents.hasEffects()) {
            java.util.List<legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect> out = new java.util.ArrayList<>();
            for (var instance : contents.getAllEffects()) out.add(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(instance));
            return out;
        }
        return getEffects(stack.getItemDamage());
    }

    // ------------------------------------------------------------------ what a mod's potion inherits; the game's potion is asked in its modern item

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return mcc$vanilla != null ? super.getMaxItemUseDuration(stack) : 32;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return mcc$vanilla != null ? super.getItemUseAction(stack) : EnumAction.drink;
    }

    /** A splash value is thrown, any other is drunk. */
    @Override
    public ItemStack onItemRightClick(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$vanilla != null) return super.onItemRightClick(stack, world, player);
        if (!isSplash(stack.getItemDamage())) {
            player.setItemInUse(stack, getMaxItemUseDuration(stack));
            return stack;
        }
        if (!mcc$creative(player)) stack.mcc$setCount(stack.mcc$count() - 1);
        world.playSoundAtEntity(player, "random.bow", 0.5F, 0.4F / (itemRand.nextFloat() * 0.4F + 0.8F));
        if (!world.isRemote) world.spawnEntityInWorld(new legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityPotion(world, player, stack));
        return stack;
    }

    /** Drunk: its effects, and an empty bottle. */
    @Override
    public ItemStack onEaten(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.world.World world, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        if (mcc$vanilla != null) return super.onEaten(stack, world, player);
        boolean creative = mcc$creative(player);
        if (!creative) stack.mcc$setCount(stack.mcc$count() - 1);
        if (!world.isRemote) {
            var effects = getEffects(stack);
            if (effects != null) for (var effect : effects) player.addPotionEffect(new legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect(effect));
        }
        if (!creative) {
            if (stack.mcc$count() <= 0) return new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.glass_bottle);
            player.inventory.addItemStackToInventory(new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.glass_bottle));
        }
        return stack;
    }

    private static boolean mcc$creative(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
        return legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities);
    }

    @Override
    public boolean onItemUse(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ) {
        return mcc$vanilla != null && super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    /** Potions with effects shimmer. */
    @Override
    public boolean hasEffect(ItemStack stack) {
        if (mcc$vanilla != null) return super.hasEffect(stack);
        var effects = getEffects(stack);
        return effects != null && !effects.isEmpty();
    }

    private static String mcc$text(String key) {
        return legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal(key).trim();
    }

    /** Named after its first effect; without effects after how its liquid looks. */
    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        if (mcc$vanilla != null || stack == null) return super.getItemStackDisplayName(stack);
        if (stack.getItemDamage() == 0) return mcc$text("item.emptyPotion.name");
        String prefix = isSplash(stack.getItemDamage()) ? mcc$text("potion.prefix.grenade") + " " : "";
        var effects = legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem.getEffects(stack);
        if (effects != null && !effects.isEmpty()) return prefix + mcc$text(effects.get(0).getEffectName() + ".postfix");
        return mcc$text(legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper.func_77905_c(stack.getItemDamage())) + " " + super.getItemStackDisplayName(stack);
    }

    /** Its effects with their strength and time, and below what they change. */
    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void addInformation(ItemStack stack, legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player, java.util.List tooltip, boolean advanced) {
        if (mcc$vanilla != null) {
            super.addInformation(stack, player, tooltip, advanced);
            return;
        }
        if (stack.getItemDamage() == 0) return;
        var effects = legacyconnector.v1_7_10.net.minecraft.init.Items.potionitem.getEffects(stack);
        if (effects == null || effects.isEmpty()) {
            tooltip.add(legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.GRAY + mcc$text("potion.empty"));
            return;
        }
        java.util.List<String> changes = new java.util.ArrayList<>();
        for (var effect : effects) {
            var potion = legacyconnector.v1_7_10.net.minecraft.potion.Potion.potionTypes[effect.getPotionID()];
            if (potion == null) continue;
            for (var change : potion.func_111186_k().entrySet()) {
                var modifier = change.getValue();
                double amount = potion.func_111183_a(effect.getAmplifier(), modifier);
                int operation = modifier.getOperation();
                if (amount == 0.0D) continue;
                double shown = Math.abs(operation == 1 || operation == 2 ? amount * 100.0D : amount);
                changes.add((amount > 0.0D ? legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.BLUE
                        : legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.RED)
                        + legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocalFormatted(
                                "attribute.modifier." + (amount > 0.0D ? "plus." : "take.") + operation, ItemStack.field_111284_a.format(shown),
                                legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal("attribute.name." + change.getKey().getAttributeUnlocalizedName())));
            }
            String line = mcc$text(effect.getEffectName());
            if (effect.getAmplifier() > 0) line += " " + mcc$text("potion.potency." + effect.getAmplifier());
            if (effect.getDuration() > 20) line += " (" + legacyconnector.v1_7_10.net.minecraft.potion.Potion.getDurationString(effect) + ")";
            tooltip.add((potion.isBadEffect() ? legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.RED
                    : legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.GRAY) + line);
        }
        if (changes.isEmpty()) return;
        tooltip.add("");
        tooltip.add(legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.DARK_PURPLE
                + legacyconnector.v1_7_10.net.minecraft.util.StatCollector.translateToLocal("potion.effects.whenDrank"));
        tooltip.addAll(changes);
    }
}
