// 放置路径: kubejs/startup_scripts/destiny_focus.js
// 说明: 六枚系别道印（focus 专注物品，2026-12-20 用户拍板①，Gemini 设计我方整合）。
// 佩戴（副手或 Curios 护符槽）与命格同系道印：同系法术法强 +10%
// （startup_scripts/destiny_damage.js 第 4 步结算）、法力消耗 -5%
// （server_scripts/destiny_focus_mana.js 走 PlayerEvents.changeMana）。
// curios:charm 与 kubejs:focus_<系> 标签走数据包 JSON（kubejs/data/.../tags/items/），
// ItemBuilder 无 tag 方法（已对照 KubeJS jar 核实）。

const FOCUS_ITEMS = [
  { id: 'focus_metal', name: '§f§l庚金道印' },
  { id: 'focus_wood',  name: '§a§l青木道印' },
  { id: 'focus_water', name: '§b§l玄水道印' },
  { id: 'focus_fire',  name: '§c§l离火道印' },
  { id: 'focus_earth', name: '§6§l厚土道印' },
  { id: 'focus_chaos', name: '§5§l混元道印' }
]

StartupEvents.registry('item', event => {
  FOCUS_ITEMS.forEach(f => {
    event.create(f.id)
      .displayName(f.name)
      .texture('kubejs:item/' + f.id)
      .maxStackSize(1)
      .glow(true)
      .rarity('epic')
  })
})
