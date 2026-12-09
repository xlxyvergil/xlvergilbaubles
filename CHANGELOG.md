# 更新日志

发布到 Modrinth / CurseForge 时优先使用本文件里的版本小节，匹配顺序：

1. tag 全名，例如 `## v0.1.0-1.21.1`
2. 去掉前导 `v` 的 tag，例如 `## 0.1.0-1.20.1`
3. gradle.properties 里的 `mod_version`，例如 `## 0.1.0`

同一段落同时用于 GitHub Release、Modrinth 与 CurseForge 的更新说明：发布前改这里就够了，不再从提交历史拼文案。

发布文件名为 `xlvergilbaubles-<mod_version>.jar`；tag 写成 `v<mod_version>-<minecraft_version>`。

## 未发布

### 中文

#### 变更

- **祭坛改成显式成型的多方块结构**：信标 + 4 层金字塔 + 12 座基座 + 核心祭坛合为一体。结构齐了用**祭坛设计图右键成型**，成型后才允许放核心物开始仪式；拆掉任意一格会在 1 秒内自动解散，正在跑的仪式按中断处理（已吃掉的料不退，方块和物品都不动）。
  - 新增 `altar/AltarPattern`：结构由锚点（核心方块自身）代码推导，共 178 格，不写进存档。金字塔按原版规则校验：方块须在 `#minecraft:beacon_base_blocks` 里、每层填满、同一层同材质。
  - 祭坛方块实体新增 `formed` 状态（随存档并随数据包同步，客户端拿它画粒子）、`form()` / `disband()`，以及每 20 tick 一次的成型巡检。巡检遇到区块未加载时不判，避免玩家走远祭坛就散。
  - `AltarBlueprintItem` 语义变更：**普通右键 = 成型 / 解散**，**潜行右键 = 开关 12 格基座虚影**（原来右键开关虚影的行为挪到潜行键）。
  - **不再要求信标被激活**：信标现在只是结构的一格地基，玩家选没选过效果与结构完整性无关。`AltarStructure` 整体删除（含 `primaryPower` 读取）；`BeaconBlockEntityMixin` 保留——想拿信标效果的人往信标里塞矿物照样能用。
  - 放核心物时先现算结构：缺哪一格、在哪个坐标，直接在聊天栏说清楚。

#### 注意

- 旧存档里已经摆好的祭坛不会自动成型，需要拿祭坛设计图右键一次。
- JEI 祭坛页的硬性条件文案从「需要信标满层」改成「需要成型的祭坛结构」。

### English

#### Changed

- **The altar is now an explicitly formed multiblock**: beacon + 4-layer pyramid + 12 pedestals + altar core are treated as one structure. Form it by right-clicking with the Altar Blueprint; only a formed altar accepts a core item to start a ritual. Removing any single block disbands it within one second, interrupting a running ritual (already consumed materials are not refunded; no blocks and no items are destroyed).
  - New `altar/AltarPattern`: the structure is derived from the anchor (the core block itself), 178 cells, never stored in NBT. The pyramid follows vanilla rules: blocks in `#minecraft:beacon_base_blocks`, each layer full, one material per layer.
  - The altar block entity gains a `formed` flag (saved and synced to clients for particles), `form()` / `disband()`, and a once-per-20-ticks formation sweep that skips unloaded chunks so walking away does not disband the altar.
  - `AltarBlueprintItem` behaviour changed: **right-click = form / disband**, **sneak + right-click = toggle the 12-pedestal outline** (the old outline toggle moved to sneak).
  - **The beacon no longer has to be activated**: it is just one foundation block now. `AltarStructure` is gone (including the `primaryPower` read); `BeaconBlockEntityMixin` stays, so players who still put a mineral in the beacon keep getting its effects.
  - Inserting a core item re-checks the structure and reports the missing cell and its coordinates in chat.

#### Notes

- Altars built in existing worlds are not formed automatically; right-click once with the Altar Blueprint.
- The JEI altar page now states "requires a formed altar structure" instead of "requires a full beacon pyramid".
## v1.0.2-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 变更

