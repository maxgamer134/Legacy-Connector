package org.kylebeep.legacyconnector.vb1_7_3;

import org.kylebeep.legacyconnector.util.Declared;

/** Native result-slot events invoke the original ModLoader callbacks, including vanilla recipe outputs. */
public final class ItemEventsB173 {
    private static boolean installed;
    private ItemEventsB173(){}
    public static synchronized void install(){
        if(installed)return;installed=true;var bus=net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent e)->nativeTaken(e.getEntity(),e.getCrafting(),e.getInventory(),false));
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemSmeltedEvent e)->nativeTaken(e.getEntity(),e.getSmelting(),null,true));
        bus.addListener((net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post e)->nativePickup(e.getPlayer(),e.getOriginalStack(),e.getCurrentStack()));
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent e)->destroyed(e.getEntity(),e.getOriginal()));
        bus.addListener((net.neoforged.neoforge.event.furnace.FurnaceFuelBurnTimeEvent e)->{int time=burnTime(e.getItemStack(),e.getBurnTime());if(time!=e.getBurnTime())e.setBurnTime(time);});
    }
    /** The game's furnaces burn what Beta's burned: a mod's wooden blocks and the fuels its {@code AddFuel} names. What is fuel already keeps its time. */
    static int burnTime(net.minecraft.world.item.ItemStack stack,int time){
        if(time>0||stack.isEmpty())return time;
        var original=StacksB173.toLegacy(stack);if(original==null||original.itemId==NativeStackItemB173.ID)return time;
        return Math.max(time,legacyconnector.vb1_7_3.net.minecraft.block.entity.FurnaceBlockEntity.mcc$fuelTime(original));
    }
    private static void nativeTaken(net.minecraft.world.entity.player.Player player,net.minecraft.world.item.ItemStack stack,
            net.minecraft.world.Container matrix,boolean furnace){
        if(player.level().isClientSide())return;var original=StacksB173.toLegacy(stack);if(original==null)return;
        try(var views=EntityViewsB173.callbackScope()){
            var actor=(PlayerViewB173)EntityViewsB173.wrap(player);
            try(var context=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(actor.world,actor)){
                original.onCraft(actor.world,actor);taken(actor,original,furnace);
                // Forge's SlotCrafting asked its crafting handlers with the grid, before the ingredients were used up
                if(!furnace&&matrix!=null&&legacyconnector.vb1_7_3.net.minecraft.src.forge.MinecraftForge.hasCraftingHandlers()){
                    var grid=new ContainerViewB173(matrix);
                    try{legacyconnector.vb1_7_3.net.minecraft.src.forge.MinecraftForge.onTakenFromCrafting(actor,original,grid);}
                    catch(RuntimeException|LinkageError error){org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("Beta Forge crafting handler failed",error);}
                    grid.writeBack();
                }
                actor.writeBack();
            }
        }finally{EntityViewsB173.flush();BlockEntityViewsB173.flush();}
    }
    /** ModLoader told the mods of an item the player had just taken; the stack is what went into the inventory. */
    private static void nativePickup(net.minecraft.world.entity.player.Player player,net.minecraft.world.item.ItemStack before,net.minecraft.world.item.ItemStack left){
        int taken=before.getCount()-left.getCount();
        if(taken<=0||player.level().isClientSide()||!anyOverrides("OnItemPickup"))return;
        var original=StacksB173.toLegacy(before.copyWithCount(taken));if(original==null)return;
        try(var views=EntityViewsB173.callbackScope()){
            var actor=(PlayerViewB173)EntityViewsB173.wrap(player);
            try(var context=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(actor.world,actor)){pickedUp(actor,original);actor.writeBack();}
        }finally{EntityViewsB173.flush();BlockEntityViewsB173.flush();}
    }
    public static void pickedUp(legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity player,
            legacyconnector.vb1_7_3.net.minecraft.item.ItemStack stack){
        if(player==null||stack==null)return;
        for(var mod:ContentB173.loadedMods())try{mod.OnItemPickup(player,stack);}
        catch(RuntimeException|LinkageError error){failed(mod,error);}
    }
    /** What the dispenser's slot holds afterwards; {@code usual} is the modern behaviour, for an item no mod throws itself. */
    public static net.minecraft.world.item.ItemStack dispense(net.minecraft.core.dispenser.BlockSource source,net.minecraft.world.item.ItemStack stack,
            java.util.function.Supplier<net.minecraft.world.item.ItemStack> usual){
        if(stack.isEmpty()||!anyOverrides("DispenseEntity"))return usual.get();
        var one=StacksB173.toLegacy(stack.copyWithCount(1));if(one==null)return usual.get();
        var facing=source.state().getValue(net.minecraft.world.level.block.DispenserBlock.FACING);var pos=source.pos();boolean thrown;
        try(var views=EntityViewsB173.callbackScope()){
            var world=legacyconnector.vb1_7_3.net.minecraft.world.World.mcc$wrap(source.level());
            try(var context=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(world,null)){
                thrown=dispensed(world,pos.getX()+facing.getStepX()*0.6D+0.5D,pos.getY()+facing.getStepY()*0.6D+0.5D,pos.getZ()+facing.getStepZ()*0.6D+0.5D,
                        facing.getStepX(),facing.getStepZ(),one);
            }
        }finally{EntityViewsB173.flush();BlockEntityViewsB173.flush();}
        if(!thrown)return usual.get();
        stack.shrink(1);source.level().levelEvent(2000,pos,facing.get3DDataValue());return stack;
    }
    public static boolean dispensed(legacyconnector.vb1_7_3.net.minecraft.world.World world,double x,double y,double z,int xVel,int zVel,
            legacyconnector.vb1_7_3.net.minecraft.item.ItemStack stack){
        for(var mod:ContentB173.loadedMods())try{if(mod.DispenseEntity(world,x,y,z,xVel,zVel,stack))return true;}
        catch(RuntimeException|LinkageError error){failed(mod,error);}
        return false;
    }
    private static final java.util.Map<Class<?>,java.util.Set<String>> OWN_HOOKS=new java.util.concurrent.ConcurrentHashMap<>();
    /** Whether a loaded mod has its own version of the hook: without one no view of the player or the world is built. */
    static boolean anyOverrides(String hook){
        for(var mod:ContentB173.loadedMods())if(OWN_HOOKS.computeIfAbsent(mod.getClass(),ItemEventsB173::ownHooks).contains(hook))return true;
        return false;
    }
    private static java.util.Set<String> ownHooks(Class<?> type){
        var own=new java.util.HashSet<String>();
        for(var c=type;c!=null&&c!=legacyconnector.vb1_7_3.net.minecraft.src.BaseMod.class;c=c.getSuperclass())
            try{for(var method:Declared.methods(c))own.add(method.getName());}
            catch(LinkageError error){return java.util.Set.of("OnItemPickup","DispenseEntity");}
        return own;
    }
    private static void failed(legacyconnector.vb1_7_3.net.minecraft.src.BaseMod mod,Throwable error){
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("Beta ModLoader item callback failed for {}",mod.getClass().getName(),error);
    }
    /** Forge's destroy-tool handlers: told when the stack a player holds is used up. */
    private static void destroyed(net.minecraft.world.entity.player.Player player,net.minecraft.world.item.ItemStack stack){
        if(player.level().isClientSide()||!legacyconnector.vb1_7_3.net.minecraft.src.forge.MinecraftForge.hasDestroyToolHandlers())return;
        var original=StacksB173.toLegacy(stack);if(original==null)return;
        try(var views=EntityViewsB173.callbackScope()){
            var actor=(PlayerViewB173)EntityViewsB173.wrap(player);
            try(var context=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(actor.world,actor)){
                legacyconnector.vb1_7_3.net.minecraft.src.forge.MinecraftForge.onDestroyCurrentItem(actor,original);actor.writeBack();
            }
        }catch(RuntimeException|LinkageError error){org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("Beta Forge destroy-tool handler failed",error);}
        finally{EntityViewsB173.flush();BlockEntityViewsB173.flush();}
    }
    public static void taken(legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity player,
            legacyconnector.vb1_7_3.net.minecraft.item.ItemStack stack,boolean furnace){
        if(player==null||stack==null)return;
        for(var mod:ContentB173.loadedMods())try{
            if(furnace)mod.TakenFromFurnace(player,stack);else mod.TakenFromCrafting(player,stack);
        }catch(RuntimeException|LinkageError error){
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("Beta ModLoader result callback failed for {}",mod.getClass().getName(),error);
        }
    }
}
