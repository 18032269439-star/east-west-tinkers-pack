// 放置路径: kubejs/startup_scripts/destiny_medals.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS 2001.6.5)
// 说明: 注册荣誉收藏道具「太初通关纪念奖章」「焰魔讨伐徽章」（Gemini 生成，我方整合）。
// 纯收藏、无合成无掉落，仅由 FTB 任务书 3-2 / 3-B3 奖励发放。
// rarity/fireResistant 方法已对照 kubejs-forge-2001.6.5-build.26.jar 核实存在。

StartupEvents.registry('item', event => {
  event.create('destiny_medal')
    .displayName('§6§l太初通关纪念奖章')
    .texture('kubejs:item/destiny_medal')
    .maxStackSize(1)
    .glow(true)
    .rarity('epic')
    .fireResistant(true)

  event.create('ignis_vanquisher_badge')
    .displayName('§c§l焰魔讨伐徽章')
    .texture('kubejs:item/ignis_vanquisher_badge')
    .maxStackSize(1)
    .glow(true)
    .rarity('rare')
    .fireResistant(true)
})
