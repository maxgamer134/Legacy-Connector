package org.kylebeep.legacyconnector.vb1_7_3;

import java.util.IdentityHashMap;
import java.util.Map;
import legacyconnector.vb1_7_3.net.minecraft.block.entity.BlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.block.entity.SignBlockEntity;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.network.chat.Component;

/** Callback-scoped writable views of vanilla block entities. */
public final class BlockEntityViewsB173 {
    private static final org.kylebeep.legacyconnector.core.WorldLocal<Map<net.minecraft.world.level.block.entity.BlockEntity,BlockEntity>> TOUCHED = new org.kylebeep.legacyconnector.core.WorldLocal<>(IdentityHashMap::new, true);
    private record StackState(Object identity,int id,int count,int damage){}
    /** The slots of each writable container view as last read from or written to its modern block entity. */
    private static final Map<BlockEntity,StackState[]> BASELINES=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static StackState state(legacyconnector.vb1_7_3.net.minecraft.item.ItemStack stack){return stack==null?new StackState(null,0,0,0):new StackState(stack,stack.itemId,stack.count,stack.getDamage());}
    private static void remember(BlockEntity view,legacyconnector.vb1_7_3.net.minecraft.inventory.Inventory inventory){var states=new StackState[inventory.size()];for(int i=0;i<states.length;i++)states[i]=state(inventory.getStack(i));BASELINES.put(view,states);}
    private BlockEntityViewsB173(){}
    public static BlockEntity wrap(net.minecraft.world.level.block.entity.BlockEntity nativeEntity){
        if(nativeEntity instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest){
            var previous=TOUCHED.get().get(nativeEntity);if(previous!=null)return previous;
            var view=new legacyconnector.vb1_7_3.net.minecraft.block.entity.ChestBlockEntity();attachChest(view,chest);
            for(int i=0;i<chest.getContainerSize();i++)view.inventory[i]=StacksB173.toLegacy(chest.getItem(i));remember(view,view);return view;
        }
        if(nativeEntity instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace){
            var previous=TOUCHED.get().get(nativeEntity);if(previous!=null)return previous;
            var view=new legacyconnector.vb1_7_3.net.minecraft.block.entity.FurnaceBlockEntity();attachFurnace(view,furnace);
            for(int i=0;i<view.inventory.length&&i<furnace.getContainerSize();i++)view.inventory[i]=StacksB173.toLegacy(furnace.getItem(i));
            view.burnTime=view.mcc$seenBurn=org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.getInt(furnace,FURNACE,"litTime",0);
            view.fuelTime=view.mcc$seenFuel=org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.getInt(furnace,FURNACE,"litDuration",0);
            view.cookTime=view.mcc$seenCook=org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.getInt(furnace,FURNACE,"cookingProgress",0);
            remember(view,view);return view;
        }
        if(nativeEntity instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity dispenser){
            var previous=TOUCHED.get().get(nativeEntity);if(previous!=null)return previous;
            var view=new legacyconnector.vb1_7_3.net.minecraft.block.entity.DispenserBlockEntity();attachDispenser(view,dispenser);
            for(int i=0;i<view.size()&&i<dispenser.getContainerSize();i++)view.mcc$fill(i,StacksB173.toLegacy(dispenser.getItem(i)));remember(view,view);return view;
        }
        if(nativeEntity instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox)
            return TOUCHED.get().computeIfAbsent(nativeEntity,ignored->{var view=new legacyconnector.vb1_7_3.net.minecraft.block.entity.JukeboxBlockEntity();var pos=jukebox.getBlockPos();view.x=pos.getX();view.y=pos.getY();view.z=pos.getZ();view.world=World.mcc$wrap(jukebox.getLevel());view.mcc$host=jukebox;var record=StacksB173.toLegacy(jukebox.getTheItem());view.recordId=view.mcc$seenRecord=record==null?0:record.itemId;return view;});
        if(nativeEntity instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity spawner)
            return TOUCHED.get().computeIfAbsent(nativeEntity,ignored->{var view=new legacyconnector.vb1_7_3.net.minecraft.block.entity.MobSpawnerBlockEntity();var pos=spawner.getBlockPos();view.x=pos.getX();view.y=pos.getY();view.z=pos.getZ();view.world=World.mcc$wrap(spawner.getLevel());view.mcc$host=spawner;return view;});
        if(nativeEntity instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving)
            return TOUCHED.get().computeIfAbsent(nativeEntity,ignored->{var view=new legacyconnector.vb1_7_3.net.minecraft.block.entity.PistonBlockEntity();var pos=moving.getBlockPos();view.x=pos.getX();view.y=pos.getY();view.z=pos.getZ();view.world=World.mcc$wrap(moving.getLevel());view.mcc$host=moving;return view;});
        if(!(nativeEntity instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign))return null;
        return TOUCHED.get().computeIfAbsent(nativeEntity,ignored->{var view=new SignBlockEntity();var pos=sign.getBlockPos();view.x=pos.getX();view.y=pos.getY();view.z=pos.getZ();view.world=World.mcc$wrap(sign.getLevel());view.mcc$host=sign;for(int i=0;i<4;i++)view.texts[i]=sign.getFrontText().getMessage(i,false).getString();return view;});
    }
    /**
     * A view for reading only (render and shape queries on any thread): nothing is remembered for a write-back, so a meshing thread that never
     * flushes keeps no views alive and never sees an older copy of the contents.
     */
    public static BlockEntity wrapDetached(net.minecraft.world.level.block.entity.BlockEntity nativeEntity){
        var touched=TOUCHED.get();if(touched.containsKey(nativeEntity))return touched.get(nativeEntity);
        var view=wrap(nativeEntity);
        if(view!=null){touched.remove(nativeEntity);BASELINES.remove(view);}
        if(touched.isEmpty())TOUCHED.remove();
        return view;
    }
    public static void flush(BlockEntity view){
        if(view instanceof legacyconnector.vb1_7_3.net.minecraft.block.entity.ChestBlockEntity chest&&view.mcc$host instanceof net.minecraft.world.level.block.entity.ChestBlockEntity nativeChest){flushSlots(view,chest,nativeChest);return;}
        if(view instanceof legacyconnector.vb1_7_3.net.minecraft.block.entity.FurnaceBlockEntity furnace&&view.mcc$host instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity nativeFurnace){flushSlots(view,furnace,nativeFurnace);flushTimes(furnace,nativeFurnace);return;}
        if(view instanceof legacyconnector.vb1_7_3.net.minecraft.block.entity.DispenserBlockEntity dispenser&&view.mcc$host instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity nativeDispenser){flushSlots(view,dispenser,nativeDispenser);return;}
        if(view instanceof legacyconnector.vb1_7_3.net.minecraft.block.entity.JukeboxBlockEntity legacy&&view.mcc$host instanceof net.minecraft.world.level.block.entity.JukeboxBlockEntity jukebox){
            if(legacy.recordId!=legacy.mcc$seenRecord){legacy.mcc$seenRecord=legacy.recordId;jukebox.setTheItem(legacy.recordId<=0?net.minecraft.world.item.ItemStack.EMPTY:StacksB173.toModern(new legacyconnector.vb1_7_3.net.minecraft.item.ItemStack(legacy.recordId,1,0)));jukebox.setChanged();}
            return;
        }
        if(view instanceof legacyconnector.vb1_7_3.net.minecraft.block.entity.MobSpawnerBlockEntity spawner){spawner.mcc$apply();return;}
        if(view instanceof SignBlockEntity legacy&&view.mcc$host instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign&&sign.getLevel()!=null&&!sign.getLevel().isClientSide){
            var text=sign.getFrontText();boolean changed=false;for(int i=0;i<4;i++){String line=legacy.texts[i]==null?"":legacy.texts[i];if(!line.equals(text.getMessage(i,false).getString())){text=text.setMessage(i,Component.literal(line));changed=true;}}
            if(changed){sign.setText(text,true);org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(sign);var state=sign.getBlockState();sign.getLevel().sendBlockUpdated(sign.getBlockPos(),state,state,3);}
        }
    }
    /** Writes the slots a mod changed in a container view back into its modern block entity (only those: a view kept for a while is stale). */
    private static void flushSlots(BlockEntity view,legacyconnector.vb1_7_3.net.minecraft.inventory.Inventory chest,net.minecraft.world.level.block.entity.BaseContainerBlockEntity nativeChest){
            var before=BASELINES.get(view);boolean changed=false;
            var nextItems=new net.minecraft.world.item.ItemStack[nativeChest.getContainerSize()];
            for(int i=0;i<nativeChest.getContainerSize();i++){
                nextItems[i]=nativeChest.getItem(i);
                var was=before!=null&&i<before.length?before[i]:null;var now=state(chest.getStack(i));if(was!=null&&now.equals(was))continue;
                if(was!=null&&now.identity()!=null&&now.identity()==was.identity()&&now.id()==was.id()&&now.damage()==was.damage()&&nextItems[i].getItem()==StacksB173.modernItem(now.id(),now.damage()))nextItems[i]=nextItems[i].copyWithCount(now.count());
                else nextItems[i]=StacksB173.toModern(chest.getStack(i));
                changed=true;
            }
            if(changed){
                if(WorldGenWritesB173.generation()){
                    var level=nativeChest.getLevel()!=null?nativeChest.getLevel():view.world==null?null:view.world.mcc$level();
                    if(level!=null){var lookup=level.registryAccess();var nbt=nativeChest.saveWithFullMetadata(lookup);var items=new net.minecraft.nbt.ListTag();
                        for(int i=0;i<nextItems.length;i++)if(!nextItems[i].isEmpty()){var item=(net.minecraft.nbt.CompoundTag)nextItems[i].save(lookup);item.putByte("Slot",(byte)i);items.add(item);}nbt.put("Items",items);nativeChest.loadWithComponents(nbt,lookup);
                    }
                }else {for(int i=0;i<nextItems.length;i++)if(nextItems[i]!=nativeChest.getItem(i))nativeChest.setItem(i,nextItems[i]);org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(nativeChest);}
            }remember(view,chest);
    }
    private static final Class<?> FURNACE=net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity.class;
    /** Writes the burn and cook times a mod changed into the modern furnace, lighting or putting it out to match. */
    private static void flushTimes(legacyconnector.vb1_7_3.net.minecraft.block.entity.FurnaceBlockEntity view,net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace){
        boolean any=false;
        if(view.burnTime!=view.mcc$seenBurn){org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.setInt(furnace,FURNACE,"litTime",view.mcc$seenBurn=view.burnTime);any=true;}
        if(view.fuelTime!=view.mcc$seenFuel){org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.setInt(furnace,FURNACE,"litDuration",view.mcc$seenFuel=view.fuelTime);any=true;}
        if(view.cookTime!=view.mcc$seenCook){org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaOps.setInt(furnace,FURNACE,"cookingProgress",view.mcc$seenCook=view.cookTime);any=true;}
        if(!any)return;
        var level=furnace.getLevel();
        if(level!=null&&!WorldGenWritesB173.generation()){var pos=furnace.getBlockPos();var state=level.getBlockState(pos);var lit=net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
            if(state.hasProperty(lit)&&state.getValue(lit)!=view.burnTime>0)level.setBlock(pos,state.setValue(lit,view.burnTime>0),3);}
        org.kylebeep.legacyconnector.core.NeighbourUpdates.changed(furnace);
    }
    public static void attachFurnace(legacyconnector.vb1_7_3.net.minecraft.block.entity.FurnaceBlockEntity view,net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace){
        BASELINES.remove(view);var pos=furnace.getBlockPos();view.x=pos.getX();view.y=pos.getY();view.z=pos.getZ();if(furnace.getLevel()!=null)view.world=World.mcc$wrap(furnace.getLevel());view.mcc$host=furnace;TOUCHED.get().put(furnace,view);
    }
    public static void attachDispenser(legacyconnector.vb1_7_3.net.minecraft.block.entity.DispenserBlockEntity view,net.minecraft.world.level.block.entity.DispenserBlockEntity dispenser){
        BASELINES.remove(view);var pos=dispenser.getBlockPos();view.x=pos.getX();view.y=pos.getY();view.z=pos.getZ();if(dispenser.getLevel()!=null)view.world=World.mcc$wrap(dispenser.getLevel());view.mcc$host=dispenser;TOUCHED.get().put(dispenser,view);
    }
    /** setBlockTileEntity may install a newly constructed chest before filling its inventory. */
    public static void attachChest(legacyconnector.vb1_7_3.net.minecraft.block.entity.ChestBlockEntity view,net.minecraft.world.level.block.entity.ChestBlockEntity chest){
        BASELINES.remove(view);var pos=chest.getBlockPos();view.x=pos.getX();view.y=pos.getY();view.z=pos.getZ();if(chest.getLevel()!=null)view.world=World.mcc$wrap(chest.getLevel());view.mcc$host=chest;TOUCHED.get().put(chest,view);
    }
    public static void flush(){try{TOUCHED.get().values().forEach(BlockEntityViewsB173::flush);}finally{TOUCHED.remove();}}
}