- **适配 TCC Lib 0.1.5 的变体 id 改造**：变体 id 在库内已收口为 `ResourceLocation`——在 NBT 读取边界一次性 `tryParse`，解析失败即视为「无变体」，`VariantDatapackSource.get(String)` 与裸 path 支持一并移除。
  - 删除 `KeyTier.tierOf(String)` 与 `KeyTier.normalizeId`：三仓实测零调用，四条业务路径（装备补键 / 卸下权限 / 复制判定 / 伤害结算）走的都是 `tierOf(ItemStack)`。
  - 删除 `XlCurioDelivery.variantStack(String)`：零调用，发奖逻辑改由调用方直接给 `ResourceLocation`。
  - `ItemVariantKey`、`XlvbImmunityEvents`、`XlCreativeTab`、`XlShopEntry` 的变体 id 取值改用 `ResourceLocation`。
- Fused Critical Core 改为独立必需依赖（随 TCC Lib 0.1.5 一起改走 CurseForge 坐标），不再由 TCC Lib 以 jarJar 内嵌。
- **祭坛配方支持 KubeJS 脚本**：祭坛配方不再只能写数据包，「12 个基座 + 祭坛槽」的完整语义搬到了脚本侧。
  - 新增配方组件 `xlvergilbaubles:item_req`，保留 `nbt_min` 数值下限（如「event_count ≥ 50」）——原版 `ItemStack` 组件表达不了这一层。
  - 脚本用法：`event.recipes.xlvergilbaubles.altar(材料, 产物[, 目标物[, 进度[, 是否要求绑定]]])`。材料既可以是 `'minecraft:diamond'`，也可以是 `{ item: 'xlvergilbaubles:event_charm', nbt_min: { event_count: 50 } }`。
  - KubeJS 是**可选软依赖**：插件类由 jar 根的 `kubejs.plugins.txt` 发现，没装 KubeJS 的服根本不会加载它，也不会 `NoClassDefFoundError`；发布 jar 不含 KubeJS 代码，`neoforge.mods.toml` 不声明。

#### 修复

- **JEI 祭坛类别配方全空**：插件原来用 `ServerLifecycleHooks.getCurrentServer()` 取配方表，纯客户端下它恒为 `null`，整页一个配方都没有；改走 `Minecraft.getInstance().level.getRecipeManager()`。
- **空手拿不下祭坛产物**：`AltarBlock.useItemOn` 无条件拦截 `hasTarget()`，空手也走进这条分支；改为空手返回 `PASS_TO_DEFAULT_BLOCK_INTERACTION`，客户端同步处理。
- **祭坛存盘崩服**：祭坛方块实体的 `saveAdditional` 遇到空物品栈时抛 `Cannot encode empty ItemStack`（1.20.5 起的组件化序列化行为），三处补判空。
- **祭坛配方在 JEI 里的产物显示紫黑**：74 个配方 JSON 的 `tcc_variant` 全部改写为全限定 id（`xlvergilbaubles:aomie`）。变体 id 收口为 `ResourceLocation` 后裸 path 不再解析，产物栈上的变体因此丢失。

#### 注意

- **必须同时把 TCC Lib 升到 0.1.5**：0.1.4 及更早的库没有本次使用的类型，混装会在启动时抛 `NoSuchMethodError`。
- **需要新建存档**：旧存档里以裸 path 保存的 `tcc_variant` 值不再被解析，对应饰体会变成无效变体。
- 装了 KubeJS 时，脚本里写祭坛材料请用全限定变体 id（`xlvergilbaubles:aomie`），裸 path 不会匹配。

### English

Supported version: NeoForge 1.21.1.

#### Changed

- **Adapted to the TCC Lib 0.1.5 variant-id rework**: variant ids are now narrowed to `ResourceLocation` — parsed once at the NBT read boundary, with a parse failure meaning "no variant". `VariantDatapackSource.get(String)` and bare-path support are gone.
  - Removed `KeyTier.tierOf(String)` and `KeyTier.normalizeId`: measured zero call sites across all three repos, and all four business paths (cap-counter refill on equip, unequip permission, duplication check, damage settlement) go through `tierOf(ItemStack)`.
  - Removed `XlCurioDelivery.variantStack(String)`: zero call sites; granting now passes a `ResourceLocation` directly.
  - Variant id lookups in `ItemVariantKey`, `XlvbImmunityEvents`, `XlCreativeTab` and `XlShopEntry` now use `ResourceLocation`.
