# 更新日志

发布到 Modrinth / CurseForge 时优先使用本文件里的版本小节，匹配顺序：

1. tag 全名，例如 `## v0.1.0-1.21.1`
2. 去掉前导 `v` 的 tag，例如 `## 0.1.0-1.20.1`
3. gradle.properties 里的 `mod_version`，例如 `## 0.1.0`

同一段落同时用于 GitHub Release、Modrinth 与 CurseForge 的更新说明：发布前改这里就够了，不再从提交历史拼文案。

发布文件名为 `xlvergilbaubles-<mod_version>.jar`；tag 写成 `v<mod_version>-<minecraft_version>`。

## v0.1.1-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 修复

- 适配 tcclib 0.1.2：变体定义改由服务端权威下发，多人服与客户端资源重载后变体不再丢失。
- 依赖升级到 tcclib 0.1.2；Curios / TACZ / TAA 依赖不变。
- 祭坛的信标激活判断改为经访问转换器直读 `BeaconBlockEntity.primaryPower`，不再按名字反射：字段改名或可见性变化时会直接暴露，而不是静默退化成「祭坛永远无法启动」。

### English

Supported version: NeoForge 1.21.1.

#### Fixed

- Updated for tcclib 0.1.2: variant definitions are now pushed by the server, so variants survive multiplayer sessions and client resource reloads.
- Dependency bumped to tcclib 0.1.2; Curios / TACZ / TAA requirements are unchanged.
- The altar's beacon-active check now reads `BeaconBlockEntity.primaryPower` through an access transformer instead of name-based reflection, so a field rename or visibility change fails loudly instead of silently disabling the altar.

## v0.1.0-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 新增

- 首个版本：从 TACZ Curios 拆出的独立饰品线，收纳神之键、崩坏结晶等非枪械饰品。
- 74 个变体，挂在 26 个宿主物品上，全部由 `data/xlvergilbaubles/curio_variants/*.json` 定义；另有 3 个非变体物品（崩坏结晶、酒禅之源、空白之键）。
- 档位系统：变体定义里的 `tier`（1 / 2 / 3 或 `special`）决定效果强度与进化关系。
- 成就与进化：73 条成就定义、36 条进化链；触发器覆盖枪械击杀与爆头、合成、钓鱼、袭击胜利、治疗村民僵尸等。神之键 T3 的提示框会显示所需成就及进度。
- JEI 集成：崩坏结晶等变体按档位区分显示。
- 7 个 mixin，用于效果保护与 TACZ / Curios 的边界行为修正。

#### 注意

- 必需依赖 tcclib 0.1.0+。
- 与 TACZ Curios 1.6.0 配套发布；两边的饰品栏与稀有度标签互通。

### English

Supported version: NeoForge 1.21.1.

#### Added

- First release: the standalone curio line split out of TACZ Curios, covering the non-gun curios such as the Divine Keys and Collapse Crystals.
- 74 variants across 26 host items, all described by `data/xlvergilbaubles/curio_variants/*.json`, plus three standalone items (Collapse Crystal, Jiu Chan Zhi Yuan and Kongbai Zhijian).
- Tier system: the `tier` field (1 / 2 / 3 or `special`) in each variant definition drives effect strength and evolution links.
- Achievements and evolutions: 73 achievement definitions and 36 evolution chains, triggered by gun kills and headshots, crafting, fishing, raid victories, curing zombie villagers and more. The tooltip of a Divine Key T3 shows the required achievement and its progress.
- JEI: Collapse Crystal and other variants are listed per tier instead of collapsing into one entry.
- Seven mixins covering effect protection and TACZ / Curios edge cases.

#### Notes

- Requires tcclib 0.1.0+.
- Released together with TACZ Curios 1.6.0; the curio slots and rarity tags are shared by both.