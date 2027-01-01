// Blocks of several parts (ForgeMultipart, 1.7.10 and 1.12.2) before and after the game was started again: what stands in a place on both sides, and what the
// disk would get for it. Loaded by the multipart*-saved scenarios, after each start anew; what has to stay the same is kept with the player.
var msT = Java.type, msMc = msT('net.minecraft.client.Minecraft').getInstance(), msBP = msT('net.minecraft.core.BlockPos'), msOld = false;
function msOn(f) {
    var out = 'not run', s = msMc.getSingleplayerServer();
    s.executeBlocking(function() { try { out = String(f(s.getPlayerList().getPlayers().get(0), s.overworld())); } catch (e) { out = 'error ' + e; } });
    return out;
}
function msTile(level, x, y, z) {
    if (msOld) return msT('legacyconnector.v1_7_10.net.minecraft.world.World').mcc$wrap(level).getTileEntity(x, y, z);
    return msT('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(level).getTileEntity(new (msT('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos'))(x, y, z));
}
function msTag() { return new (msT(msOld ? 'legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound' : 'legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound'))(); }
// the parts of a place with all they save, or what stands there instead
function msParts(level, x, whole) {
    var t = msTile(level, x, 150, 0);
    if (t == null) return 'no tile';
    if (!t.jPartList) return 'no parts, ' + t.getClass().getSimpleName();
    var out = [];
    t.jPartList().forEach(function(p) {
        var tag = msTag();
        if (whole) p.save(tag);
        out.push(String(p.getType()) + (whole ? ' ' + tag : ''));
    });
    return out.length + ' parts ' + out.join(' + ');
}
function msServer(x) { return msOn(function(p, l) { return msParts(l, x, true); }); }
function msClient(x) { try { return 'client ' + msParts(msMc.level, x, false); } catch (e) { return 'client error ' + e; } }
function msDisk(x) {
    return msOn(function(p, l) {
        var b = l.getBlockEntity(new msBP(x, 150, 0));
        return b == null ? 'disk nothing' : 'disk ' + b.saveWithoutMetadata(l.registryAccess()).getCompound('legacy');
    });
}
// what the places have now is what they have to have at the next start
function msKeep(places) {
    return msOn(function(p, l) {
        places.forEach(function(x) { p.getPersistentData().putString('ms' + x, msParts(l, x, true)); });
        return 'kept ' + places.length;
    });
}
function msSame(x) {
    return msOn(function(p, l) {
        var was = String(p.getPersistentData().getString('ms' + x)), now = msParts(l, x, true);
        return (was !== '' && was === now ? 'the same' : 'was [' + was + '] and is') + ' ' + now;
    });
}
// what the disk gets for the untouched places after one start has to be what it gets after the next
function msDisks(places) { return places.map(function(x) { return x + '=' + msDisk(x); }).join(' '); }
function msKeepDisk(places) {
    var now = msDisks(places);
    return msOn(function(p) { p.getPersistentData().putString('msDisk', now); return 'kept the disk of ' + places.length; });
}
function msSameDisk(places) {
    var now = msDisks(places);
    return msOn(function(p) {
        var was = String(p.getPersistentData().getString('msDisk'));
        return was !== '' && was === now ? 'the same disk ' + now : 'the disk was [' + was + '] and is ' + now;
    });
}
function msGive(stack) {
    return msOn(function(p) {
        p.getInventory().setItem(0, stack);
        p.inventoryMenu.broadcastChanges();
        return 'given ' + !stack.isEmpty();
    });
}
function msCover(shape, material) { // 1: a thin cover, 2: a panel, 4: a slab; + 256 with a hole
    var maker = msT('codechicken.microblock.ItemMicroPart');
    if (msOld) return msGive(msT('legacyconnector.v1_7_10.net.minecraft.item.ItemStack').mcc$toModern(maker.create(shape, material)));
    var all = msT('codechicken.microblock.MicroMaterialRegistry').getIdMap(), id = -1;
    for (var i = 0; i < all.length; i++) if (id < 0 && String(all[i]._1()).indexOf(material) >= 0) id = i;
    if (id < 0) return 'no material ' + material;
    return msGive(msT('org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122').toModern(maker.create(shape, String(all[id]._1()))));
}
function msGate(kind) {
    var IS = msT('legacyconnector.v1_7_10.net.minecraft.item.ItemStack');
    return msGive(IS.mcc$toModern(new IS(msT('mrtjp.projectred.ProjectRedIntegration').itemPartGate2(), 1, kind)));
}
// the same parts at another place as an earlier build has them on the disk, or under an id no mod here has
function msPlant(from, to, id) {
    return msOn(function(p, l) {
        var a = new msBP(from, 150, 0), b = new msBP(to, 150, 0), tag = l.getBlockEntity(a).saveWithoutMetadata(l.registryAccess()), data = tag.getCompound('legacy');
        data.putString('id', id);
        data.putInt('x', to);
        l.setBlock(b, l.getBlockState(a), 3);
        l.getBlockEntity(b).loadWithComponents(tag, l.registryAccess());
        l.getBlockEntity(b).setChanged();
        return 'planted ' + l.getBlockEntity(b).saveWithoutMetadata(l.registryAccess()).getCompound('legacy').getString('id');
    });
}
// what the game writes when it is left: only the chunks it holds for changed
function msSave() {
    var s = msMc.getSingleplayerServer();
    s.executeBlocking(function() { s.saveEverything(false, true, false); });
    return 'saved';
}
// parts of ProjectRed (a red alloy wire, a latch) and of Mekanism (a basic universal cable)
function msPart(what) {
    var IS = msT('legacyconnector.v1_7_10.net.minecraft.item.ItemStack');
    var item = what === 'wire' ? msT('mrtjp.projectred.ProjectRedTransmission').itemPartWire() : what === 'latch' ? msT('mrtjp.projectred.ProjectRedIntegration').itemPartGate2() : msT('mekanism.common.MekanismItems').PartTransmitter;
    return msGive(IS.mcc$toModern(new IS(item, 1, what === 'latch' ? 13 : 0)));
}
'multipart helpers'
