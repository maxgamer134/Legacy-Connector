#!/usr/bin/env bash
# build.sh <forge 1.7.10 universal jar> <out.jar>: the probe mod, compiled against the few game signatures it uses (runtime names, written here), no game needed.
# The jar goes into mods/ of an original 1.7.10 server (-Dlcredstone.stop=true ends it) and into mods/1.7.10 of the layer; both print REDSTONE lines.
set -e
here=$(cd "$(dirname "$0")" && pwd); forge=$(readlink -f "$1"); out=$(readlink -m "$2"); T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; cd "$T"
stub() { mkdir -p "s/$(dirname "$1")"; { echo "package $(dirname "$1" | tr / .);"; cat; } > "s/$1.java"; }
stub net/minecraft/block/material/Material <<< 'public class Material { public static Material field_151576_e; }'
stub net/minecraft/block/Block <<< 'public class Block { protected Block(net.minecraft.block.material.Material m) {} public Block func_149663_c(String s) { return null; } public Block func_149658_d(String s) { return null; } public void func_149749_a(net.minecraft.world.World w, int x, int y, int z, Block b, int m) {} public void func_149726_b(net.minecraft.world.World w, int x, int y, int z) {} public boolean hasTileEntity(int m) { return false; } public net.minecraft.tileentity.TileEntity createTileEntity(net.minecraft.world.World w, int m) { return null; } public void func_149695_a(net.minecraft.world.World w, int x, int y, int z, Block b) {} }'
stub net/minecraft/block/BlockContainer <<< 'public abstract class BlockContainer extends Block { protected BlockContainer(net.minecraft.block.material.Material m) { super(m); } public abstract net.minecraft.tileentity.TileEntity func_149915_a(net.minecraft.world.World w, int m); }'
stub net/minecraft/block/BlockDirectional <<< 'public abstract class BlockDirectional extends Block { protected BlockDirectional() { super(null); } }'
stub net/minecraft/block/BlockRedstoneDiode <<< 'public abstract class BlockRedstoneDiode extends BlockDirectional { protected BlockRedstoneDiode(boolean on) {} }'
stub net/minecraft/block/BlockRedstoneRepeater <<< 'public class BlockRedstoneRepeater extends BlockRedstoneDiode { protected BlockRedstoneRepeater(boolean on) { super(on); } }'
stub net/minecraft/block/BlockRedstoneComparator <<< 'public class BlockRedstoneComparator extends BlockRedstoneDiode { public BlockRedstoneComparator(boolean on) { super(on); } }'
stub net/minecraft/block/BlockRedstoneWire <<< 'public class BlockRedstoneWire extends Block { public BlockRedstoneWire() { super(null); } }'
stub net/minecraft/block/BlockTripWire <<< 'public class BlockTripWire extends Block { public BlockTripWire() { super(null); } }'
stub net/minecraft/block/BlockTripWireHook <<< 'public class BlockTripWireHook extends Block { public BlockTripWireHook() { super(null); } }'
stub net/minecraft/tileentity/TileEntity <<< 'public class TileEntity { public boolean shouldRefresh(net.minecraft.block.Block a, net.minecraft.block.Block b, int m, int n, net.minecraft.world.World w, int x, int y, int z) { return true; } }'
stub net/minecraft/util/ChunkCoordinates <<< 'public class ChunkCoordinates { public int field_71574_a, field_71573_c; }'
stub net/minecraft/world/World <<< 'public class World { public boolean func_147465_d(int x, int y, int z, net.minecraft.block.Block b, int m, int f) { return false; } public net.minecraft.block.Block func_147439_a(int x, int y, int z) { return null; } public int func_72805_g(int x, int y, int z) { return 0; } public net.minecraft.world.GameRules func_82736_K() { return null; } public boolean func_147480_a(int x, int y, int z, boolean d) { return false; } public boolean func_72921_c(int x, int y, int z, int m, int f) { return false; } public net.minecraft.tileentity.TileEntity func_147438_o(int x, int y, int z) { return null; } public net.minecraft.util.ChunkCoordinates func_72861_E() { return null; } }'
stub net/minecraft/world/GameRules <<< 'public class GameRules { public void func_82764_b(String a, String b) {} }'
stub net/minecraft/world/WorldServer <<< 'public class WorldServer extends World {}'
stub net/minecraft/server/MinecraftServer <<< 'public class MinecraftServer { public static MinecraftServer func_71276_C() { return null; } public net.minecraft.world.WorldServer func_71218_a(int d) { return null; } public void func_71263_m() {} }'
stub cpw/mods/fml/common/registry/GameRegistry <<< 'public class GameRegistry { public static net.minecraft.block.Block registerBlock(net.minecraft.block.Block b, String n) { return b; } public static void registerTileEntity(Class<? extends net.minecraft.tileentity.TileEntity> c, String n) {} }'
stub net/minecraft/init/Blocks <<< 'public class Blocks { public static net.minecraft.block.Block field_150348_b, field_150350_a, field_150475_bE, field_150473_bD, field_150451_bX; public static net.minecraft.block.BlockTripWireHook field_150479_bC; }'
mkdir c m; javac -nowarn --release 8 -d c $(find s -name '*.java') 2>/dev/null; javac -nowarn --release 8 -cp "c:$forge" -d m "$here"/lcredstone/*.java
printf '[{"modid":"lcredstone","name":"Redstone parts of a mod","version":"1","mcversion":"1.7.10"}]' > m/mcmod.info
jar cf "$out" -C m . && unzip -l "$out" | tail -1
