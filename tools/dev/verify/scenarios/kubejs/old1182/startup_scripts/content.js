// Written for this check in the style of KubeJS 5 for Minecraft 1.18.2
onEvent('item.registry', event => {
  event.create('lc_gear').displayName('Check Gear').maxStackSize(16)
})
onEvent('block.registry', event => {
  event.create('lc_casing').material('metal').hardness(3).resistance(6).displayName('Check Casing').requiresTool(true).tagBlock('minecraft:mineable/pickaxe')
})
