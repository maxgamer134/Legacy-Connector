ServerEvents.tags('item', event => {
  event.add('forge:gems/check', 'kubejs:lc_gear')
  event.add('kubejs:lc_mixed', ['#forge:gems/check', 'minecraft:apple'])
  event.remove('minecraft:planks', 'minecraft:oak_planks')
})
ServerEvents.tags('block', event => { event.add('minecraft:needs_iron_tool', 'kubejs:lc_casing') })
