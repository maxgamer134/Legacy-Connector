package org.kylebeep.legacyconnector.compat.jade;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.BlockHitResult;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaDataAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaEntityAccessor;
import legacyconnector.v1_7_10.mcp.mobius.waila.api.IWailaEntityProvider;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.compat.waila.WailaBridge;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.config.IPluginConfig;

/**
 * Waila -> Jade bridge, Jade half: one block and one entity component that run the legacy Waila providers matching
 * the looked-at legacy block/tile entity/entity and add their lines to Jade's tooltip. Reached from {@link LegacyConnectorJadePlugin}, on a client only.
 */
final class LegacyConnectorJadeClient {
    private static final ResourceLocation BLOCKS = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_waila_blocks");
    private static final ResourceLocation ENTITIES = ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy_waila_entities");

    static void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(new Blocks(), net.minecraft.world.level.block.Block.class);
        registration.registerEntityComponent(new Entities(), net.minecraft.world.entity.Entity.class);
        // an entity hosted by a shared fallback type: name the legacy mod of its class, not the layer that registers the shared type
        registration.addTooltipCollectedCallback((box, accessor) -> {
            if (!(accessor instanceof EntityAccessor entity)) return;
            String owner = org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.fallbackOwnerName(entity.getEntity());
            if (owner == null) return;
            box.getTooltip().replace(snownee.jade.api.JadeIds.CORE_MOD_NAME, lines -> {
                List<List<snownee.jade.api.ui.IElement>> out = new ArrayList<>();
                var style = snownee.jade.api.config.IWailaConfig.get().getFormatting().getItemModNameStyle();
                out.add(new ArrayList<>(List.of(snownee.jade.api.ui.IElementHelper.get().text(Component.literal(owner).withStyle(style))
                        .tag(snownee.jade.api.JadeIds.CORE_MOD_NAME))));
                return out;
            });
        });
        // Waila of 1.7.10 named a block by the display name of its picked stack. A name in a font of the mod's own (a DragonAPI font key: something the
        // player has not discovered yet) must not be readable here because Jade names the block itself.
        registration.addTooltipCollectedCallback((box, accessor) -> {
            if (!(accessor instanceof BlockAccessor block)
                    || !(block.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter)) return;
            net.minecraft.world.item.ItemStack picked = block.getPickedResult();
            Component name;
            if (picked == null || picked.isEmpty()) {
                // a block that gives no item was named by its plain stack, with its metadata
                String built = nameWithoutItem(block);
                if (built == null) return;
                name = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText.literal(built);
            } else {
                name = picked.getHoverName();
                // Waila took the plain stack of a block without a tile entity first; one with a tile entity was named by its pick alone, while Jade
                // prefers the block's own name wherever a language file has one (an internal name that no item shows). A name given to the block stays.
                boolean byPick = block.getBlockEntity() != null && box.getTooltip().getMessage(snownee.jade.api.JadeIds.CORE_OBJECT_NAME)
                        .equals(block.getBlock().getName().getString());
                if (!byPick && org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyText.fontKeyText(name) == null) return;
            }
            setName(box, name);
        });
        // Waila of 1.12.2 named every block by the stack it took it for. Beta had no Waila: its blocks of many kinds are named by the kind picked. Jade
        // asks the block first, which knows one name for all its kinds. A name something else gave the block stays.
        registration.addTooltipCollectedCallback((box, accessor) -> {
            if (!(accessor instanceof BlockAccessor block)) return;
            net.minecraft.world.item.ItemStack picked = block.getPickedResult();
            boolean pickedOne = picked != null && !picked.isEmpty();
            Component name = LegacyJade1122.blockName(block);
            if (name == null && pickedOne && block.getBlock() instanceof org.kylebeep.legacyconnector.vb1_7_3.LegacyB173Block
                    && picked.is(block.getBlock().asItem())) name = picked.getHoverName();
            if (name == null) return;
            String shown = box.getTooltip().getMessage(snownee.jade.api.JadeIds.CORE_OBJECT_NAME);
            if (shown.equals(block.getBlock().getName().getString()) || pickedOne && shown.equals(picked.getHoverName().getString())) setName(box, name);
        });
        // Waila of 1.7.10/1.12 named what the crosshair hit (objectMouseOver), and that skipped entities whose canBeCollidedWith is false:
        // arrows stuck in the ground, visual effects (iChunUtil's trails). Jade picks entities without asking isPickable, so a stuck arrow
        // in a plant was named "Arrow" in place of the plant. A legacy entity the crosshair can not pick is passed over: Jade shows the
        // block behind it, or nothing.
        registration.addRayTraceCallback((hit, accessor, original) -> {
            if (!(accessor instanceof EntityAccessor e) || !unpickableLegacy(e.getEntity())) return accessor;
            return blockBehind(registration);
        });
        // legacy fluid blocks have no fluid state and no outline, so Jade's ray went through them; with Jade's fluid display on they are
        // picked like modern fluids (the nearest one along the view before whatever Jade hit; "source only" keeps metadata 0)
        registration.addRayTraceCallback((hit, accessor, original) -> {
            BlockHitResult fluid = legacyFluidHit(accessor);
            if (fluid == null) return accessor;
            var mc = net.minecraft.client.Minecraft.getInstance();
            return registration.blockAccessor().level(mc.level).player(mc.player).hit(fluid).blockState(mc.level.getBlockState(fluid.getBlockPos()))
                    .serverConnected(registration.isServerConnected()).showDetails(registration.isShowDetailsPressed()).build();
        });
        LegacyJade1122.registerClient(registration);
        HwylaJade.register(registration);
        // Waila's "show the tooltip" setting, which mods switch off while something of theirs is on the screen
        registration.addBeforeRenderCallback((box, rect, graphics, accessor) ->
                !WailaBridge.INSTANCE.getConfig(legacyconnector.v1_7_10.mcp.mobius.waila.utils.Constants.CFG_WAILA_SHOW, true));
        // Waila's override providers: a mod names another entity than the one the crosshair hits, or none
        registration.addRayTraceCallback((hit, accessor, original) -> {
            if (WailaBridge.INSTANCE.entityOverride.isEmpty() || !(accessor instanceof EntityAccessor ea) || ea.getEntity() == null) return accessor;
            try {
                Entity seen = EntityBridge.wrap(ea.getEntity());
                if (seen == null) return accessor;
                Entity shown = WailaBridge.INSTANCE.shownFor(seen, new EntityAccessorView(ea, seen));
                return shown == seen ? accessor : shown == null ? null : looksAt(registration, ea, shown.mcc$entity, hit);
            } catch (RuntimeException | LinkageError e) {
                return accessor; // a broken legacy provider must not break Jade
            }
        });
        // a body part of a multi-part legacy mob is an entity of its own: point the tooltip at the mob it belongs to
        registration.addRayTraceCallback((hit, accessor, original) -> {
            if (!(accessor instanceof EntityAccessor ea) || ea.getEntity() == null) return accessor;
            var parent = org.kylebeep.legacyconnector.v1_7_10.entity.EntityParts1710.parentOf(ea.getEntity());
            if (parent == null) return accessor;
            return looksAt(registration, ea, parent, hit);
        });
    }

    private static void setName(snownee.jade.api.ui.IBoxElement box, Component name) {
        box.getTooltip().replace(snownee.jade.api.JadeIds.CORE_OBJECT_NAME, lines -> {
            List<List<snownee.jade.api.ui.IElement>> out = new ArrayList<>();
            out.add(new ArrayList<>(List.of(snownee.jade.api.ui.IElementHelper.get().text(snownee.jade.api.theme.IThemeHelper.get().title(name))
                    .tag(snownee.jade.api.JadeIds.CORE_OBJECT_NAME))));
            return out;
        });
    }

    /** The same look, at another entity; the look itself when the other is not in the world. */
    static EntityAccessor looksAt(IWailaClientRegistration registration, EntityAccessor accessor, net.minecraft.world.entity.Entity entity,
            net.minecraft.world.phys.HitResult hit) {
        if (entity == null) return accessor;
        return registration.entityAccessor().from(accessor).entity(entity).hit(new net.minecraft.world.phys.EntityHitResult(entity, hit.getLocation())).build();
    }

    /** A legacy-hosted entity (any version) that the crosshair of its own game could not pick. */
    private static boolean unpickableLegacy(net.minecraft.world.entity.Entity entity) {
        boolean legacy = entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyEntityHost
                || entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyItemHost
                || entity instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122;
        return legacy && !entity.isPickable();
    }

    /** The block along the player's view within Jade's reach (what the crosshair shows past an entity it skips), or null. */
    private static snownee.jade.api.Accessor<?> blockBehind(IWailaClientRegistration registration) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        Vec3 eye = mc.player.getEyePosition(1.0F);
        double reach = mc.player.blockInteractionRange() + snownee.jade.api.config.IWailaConfig.get().getGeneral().getExtendedReach();
        Vec3 end = eye.add(mc.player.getViewVector(1.0F).scale(reach));
        BlockHitResult block = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.OUTLINE,
                net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
        if (block == null || block.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        BlockState state = mc.level.getBlockState(block.getBlockPos());
        if (state.isAir()) return null;
        return registration.blockAccessor().level(mc.level).player(mc.player).hit(block).blockState(state)
                .serverConnected(registration.isServerConnected()).showDetails(registration.isShowDetailsPressed()).build();
    }

    /** The nearest legacy fluid block along the player's view, if Jade shows fluids and it lies before Jade's own hit. */
    private static BlockHitResult legacyFluidHit(snownee.jade.api.Accessor<?> current) {
        var mode = snownee.jade.api.config.IWailaConfig.get().getGeneral().getDisplayFluids();
        if (mode == snownee.jade.api.config.IWailaConfig.FluidMode.NONE) return null;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        Vec3 eye = mc.player.getEyePosition(1.0F);
        double reach = mc.player.blockInteractionRange() + snownee.jade.api.config.IWailaConfig.get().getGeneral().getExtendedReach();
        double limit = reach * reach;
        if (current != null && current.getHitResult() != null) limit = Math.min(limit, current.getHitResult().getLocation().distanceToSqr(eye));
        Vec3 end = eye.add(mc.player.getViewVector(1.0F).scale(reach));
        boolean sourceOnly = mode == snownee.jade.api.config.IWailaConfig.FluidMode.SOURCE_ONLY;
        double max = limit;
        var level = mc.level;
        BlockHitResult found = net.minecraft.world.level.BlockGetter.traverseBlocks(eye, end, null, (ctx, pos) -> {
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter adapter)) return null;
            if (!(adapter.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.block.Block legacy) || !legacy.getMaterial().isLiquid()) return null;
            if (sourceOnly && org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.metaOf(state) != 0) return null;
            var box = new net.minecraft.world.phys.AABB(pos).clip(eye, end);
            Vec3 at = box.orElse(Vec3.atCenterOf(pos));
            if (at.distanceToSqr(eye) > max) return null;
            return new BlockHitResult(at, net.minecraft.core.Direction.getNearest(eye.x - at.x, eye.y - at.y, eye.z - at.z), pos, false);
        }, ctx -> null);
        return found;
    }

    /**
     * A legacy machine's Waila lines often print its tanks ("Water: 2000/4000 mB"), and Jade shows the same tank itself from the fluid
     * capability the layer gives every legacy fluid tile (when its fluid display is on). A line is dropped only when it names a fluid
     * that is in one of the tile's tanks and holds that tank's amount: whatever else a line says stays.
     */
    static List<String> withoutShownTanks(List<String> lines, BlockAccessor accessor, IPluginConfig config) {
        try {
            if (lines.isEmpty() || !config.get(snownee.jade.api.JadeIds.UNIVERSAL_FLUID_STORAGE) || accessor.getLevel() == null) return lines;
            var handler = accessor.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, accessor.getPosition(), null);
            if (handler == null) return lines;
            List<String> names = new ArrayList<>();
            List<String> amounts = new ArrayList<>();
            for (int i = 0; i < handler.getTanks(); i++) {
                var fluid = handler.getFluidInTank(i);
                if (fluid.isEmpty()) continue;
                names.add(fluid.getHoverName().getString().toLowerCase(java.util.Locale.ROOT));
                amounts.add(Integer.toString(fluid.getAmount()));
            }
            if (names.isEmpty()) return lines;
            List<String> kept = new ArrayList<>();
            for (String line : lines) {
                if (line != null && isShownTankLine(line, names, amounts)) continue;
                kept.add(line);
            }
            return kept;
        } catch (RuntimeException | LinkageError e) {
            return lines;
        }
    }

    private static boolean isShownTankLine(String line, List<String> names, List<String> amounts) {
        String plain = line.replaceAll("\u00a7.", "").replace(",", "").replace(".", "").toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < names.size(); i++) {
            if (!plain.contains(names.get(i).replace(".", ""))) continue;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?<![0-9])" + amounts.get(i) + "(?![0-9])").matcher(plain);
            if (m.find()) return true;
        }
        return false;
    }

    /** The name of a block whose pick gives no item, built from its plain stack with the metadata, or null. */
    private static String nameWithoutItem(BlockAccessor accessor) {
        try {
            Block block = BlockBridge.legacyBlock(accessor.getBlockState());
            String name = block == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.ShownNames1710.byCode(block,
                    org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.metaOf(accessor.getBlockState()));
            return name == null || name.isBlank() || name.endsWith(".name") && name.indexOf(' ') < 0 ? null : name;
        } catch (RuntimeException | LinkageError e) {
            return null; // Jade's own name for the block
        }
    }

    /** Appends one line to Jade's tooltip. */
    static void addLine(ITooltip tooltip, String line) {
        // Waila layout markers (tabs, alignment, icons) have no Jade equivalent; drop them, keep the text.
        String text = line.replaceAll("¤¤[a-e]", " ").replaceAll("¤¥[a-c]", "").replaceAll("¤¤\\{[^}]*}", "");
        if (!text.isBlank()) tooltip.add(Component.literal(text));
    }

    private static void addLines(ITooltip tooltip, List<String> lines) {
        for (String line : lines) {
            if (line == null || line.isEmpty()) continue;
            addLine(tooltip, line);
        }
    }

    private static final class Blocks implements IBlockComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (WailaBridge.INSTANCE.isEmpty()) return;
            Block block = BlockBridge.legacyBlock(accessor.getBlockState());
            TileEntity te = accessor.getBlockEntity() instanceof LegacyBlockEntity be ? be.legacy() : null;
            if (block == null && te == null) return;
            Accessor legacy = new Accessor(accessor, block, te);
            ItemStack stack = legacy.getStack();
            var reg = WailaBridge.INSTANCE;
            List<String> lines = new ArrayList<>();
            try {
                for (var r : reg.stack) {
                    if (!LegacyWailaData1710.matches(r, block, te)) continue;
                    ItemStack override = r.provider().getWailaStack(legacy, reg);
                    if (override != null) stack = override;
                }
                String name = stack == null ? "" : stack.getDisplayName();
                // Waila's head already holds the block's name; Jade shows its own, so an unchanged first line is dropped
                List<String> head = new legacyconnector.v1_7_10.mcp.mobius.waila.api.impl.TipList<>();
                head.add(name);
                for (var r : reg.head) if (LegacyWailaData1710.matches(r, block, te)) head = nonNull(r.provider().getWailaHead(stack, head, legacy, reg));
                if (!head.isEmpty() && name.equals(head.get(0))) head = new ArrayList<>(head.subList(1, head.size()));
                List<String> body = new legacyconnector.v1_7_10.mcp.mobius.waila.api.impl.TipList<>();
                for (var r : reg.body) if (LegacyWailaData1710.matches(r, block, te)) body = nonNull(call(r.provider(), stack, body, legacy));
                List<String> tail = new legacyconnector.v1_7_10.mcp.mobius.waila.api.impl.TipList<>();
                for (var r : reg.tail) if (LegacyWailaData1710.matches(r, block, te)) tail = nonNull(r.provider().getWailaTail(stack, tail, legacy, reg));
                lines.addAll(head);
                lines.addAll(body);
                lines.addAll(tail);
            } catch (RuntimeException | LinkageError e) {
                return; // a broken legacy provider must not break Jade
            }
            addLines(tooltip, withoutShownTanks(lines, accessor, config));
        }

        private static List<String> call(IWailaDataProvider p, ItemStack stack, List<String> tip, Accessor a) {
            return p.getWailaBody(stack, tip, a, WailaBridge.INSTANCE);
        }

        @Override
        public ResourceLocation getUid() {
            return BLOCKS;
        }
    }

    private static final class Entities implements IEntityComponentProvider {
        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            var reg = WailaBridge.INSTANCE;
            if (reg.entityHead.isEmpty() && reg.entityBody.isEmpty() && reg.entityTail.isEmpty()) return;
            Entity entity = EntityBridge.wrap(accessor.getEntity());
            if (entity == null) return;
            IWailaEntityAccessor legacy = new EntityAccessorView(accessor, entity);
            List<String> lines = new ArrayList<>();
            try {
                String name = entity.getCommandSenderName();
                List<String> head = new legacyconnector.v1_7_10.mcp.mobius.waila.api.impl.TipList<>();
                head.add(name);
                for (var r : reg.entityHead) if (r.target().isInstance(entity)) head = nonNull(r.provider().getWailaHead(entity, head, legacy, reg));
                // Jade shows the name itself
                if (!head.isEmpty() && name != null && name.equals(head.get(0))) head = new ArrayList<>(head.subList(1, head.size()));
                List<String> body = new legacyconnector.v1_7_10.mcp.mobius.waila.api.impl.TipList<>();
                for (var r : reg.entityBody) if (r.target().isInstance(entity)) body = nonNull(r.provider().getWailaBody(entity, body, legacy, reg));
                List<String> tail = new legacyconnector.v1_7_10.mcp.mobius.waila.api.impl.TipList<>();
                for (var r : reg.entityTail) if (r.target().isInstance(entity)) tail = nonNull(r.provider().getWailaTail(entity, tail, legacy, reg));
                lines.addAll(head);
                lines.addAll(body);
                lines.addAll(tail);
            } catch (RuntimeException | LinkageError e) {
                return;
            }
            addLines(tooltip, lines);
        }

        @Override
        public ResourceLocation getUid() {
            return ENTITIES;
        }
    }

    private static boolean matches(Class<?> target, Block block, TileEntity te) {
        return target != null && (target.isInstance(block) || target.isInstance(te));
    }

    private static List<String> nonNull(List<String> l) {
        return l == null ? new ArrayList<>() : l;
    }

    /** Legacy view of a Jade block accessor. */
    private record Accessor(BlockAccessor jade, Block block, TileEntity te) implements IWailaDataAccessor {
        @Override
        public World getWorld() {
            return World.mcc$wrap(jade.getLevel());
        }

        @Override
        public EntityPlayer getPlayer() {
            return EntityBridge.wrap(jade.getPlayer()) instanceof EntityPlayer p ? p : null;
        }

        @Override
        public Block getBlock() {
            return block;
        }

        @Override
        public int getBlockID() {
            return block == null ? 0 : Block.getIdFromBlock(block);
        }

        @Override
        public String getBlockQualifiedName() {
            return block == null ? "" : Block.blockRegistry.getNameForObject(block);
        }

        @Override
        public int getMetadata() {
            return BlockBridge.legacyMeta(jade.getBlockState());
        }

        @Override
        public TileEntity getTileEntity() {
            return te;
        }

        @Override
        public NBTTagCompound getNBTData() {
            var data = jade.getServerData();
            if (data != null && data.contains(LegacyWailaData1710.DATA_KEY)) return new NBTTagCompound(data.getCompound(LegacyWailaData1710.DATA_KEY));
            NBTTagCompound tag = new NBTTagCompound();
            if (te != null) te.writeToNBT(tag);
            return tag;
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition getPosition() {
            var p = jade.getPosition();
            return new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(p.getX(), p.getY(), p.getZ(), jade.getSide().get3DDataValue(),
                    legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(jade.getHitResult().getLocation().x, jade.getHitResult().getLocation().y,
                            jade.getHitResult().getLocation().z));
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.Vec3 getRenderingPosition() {
            // Waila: the hit block minus the view entity's interpolated position (its feet; the camera of 1.7.10 stood there)
            var mc = net.minecraft.client.Minecraft.getInstance();
            var view = mc.getCameraEntity();
            if (view == null) view = jade.getPlayer();
            var at = view.getPosition(mc.getTimer().getGameTimeDeltaPartialTick(false));
            var p = jade.getPosition();
            return legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(p.getX() - at.x, p.getY() - at.y, p.getZ() - at.z);
        }

        @Override
        public int getNBTInteger(NBTTagCompound tag, String key) {
            return tag == null ? 0 : tag.getInteger(key);
        }

        @Override
        public double getPartialFrame() {
            return 0;
        }

        @Override
        public ForgeDirection getSide() {
            return ForgeDirection.getOrientation(jade.getSide().get3DDataValue());
        }

        @Override
        public ItemStack getStack() {
            ItemStack picked = ItemStack.mcc$wrap(jade.getPickedResult());
            return picked != null ? picked : org.kylebeep.legacyconnector.v1_7_10.bridge.ShownNames1710.unpicked(BlockBridge.legacyBlock(jade.getBlockState()),
                    org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.metaOf(jade.getBlockState()));
        }
    }

    private record EntityAccessorView(EntityAccessor jade, Entity entity) implements IWailaEntityAccessor {
        @Override
        public World getWorld() {
            return World.mcc$wrap(jade.getLevel());
        }

        @Override
        public EntityPlayer getPlayer() {
            return EntityBridge.wrap(jade.getPlayer()) instanceof EntityPlayer p ? p : null;
        }

        @Override
        public Entity getEntity() {
            return entity;
        }

        @Override
        public NBTTagCompound getNBTData() {
            var data = jade.getServerData();
            if (data != null && data.contains(LegacyWailaData1710.DATA_KEY)) return new NBTTagCompound(data.getCompound(LegacyWailaData1710.DATA_KEY));
            NBTTagCompound tag = new NBTTagCompound();
            if (entity != null) entity.writeToNBT(tag);
            return tag;
        }

        @Override
        public int getNBTInteger(NBTTagCompound tag, String key) {
            return tag == null ? 0 : tag.getInteger(key);
        }

        @Override
        public double getPartialFrame() {
            return 0;
        }
    }
}
