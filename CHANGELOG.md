# Totem Villagers 更新紀錄

## 0.1.46

- 修復切木機在手上和物品欄顯示粉黑方格的問題，現在會顯示與放置後相同的方塊模型。
- 在工作台第一排放木板、鐵錠、木板，第二排放滿木板，即可製作一台切木機。
- Fixed the missing Woodcutter model in hand and in the inventory.
- To craft one, place an iron ingot between two planks and fill the row below with three planks.

## 0.1.45

- 切木機使用原版切石機的選方格與捲動操作。點選成品後可查看每批用量，材料不足時以紅色顯示。
- 新增 110 份獨立切木配方。玩家和伐木工共用 `totem:woodcutting`，修改工作台配方不再影響切木機。
- The Woodcutter uses the native stonecutter grid and scrolling controls. The selected material cost turns red when supplies are short.
- Players and lumberjacks share 110 dedicated `totem:woodcutting` recipes. Crafting and stonecutting recipes remain separate.

## 0.1.44

- 自動分派的伐木工會比較附近樹木和林地，記住最近 24 個補種位置，樹長成後能回來採伐。手動分派仍遵守林區邊界。
- 伐木工可以在切木機把原木分兩步加工成木棍。沒有木棍收購欄的村民可向當地伐木工花 1 顆綠寶石買 4 根木棍。
- Automatic lumberjacks compare nearby mature trees with their assigned plot and remember the last 24 planting sites across restarts. Manual boundaries still apply.
- Lumberjacks can turn logs into planks and then sticks at the Woodcutter. Villagers without a stick buy row can buy four sticks for one emerald from a local lumberjack.

## 0.1.43

- 村民透過原版 Brain 執行採礦、收割補種、伐木補植、切木、釣魚、剪羊毛、工坊製作與附魔。關閉 AI 時，工單進度會暫停。礦工能記住普通熔爐，伐木工也能在沒有職業方塊時持續前往林區。
- Villager Brains now run mining, harvesting and replanting, logging, woodcutting, fishing, shearing, crafting and enchanting. Disabling AI pauses work orders. Miners remember their furnaces and assigned lumberjacks keep their routes without a vanilla job site.

## 0.1.42

- 村民接到工單後會從閒逛改道前往工作地點。需要工作台的配方會直接找桌旁的站位。集合或休息時，村民會放下工作，等上工後再回來。
- Villagers leave idle walks to reach their work sites. Recipes that need a crafting table send the worker to its side. Workers yield to meetings and rest, then return when work resumes.

## 0.1.41

- 支援 Minecraft 26.4，恢復伐木工選單並調整村民交易畫面。村民現在能走礦坑階梯，仍須符合工作與尋路條件。
- Restored the woodcutter menu and adapted trading screens for Minecraft 26.4. Villagers can navigate mine stairs while retaining work and path checks.

## 歷史版本

- [0.1.40](.github/staging/modrinth-changelog-0.1.40.md) 新增村民家庭、工具製作與職業訓練，改善工作區搜尋。
- [0.1.39](.github/staging/modrinth-changelog-0.1.39.md) 更新 Core 與選配的 Remnant 相容版本。
- [0.1.38](.github/staging/modrinth-changelog-0.1.38.md) 移植至 Minecraft 26.3，調整配方進度。
- [0.1.37](.github/staging/modrinth-changelog-0.1.37.md) 統一繁中手冊用語。
- [0.1.36](https://github.com/Yunitrish006006/TotemVillagers/commit/17e4058) 統一 Totem 識別碼。
- [0.1.35](https://github.com/Yunitrish006006/TotemVillagers/commit/5f7171f) 擴充多語系資源。
- [0.1.34](https://github.com/Yunitrish006006/TotemVillagers/releases/tag/v0.1.34) 加入配方解鎖。
- [0.1.30](RELEASE_NOTES_0.1.30.md) 早期版本說明。