- Fused Critical Core is now a standalone required dependency (moved to CurseForge coordinates together with TCC Lib 0.1.5); it is no longer jarJar-embedded by the library.
- **Altar recipes are now scriptable through KubeJS**: recipes no longer have to be datapack JSON — the full "12 pedestals + altar slot" semantics moved to the script side.
  - New recipe component `xlvergilbaubles:item_req`, keeping the `nbt_min` numeric floor (e.g. "event_count ≥ 50") that the built-in `ItemStack` component cannot express.
  - Script usage: `event.recipes.xlvergilbaubles.altar(ingredients, result[, target[, advancement[, require_owner]]])`. An ingredient is either `'minecraft:diamond'` or `{ item: 'xlvergilbaubles:event_charm', nbt_min: { event_count: 50 } }`.
  - KubeJS is an **optional soft dependency**: the plugin class is discovered through `kubejs.plugins.txt` at the jar root, so servers without KubeJS never load it and never see `NoClassDefFoundError`. The published jar contains no KubeJS code and `neoforge.mods.toml` does not declare it.

#### Fixed

- **JEI showed an empty altar category**: the plugin obtained the recipe table via `ServerLifecycleHooks.getCurrentServer()`, which is always `null` on a pure client, so no recipe rendered at all. It now reads `Minecraft.getInstance().level.getRecipeManager()`.
- **Altar output could not be picked up with an empty hand**: `AltarBlock.useItemOn` intercepted every interaction through `hasTarget()` even with an empty hand. It now returns `PASS_TO_DEFAULT_BLOCK_INTERACTION` when the hand is empty, mirrored on the client.
- **Server crash when saving the altar**: the altar block entity's `saveAdditional` threw `Cannot encode empty ItemStack` (component-based serialization behaviour since 1.20.5) on empty slots; three guard checks added.
- **Fixed altar recipes rendering a purple/black result in JEI**: all 74 recipe JSONs now write `tcc_variant` as a fully qualified id (`xlvergilbaubles:aomie`). Bare paths stopped resolving once variant ids were narrowed to `ResourceLocation`, which dropped the variant from the result stack.

#### Note

- **TCC Lib must be upgraded to 0.1.5**: 0.1.4 and earlier lack the types used here; mixing versions throws `NoSuchMethodError` at startup.
- **A fresh world is required**: `tcc_variant` values saved as bare paths are no longer parsed, so those items become invalid variants.
- When KubeJS is installed, write altar ingredients with fully qualified variant ids (`xlvergilbaubles:aomie`); bare paths will not match.

## v1.0.1hotfix-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 修复

- 进度条件里的物品 NBT 写成裸路径（`tcc_variant:"aponia"`），与物品实际的完整 id（`xlvergilbaubles:aponia`）不匹配，导致获得饰品后对应成就永不触发。
- 进度前置锁的 `requirements` 误写成组内 OR，导致进服后所有进度被链式点亮；改为组间 AND。
- 系列首档进度错误地以「真我之路」为前置，改挂根节点，真我之路不再阻塞后续成就。
- 修复纠缠之缘复制配方的 `StreamCodec.unit` 引用检查：登录同步 `update_recipes` 时因实例引用不同抛 `EncoderException` 导致玩家断线。

#### 变更

- 「真我之路」达成条件改为累计获得 24 个顶级饰品（22 个 T3 + 2 个 special）。
- 真我 / 黑渊白花的祭坛配方锁定「真我之路」成就。
- 产物文件名改为 `xlvergilbaubles-<mod_version>-<minecraft_version>.jar`。

> 旧存档说明：本次调整了进度结构，旧存档请执行 `/advancement revoke @s from xlvergilbaubles:tcc_root` 后重新触发。

### English

Supported version: NeoForge 1.21.1.

#### Fixed

- Advancement item NBT used bare paths (`tcc_variant:"aponia"`) that never matched the full item ids (`xlvergilbaubles:aponia`), so obtaining a curio never granted its advancement.
- Prerequisite gating used per-group OR in `requirements`, which let the whole tree light up on login; each criterion is now its own AND group.
- Series entry advancements incorrectly used "Path of True Self" as their prerequisite; they now hang off the root node.
- Fixed `StreamCodec.unit` reference check in the JiuChanZhiYuan craft serializer: login recipe sync threw `EncoderException` on `update_recipes` and disconnected the client.

#### Changed

- "Path of True Self" now requires owning all 24 top-tier curios (22 T3 + 2 special).
- The True Self / Black Abyss White Flower altar recipes are gated behind "Path of True Self".
- Shipped jar is now named `xlvergilbaubles-<mod_version>-<minecraft_version>.jar`.

