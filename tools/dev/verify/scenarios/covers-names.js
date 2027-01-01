// Names of microblock materials (Forge Multipart, 1.7.10 and 1.12.2), on top of covers-saved.js: a cover as an older world has it on the disk, what it looks like and
// what name it is saved with; and block states other mods keep.
// the cover of place `from` again at place `to`, as the mod's saved holder with another material's name
function mnPlant(from, to, material) {
    return msOn(function(p, l) {
        var a = new msBP(from, 150, 0), b = new msBP(to, 150, 0), tag = l.getBlockEntity(a).saveWithoutMetadata(l.registryAccess()).copy(), data = tag.getCompound('legacy');
        data.putInt('x', to);
        data.getList('parts', 10).getCompound(0).putString('material', material);
        l.setBlock(b, l.getBlockState(a), 3);
        l.getBlockEntity(b).loadWithComponents(tag, l.registryAccess());
        l.getBlockEntity(b).setChanged();
        return 'planted ' + l.getBlockEntity(b).saveWithoutMetadata(l.registryAccess()).getCompound('legacy').getList('parts', 10).getCompound(0).getString('material');
    });
}
function mnPart(level, x, saved) {
    var t = msTile(level, x, 150, 0);
    if (t == null || !t.jPartList) return 'no parts';
    var part = t.jPartList().get(0), tag = msTag();
    if (!saved) return String(msT('codechicken.microblock.MicroMaterialRegistry').materialName(part.material()));
    part.save(tag);
    return String(tag.getString('material'));
}
function mnSaved(places) { return msOn(function(p, l) { return 'saved ' + places.map(function(x) { return mnPart(l, x, true); }).join(' '); }); }
function mnShown(places) { return msOn(function(p, l) { return 'shown ' + places.map(function(x) { return mnPart(l, x, false); }).join(' '); }); }
function mnClient(places) { try { return 'client ' + places.map(function(x) { return mnPart(msMc.level, x, false); }).join(' '); } catch (e) { return 'client error ' + e; } }
// a structure template as an earlier build wrote it: two hay bales, one on its side by the old metadata, one by the property
function mnTemplate() {
    return msOn(function(p, l) {
        var T = msT('net.minecraft.nbt.TagParser'), N = msT('legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound'), B = msT('legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos');
        var t = new (msT('legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.Template'))();
        t.read(new N(T.parseTag('{size:[2,1,1],palette:[{Name:"minecraft:hay_block",Properties:{meta:"4"}},{Name:"minecraft:hay_block",Properties:{axis:"z"}}],blocks:[{pos:[0,0,0],state:0},{pos:[1,0,0],state:1}]}')));
        t.addBlocksToWorld(msT('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122').wrap(l), new B(0, 150, 3),
                new (msT('legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.PlacementSettings'))());
        return 'template ' + [0, 1].map(function(x) { return l.getBlockState(new msBP(x, 150, 3)); }).join(' ');
    });
}
'names'
