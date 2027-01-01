// Written for this check in the style of KubeJS 6 for Minecraft 1.20.1
StartupEvents.registry('item', event => {
  event.create('lc_gear').displayName('Check Gear').maxStackSize(16).rarity('rare').glow(true).tooltip('A gear')
  event.create('lc_snack').displayName('Check Snack').food(food => { food.hunger(4).saturation(0.5).alwaysEdible() })
  event.create('lc_blade', 'sword').displayName('Check Blade').tier('diamond').attackDamageBaseline(5)
})

StartupEvents.registry('block', event => {
  event.create('lc_casing').displayName('Check Casing').soundType('metal').hardness(3).resistance(6).requiresTool(true)
    .tagBlock('minecraft:mineable/pickaxe').textureAll('minecraft:block/iron_block')
})

StartupEvents.modifyCreativeTab('minecraft:ingredients', event => { event.add('kubejs:lc_gear') })

ItemEvents.modification(event => { event.modify('minecraft:ender_pearl', item => { item.maxStackSize = 64 }) })

global.lcShared = ['minecraft:cobblestone', 'minecraft:andesite']