> Old saves: the advancement layout changed. Run `/advancement revoke @s from xlvergilbaubles:tcc_root` to reset.

## v1.0.1-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 新增

- 祭坛合成新增「反向输出」阶段：核心物品被吸净后（612 tick）从台上消失，金色核心随后把成品碎屑喷回祭坛，成品在 662 tick 落定。此前成品与吸收同步直接出现。
- 新增 `BeaconBlockEntityMixin`：祭坛压在信标上时，信标仍能算出金字塔层数并在 GUI 里激活。光柱依旧被祭坛挡住，不会穿过法阵。

#### 修复

- 祭坛核心物品的碎屑与缩小动画改由同一个起点驱动：服务端记录「真正开始被吸」的那一拍并同步给客户端，客户端按平方衰减收缩（先快后慢），不再出现「碎屑已经在飞、个头迟迟不动」。
- 祭坛合成结束后不再把信标打回未激活 —— 祭坛在位时无法重新激活，重置会让下一轮只能拆掉祭坛重来。
- 补齐 `en_us.json` 缺失的 `need_beacon` / `need_beacon_lit` 两个键，并修正未激活提示文案。

#### 变更

- 基座材料在被吃掉前 20 tick 开始收缩，材料较少的配方不再出现长时间没有任何视觉反馈的空窗。
- 移除未接线的祭坛光树实体及其渲染器（此前它不参与任何仪式表现）。

### English

Supported version: NeoForge 1.21.1.

#### Added

- The altar ritual gains a "reverse output" stage: after the core item is fully absorbed (tick 612) it leaves the altar, the golden core sprays the product's shards back, and the product settles at tick 662. Previously the product appeared together with the absorption.
- New `BeaconBlockEntityMixin`: a beacon covered by an altar can now compute its pyramid level and be activated in its GUI. The beam is still blocked by the altar and does not pass through the sigil.

#### Fixed

- The altar core item's shards and shrink animation now share one start point: the server records the tick where absorption actually begins and syncs it to the client, which shrinks with a squared falloff (fast first, slow later). No more "shards flying while the item stays full size".
- The beacon is no longer reset to inactive when a ritual finishes — it cannot be re-activated while the altar sits on it, so resetting forced players to dismantle the altar every time.
- Added the missing `need_beacon` / `need_beacon_lit` keys to `en_us.json` and corrected the "beacon not lit" message.

#### Changed

- Pedestal materials start shrinking 20 ticks before they are consumed, so recipes with few materials no longer have long stretches without visual feedback.
- Removed the unwired altar light-tree entity and its renderers (it never took part in any ritual).

## v1.0.0-1.21.1

### 中文

适用于 NeoForge 1.21.1。

#### 新增

- 事件护符首次计数时把事件上下文（目标、维度、枪械、距离、高度、双方生命与效果）快照写进自身 `eventCond`，之后只按这套限定计数；配方匹配改为「记录是否满足配方条件」的门槛语义。
- 祭坛配方补齐显式成就门：48 条配方写上 `advancement`，并补齐 1.21.1 的 advancement 数据（75 个）与成就文案。
- JEI 祭坛页显示成就门标题、信标满层与「核心物品须绑定你」两类硬性条件。
- 祭坛未匹配时改为多行诊断：最接近的配方、缺少的材料、数据不符的基座（带坐标与需要的值）、多余的材料。

#### 变更

- 诊断与 JEI 的 NBT 展示改为游戏内文案：分体道具显示「变体名｛条件｝」，普通物品只列配方用到的 NBT 键。
- 玩家可见文案里的「目标物」统一改称「核心物品」。

### English

Supported version: NeoForge 1.21.1.

#### Added

- Event charms now snapshot their first counted event (target, dimension, gun type, distance, height, both sides' health and effects) into their own `eventCond`; recipes match with threshold semantics against that record.
- Altar recipes now carry explicit achievement gates (48 recipes) with the 1.21.1 advancement data (75 files) and their texts.
- The JEI altar page shows the gate title, the full-beacon requirement and "core item must be bound to you".
- No-match diagnostics are now multi-line: closest recipe, missing materials, pedestals with wrong data (with coordinates and required values), surplus materials.

#### Changed

- NBT display in diagnostics and JEI is now in-game text: split items show "variant name {conditions}", plain items list only the NBT keys the recipe asks for.
- Player-facing wording "目标物" is now "核心物品" (core item).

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