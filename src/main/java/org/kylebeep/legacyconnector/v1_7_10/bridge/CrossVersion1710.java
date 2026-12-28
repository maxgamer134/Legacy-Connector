package org.kylebeep.legacyconnector.v1_7_10.bridge;

import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.crossversion.CrossImc;
import org.kylebeep.legacyconnector.core.crossversion.CrossMaterials;
import org.kylebeep.legacyconnector.core.crossversion.CrossOreDict;
import org.kylebeep.legacyconnector.core.crossversion.CrossVersion;

/** The 1.7.10 family's game objects for {@link CrossVersion} (1.2.5 to 1.6.4 mods use the same classes). */
public final class CrossVersion1710 {
    private static final String F = "1.7.10";

    private CrossVersion1710() {}

    public static void install() {
        materials();
        CrossVersion.registerEvents(F, new CrossVersion.Events() {
            @Override
            public Class<?> base() {
                return legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.class;
            }

            @Override
            public boolean post(Object event) {
                return legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post((legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event) event);
            }

            @Override
            public Object carrier(Object foreign, java.util.function.Predicate<Object> home) {
                return new CrossEvent1710(foreign, home);
            }
        });
        CrossVersion.register(F, "itemstack", legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, net.minecraft.world.item.ItemStack.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.item.ItemStack) o).mcc$modern(),
                o -> legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(modernStack(o)));
        // 1.7.10 behaviours reach other versions' dispenser registries (a 1.12.2 add-on's behaviour extending 1.7.10 Botania's), and another
        // version's behaviour reaches 1.7.10 code as a 1.7.10 one running the modern behaviour
        CrossVersion.register(F, "dispenser", legacyconnector.v1_7_10.net.minecraft.dispenser.IBehaviorDispenseItem.class,
                net.minecraft.core.dispenser.DispenseItemBehavior.class,
                o -> DispenserBridge.toModern((legacyconnector.v1_7_10.net.minecraft.dispenser.IBehaviorDispenseItem) o),
                o -> DispenserBridge.fromModern((net.minecraft.core.dispenser.DispenseItemBehavior) o));
        CrossVersion.registerHybridHost(F, new Hybrids1710());
        CrossVersion.registerNames(F, (namespace, path, damage) -> {
            var item = ItemBridge.byLooseName(namespace, path);
            return item == null ? null : ItemBridge.toModern(item, 1, damage);
        });
        CrossVersion.register(F, "item", legacyconnector.v1_7_10.net.minecraft.item.Item.class, net.minecraft.world.item.Item.class,
                o -> ItemBridge.toModern((legacyconnector.v1_7_10.net.minecraft.item.Item) o, 1, 0).getItem(),
                o -> {
                    var s = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(modernStack(o));
                    return s == null ? null : s.getItem();
                });
        CrossVersion.register(F, "block", legacyconnector.v1_7_10.net.minecraft.block.Block.class, net.minecraft.world.level.block.Block.class,
                o -> BlockBridge.modernBlock((legacyconnector.v1_7_10.net.minecraft.block.Block) o),
                o -> BlockBridge.legacyBlock(state(o)));
        CrossVersion.register(F, "world", legacyconnector.v1_7_10.net.minecraft.world.World.class, net.minecraft.world.level.Level.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.world.World) o).mcc$levelObject(),
                o -> legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap((LevelAccessor) o));
        CrossVersion.register(F, "entity", legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, net.minecraft.world.entity.Entity.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.entity.Entity) o).mcc$entity,
                o -> EntityBridge.wrap((net.minecraft.world.entity.Entity) o));
        // a thrown entity (another version's code casts a burst or projectile of this version's mods to its own EntityThrowable)
        CrossVersion.register(F, "throwable", legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable.class, net.minecraft.world.entity.Entity.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.entity.Entity) o).mcc$entity,
                o -> EntityBridge.wrap((net.minecraft.world.entity.Entity) o) instanceof legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityThrowable t ? t : null);
        CrossVersion.register(F, "nbt", legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound.class, net.minecraft.nbt.CompoundTag.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound) o).mcc$modern(),
                o -> new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound((net.minecraft.nbt.CompoundTag) o));
        CrossVersion.register(F, "fluidstack", legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack.class, net.neoforged.neoforge.fluids.FluidStack.class,
                o -> FluidBridge.toModern((legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack) o),
                o -> FluidBridge.fromModern((net.neoforged.neoforge.fluids.FluidStack) o));
        CrossVersion.register(F, "tileentity", legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity.class, net.minecraft.world.level.block.entity.BlockEntity.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity) o).mcc$host,
                o -> TileEntityBridge.viewOf((net.minecraft.world.level.block.entity.BlockEntity) o));
        CrossVersion.registerStates(F, new CrossVersion.States() {
            @Override
            public int meta(Object modernState) {
                return BlockBridge.legacyMeta((BlockState) modernState);
            }

            @Override
            public Object modern(Object block, int meta) {
                return BlockBridge.toModern((legacyconnector.v1_7_10.net.minecraft.block.Block) block, meta);
            }

            @Override
            public boolean owns(net.minecraft.world.level.block.Block modern) {
                return modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
            }

            @Override
            public boolean owns(net.minecraft.world.item.Item modern) {
                return modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;
            }

            @Override
            public boolean hasSubtypes(net.minecraft.world.item.Item modern) {
                return modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder h
                        && h.legacyItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.Item item && item.getHasSubtypes();
            }

            @Override
            public int damage(net.minecraft.world.item.ItemStack modern) {
                var s = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(modern);
                return s == null ? 0 : s.getItemDamage();
            }

            @Override
            public net.minecraft.world.item.ItemStack withDamage(net.minecraft.world.item.ItemStack modern, int damage) {
                var s = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(modern);
                if (s == null || s.getItem() == null) return modern;
                var out = ItemBridge.toModern(s.getItem(), modern.getCount(), damage);
                var data = modern.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
                if (data != null) out.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, data);
                var name = modern.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
                if (name != null) out.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, name);
                for (String key : EnchantmentTags.KEYS) if (EnchantmentTags.of(modern, key) != null) out.set(EnchantmentTags.type(key), EnchantmentTags.of(modern, key));
                return out;
            }
        });
        installMoved();
        installShared();
    }

    /** Types 1.8 moved, renamed or split; they meet their 1.12.2 successors in the modern type. */
    private static void installMoved() {
        CrossVersion.register(F, "blockpos", legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates.class, net.minecraft.core.BlockPos.class,
                o -> {
                    var c = (legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates) o;
                    return new net.minecraft.core.BlockPos(c.posX, c.posY, c.posZ);
                },
                o -> {
                    var p = (net.minecraft.core.BlockPos) o;
                    return new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(p.getX(), p.getY(), p.getZ());
                });
        CrossVersion.register(F, "vec3", legacyconnector.v1_7_10.net.minecraft.util.Vec3.class, net.minecraft.world.phys.Vec3.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.util.Vec3) o).mcc$modern(),
                o -> vec((net.minecraft.world.phys.Vec3) o));
        CrossVersion.register(F, "aabb", legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.class, net.minecraft.world.phys.AABB.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB) o).mcc$modern(),
                o -> legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.mcc$of((net.minecraft.world.phys.AABB) o));
        CrossVersion.register(F, "facing", legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class, net.minecraft.core.Direction.class,
                o -> ((legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection) o).mcc$modern(),
                o -> legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.mcc$of((net.minecraft.core.Direction) o));
        CrossVersion.register(F, "location", legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation.class, net.minecraft.resources.Identifier.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation) o).mcc$modern(),
                o -> {
                    var r = (net.minecraft.resources.Identifier) o;
                    return new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation(r.getNamespace(), r.getPath());
                });
        // 1.12 replaced achievements with advancements: an advancement id handed to a 1.7.10 API that takes an achievement (1.12.2 Botania's
        // RelicLexiconEntry over 1.7.10's RLexiconEntry) is an achievement unlocked with that advancement
        CrossVersion.register(F, "achievement", legacyconnector.v1_7_10.net.minecraft.stats.Achievement.class, net.minecraft.resources.Identifier.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.stats.Achievement) o).mcc$advancement,
                o -> Achievements1710.ofAdvancement((net.minecraft.resources.Identifier) o));
        CrossVersion.register(F, "potioneffect", legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.class, net.minecraft.world.effect.MobEffectInstance.class,
                o -> ((legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect) o).mcc$modern(),
                o -> legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrapAny((net.minecraft.world.effect.MobEffectInstance) o));
        CrossVersion.register(F, "hit", legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.class, net.minecraft.world.phys.HitResult.class,
                CrossVersion1710::hit, o -> hit((net.minecraft.world.phys.HitResult) o));
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) Client.install();
    }

    private static legacyconnector.v1_7_10.net.minecraft.util.Vec3 vec(net.minecraft.world.phys.Vec3 v) {
        return legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(v.x, v.y, v.z);
    }

    private static Object hit(Object o) {
        var h = (legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition) o;
        var at = h.hitVec == null ? net.minecraft.world.phys.Vec3.ZERO : h.hitVec.mcc$modern();
        if (h.typeOfHit == legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.MovingObjectType.ENTITY && h.entityHit != null && h.entityHit.mcc$entity != null)
            return new net.minecraft.world.phys.EntityHitResult(h.entityHit.mcc$entity, at);
        var side = h.sideHit < 0 || h.sideHit > 5 ? net.minecraft.core.Direction.UP : net.minecraft.core.Direction.from3DDataValue(h.sideHit);
        var pos = new net.minecraft.core.BlockPos(h.blockX, h.blockY, h.blockZ);
        return h.typeOfHit == legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK
                ? new net.minecraft.world.phys.BlockHitResult(at, side, pos, false) : net.minecraft.world.phys.BlockHitResult.miss(at, side, pos);
    }

    private static Object hit(net.minecraft.world.phys.HitResult hit) {
        if (hit instanceof net.minecraft.world.phys.EntityHitResult e)
            return new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(EntityBridge.wrap(e.getEntity()), vec(e.getLocation()));
        if (hit instanceof net.minecraft.world.phys.BlockHitResult b) {
            var p = b.getBlockPos();
            return new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(p.getX(), p.getY(), p.getZ(), b.getDirection().get3DDataValue(), vec(b.getLocation()),
                    b.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK);
        }
        return null;
    }

    /** Icons exist only where there is an atlas. */
    private static final class Client {
        static void install() {
            CrossVersion.register(F, "sprite", legacyconnector.v1_7_10.net.minecraft.util.IIcon.class, net.minecraft.client.renderer.texture.TextureAtlasSprite.class,
                    o -> {
                        String name = ((legacyconnector.v1_7_10.net.minecraft.util.IIcon) o).mcc$modernName();
                        var id = name == null ? null : net.minecraft.resources.Identifier.tryParse(name);
                        return id == null ? null : net.minecraft.client.Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS).apply(id);
                    },
                    o -> legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite.makeAtlasSprite(
                            ((net.minecraft.client.renderer.texture.TextureAtlasSprite) o).contents().name().toString()));
        }
    }

    // ---- shared ore dictionary (CrossOreDict) and inter-mod messages (CrossImc) ----

    private static void installShared() {
        CrossOreDict.register(F, () -> org.kylebeep.legacyconnector.core.LegacyMods.hasFamily(F), legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary::mcc$registrations, o -> {
            var s = (legacyconnector.v1_7_10.net.minecraft.item.ItemStack) o;
            if (s.getItem() == null) return null;
            boolean wildcard = s.getItemDamage() == WILDCARD;
            return new CrossOreDict.Entry(ItemBridge.toModern(s.getItem(), 1, wildcard ? 0 : s.getItemDamage()), wildcard);
        });
        CrossImc.register(F, legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms::mcc$receive);
    }

    private static final int WILDCARD = legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary.WILDCARD_VALUE;

    private record Foreign(java.util.List<CrossOreDict.Entry> of, java.util.List<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> stacks) {}

    /**
     * The other versions' registrations as 1.7.10 stacks, by ore name: made once as long as the registrations are the same, and every lookup gets the
     * same stacks, as 1.7.10's dictionary handed out its own (a mod's recipe asks sixteen dye names for each item it looks at).
     */
    private static final java.util.Map<String, Foreign> FOREIGN = new java.util.concurrent.ConcurrentHashMap<>();

    private static java.util.List<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> foreignStacks(java.util.List<CrossOreDict.Entry> entries) {
        java.util.List<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> out = new java.util.ArrayList<>();
        for (var e : entries) {
            var s = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(e.stack().copy());
            if (s == null || s.getItem() == null) continue;
            if (e.wildcard()) s.setItemDamage(WILDCARD);
            out.add(s);
        }
        return out;
    }

    /** Adds what other versions registered under {@code name} to a 1.7.10 lookup result (as 1.7.10 stacks, none twice). */
    public static void addForeignOres(String name, java.util.List<legacyconnector.v1_7_10.net.minecraft.item.ItemStack> out) {
        if (name == null || !CrossOreDict.shared(F)) return;
        var entries = CrossOreDict.foreign(F, name);
        if (entries.isEmpty()) return;
        java.util.Set<Object> have = new java.util.HashSet<>();
        for (var s : out) if (s != null && s.getItem() != null) have.add(java.util.List.of(s.getItem(), s.getItemDamage()));
        Foreign known = FOREIGN.get(name);
        if (known == null || !known.of.equals(entries)) {
            known = new Foreign(entries, foreignStacks(entries));
            if (known.stacks.size() == entries.size()) FOREIGN.put(name, known); // else one has no 1.7.10 item yet: asked again
        }
        for (var s : known.stacks) {
            if (s.getItem() == null) continue;
            if (have.add(java.util.List.of(s.getItem(), s.getItemDamage()))) out.add(s);
        }
    }

    /** The names other versions registered the item of a 1.7.10 stack under. */
    public static java.util.Set<String> foreignOreNames(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (stack == null || stack.getItem() == null || !CrossOreDict.shared(F)) return java.util.Set.of();
        int damage = stack.getItemDamage();
        var modern = ItemBridge.toModern(stack.getItem(), 1, damage == WILDCARD ? 0 : damage);
        return modern.isEmpty() ? java.util.Set.of() : CrossOreDict.foreignNamesOf(F, modern.getItem());
    }

    /** The names other versions registered. */
    public static java.util.Set<String> foreignOreNames() {
        return CrossOreDict.shared(F) ? CrossOreDict.foreignNames(F) : java.util.Set.of();
    }

    static net.minecraft.world.item.ItemStack modernStack(Object o) {
        if (o instanceof net.minecraft.world.item.ItemStack s) return s;
        if (o instanceof net.minecraft.world.level.ItemLike i) return new net.minecraft.world.item.ItemStack(i);
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    static BlockState state(Object o) {
        if (o instanceof BlockState s) return s;
        return ((net.minecraft.world.level.block.Block) o).defaultBlockState();
    }

    // ---- tool and armor materials, rarities (CrossMaterials) ----

    private static void materials() {
        CrossVersion.register(F, "toolmaterial", legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial.class, CrossMaterials.Tool.class,
                o -> {
                    var m = (legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial) o;
                    return new CrossMaterials.Tool(CrossMaterials.origin(m), m.name(), m.getHarvestLevel(), m.getMaxUses(), m.getEfficiencyOnProperMaterial(),
                            m.getDamageVsEntity(), m.getEnchantability(), m.customCraftingMaterial == null ? null : CrossVersion.modern(m.customCraftingMaterial));
                },
                o -> {
                    var t = (CrossMaterials.Tool) o;
                    var m = (legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial) CrossMaterials.in(F, t.origin(),
                            () -> CrossMaterials.byName(legacyconnector.v1_7_10.net.minecraft.item.Item.ToolMaterial.values(), Enum::name, t.name()),
                            () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addToolMaterial(t.name(), t.harvestLevel(), t.maxUses(),
                                    t.efficiency(), t.damage(), t.enchantability()));
                    if (m != null && m.customCraftingMaterial == null && t.repairItem() != null) m.customCraftingMaterial = repairItem(t.repairItem());
                    return m;
                });
        CrossVersion.register(F, "armormaterial", legacyconnector.v1_7_10.net.minecraft.item.ItemArmor.ArmorMaterial.class, CrossMaterials.Armor.class,
                o -> {
                    var m = (legacyconnector.v1_7_10.net.minecraft.item.ItemArmor.ArmorMaterial) o;
                    int[] reduction = new int[4];
                    for (int i = 0; i < 4; i++) reduction[i] = m.getDamageReductionAmount(i);
                    return new CrossMaterials.Armor(CrossMaterials.origin(m), m.name(), m.getDurability(0) / 11, reduction, m.getEnchantability(), 0.0F,
                            m.customCraftingMaterial == null ? null : CrossVersion.modern(m.customCraftingMaterial));
                },
                o -> {
                    var a = (CrossMaterials.Armor) o;
                    var m = (legacyconnector.v1_7_10.net.minecraft.item.ItemArmor.ArmorMaterial) CrossMaterials.in(F, a.origin(),
                            () -> CrossMaterials.byName(legacyconnector.v1_7_10.net.minecraft.item.ItemArmor.ArmorMaterial.values(), Enum::name, a.name()),
                            () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addArmorMaterial(a.name(), a.durabilityFactor(),
                                    a.reductionHeadFirst().clone(), a.enchantability()));
                    if (m != null && m.customCraftingMaterial == null && a.repairItem() != null) m.customCraftingMaterial = repairItem(a.repairItem());
                    return m;
                });
        CrossVersion.register(F, "rarity", legacyconnector.v1_7_10.net.minecraft.item.EnumRarity.class, CrossMaterials.Rarity.class,
                o -> {
                    var r = (legacyconnector.v1_7_10.net.minecraft.item.EnumRarity) o;
                    return new CrossMaterials.Rarity(CrossMaterials.origin(r), r.name(), r.rarityColor == null ? "WHITE" : r.rarityColor.name(), r.rarityName);
                },
                o -> {
                    var r = (CrossMaterials.Rarity) o;
                    return CrossMaterials.in(F, r.origin(),
                            () -> CrossMaterials.byName(legacyconnector.v1_7_10.net.minecraft.item.EnumRarity.values(), Enum::name, r.name()),
                            () -> legacyconnector.v1_7_10.net.minecraftforge.common.util.EnumHelper.addRarity(r.name(), formatting(r.formatting()), r.displayName()));
                });
    }

    private static legacyconnector.v1_7_10.net.minecraft.item.Item repairItem(Object modernItem) {
        try {
            return (legacyconnector.v1_7_10.net.minecraft.item.Item) CrossVersion.convert(modernItem, legacyconnector.v1_7_10.net.minecraft.item.Item.class);
        } catch (RuntimeException e) {
            return null; // an item this version has no form of: the material has no repair item here
        }
    }

    private static legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting formatting(String name) {
        try {
            return legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.valueOf(name);
        } catch (RuntimeException e) {
            return legacyconnector.v1_7_10.net.minecraft.util.EnumChatFormatting.WHITE;
        }
    }
}
