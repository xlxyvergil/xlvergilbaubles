# S6 裁决（Lead 定，优先级高于 s6-inventory.md 里的任何推测）

时间：2026-12-05 02:40

## 1. `tcc_root` 的 icon 绝对不能用 `tcc:soldier_basic_tag`

证据：旧工程 `TaczCurios\TaczCurios 1.20.1\TaczCurios\src\main\java\com\xlxyvergil\tcc\registries\TccItems.java:182`
`public static final Item SOLDIER_BASIC_TAG = new SoldierBasicTag(...)`，`:938` `registry.register(id("soldier_basic_tag"), ...)`
—— 它是 **tcc 自己的物品**，拆分后归 tcc 仓库，不在 xlvb。

xlvb 的 advancement 引用它 = 跨 mod 硬依赖：没装 tcc 时该 advancement 加载失败，
**整棵神之键成就树静默消失**（只留一条 warn）。

改用：
```json
"icon": { "item": "xlvergilbaubles:xiora", "nbt": "{tcc_variant:\"xiora\",tcc_series:\"xiora_3rd\"}" }
```
1.20.1 的 advancement `icon` 支持 `nbt` 字符串字段。

**并且**：全部 75 份 advancement 里凡 icon 指向变体物品的，都要补对应变体的 `tcc_variant` / `tcc_series`。
不补则模型谓词取默认值，显示成没有变体的裸物品外观。
变体 id 与 series 从 `src\main\resources\data\xlvergilbaubles\curio_variants\*.json` 里逐份读取，禁止凭记忆填。

## 2. 进化语义照旧：铁砧手动合成，不做「成就达成自动替换」

旧 `AchievementRewards` 的 `evolve` 分支 `return false`（不自动替换），真正进化在铁砧里完成。
所以：
- 成就只负责**发放进化所需材料/凭证**（`grant` / `evolve` 分支语义照抄）
- 进化在铁砧入口里完成（先读旧实现确认事件类型，报告里给文件:行号）
- **不要**新增"达成即替换"的自动化路径，那会改变可玩性

## 3. 不需要注册自定义 CriteriaTrigger

75 份里 72 份是 `minecraft:impossible`（criterion 名 `step_1`，代码 `award`），
2 份（`tcc_root` / `zhen_wo_series`）是 `minecraft:tick`。
那 13 种"自定义 trigger 类型"只存在于旧 Java 侧事件判定里，走「事件处理器 → 条件满足 → `PlayerAdvancements.award`」。

## 4. `evolution_rules.json` 归 xlvb

25 条属性成长规则（不含 from→to 链）搬进 xlvb 数据侧，不进 tcclib。
它与 `key_tiers` 同级：xlvb 独有的语义。
`key_tiers` 三个文件里只有 `key_tiers`（2KB）已被 `KeyTier` + 变体 JSON 取代的结论保留，别重复搬。

## 5. 纪律

任务书里的语义断言若与旧工程源码实测冲突，**以源码为准**，并在报告里明确指出任务书写错了。
本轮已有两次踩到（batch 8 臆造 fireResistant 缺口；上一轮 `core.` 包名写错）。
