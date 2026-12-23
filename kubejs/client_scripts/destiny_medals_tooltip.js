// 放置路径: kubejs/client_scripts/destiny_medals_tooltip.js
// 适用版本: Minecraft 1.20.1 Forge (KubeJS 2001.6.5)
// 说明: 奖章/徽章 Tooltip（Gemini 文案，我方整合），写法与 destiny_tooltips.js 一致。

ItemEvents.tooltip(event => {
  event.addAdvanced('kubejs:destiny_medal', (item, advanced, text) => {
    text.add(Text.of('§e“锻造出属于你的终极法宝之日，命轨已然闭环。”'))
    text.add(Text.of('§7颁发于完成主线通关（任务书 3-2）的旅人'))
    text.add(Text.of('§8纯收藏荣誉道具 · 无法合成 · 无法掉落获取'))
  })

  event.addAdvanced('kubejs:ignis_vanquisher_badge', (item, advanced, text) => {
    text.add(Text.of('§e“直面熔火深渊之主，并将它的烈焰踩在脚下。”'))
    text.add(Text.of('§7颁发于击败焰魔 Ignis（任务书 3-B3）的勇者'))
    text.add(Text.of('§8纯收藏荣誉道具 · 与称号一同颁发'))
  })
})
