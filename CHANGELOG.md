# 更新日志

发布到 Modrinth / CurseForge 时优先使用本文件里的版本小节，匹配顺序：

1. tag 全名，例如 `## v0.1.0-1.20.1`
2. 去掉前导 `v` 的 tag，例如 `## 0.1.0-1.20.1`
3. gradle.properties 里的 `mod_version`，例如 `## 0.1.0`

同一段落同时用于 GitHub Release、Modrinth 与 CurseForge 的更新说明：发布前改这里就够了，不再从提交历史拼文案。

发布文件名为 `xlvergilbaubles-<mod_version>.jar`；tag 写成 `v<mod_version>-<minecraft_version>`。

## v1.2.7-1.20.1

### 中文

适用于 Forge 1.20.1 (Java 17)。本次构建使用 XLVLib 0.5.8。

- 存储键与命名统一改用 `xlvlib` 命名，不兼容旧存档。
- 创造页改向 XLVLib 的 `LibCreativeTabs` 登记，页 id 使用 `xlfam_` 家族前缀，页内排序与页间相邻链由 Lib 统一管理。
- 适配 XLVLib 0.5.8。

### English

For Forge 1.20.1 (Java 17). Built with XLVLib 0.5.8.

- Storage keys and naming now use `xlvlib` naming; old saves are not compatible.
- Creative tabs register with XLVLib's `LibCreativeTabs` and use `xlfam_` family page ids; within-page sorting and inter-page adjacency are managed by Lib.
- Updated for XLVLib 0.5.8.

## v1.2.6-1.20.1

### 中文

适用于 Forge 1.20.1 (Java 17)。本次构建使用 XLVLib 0.5.6。

- 适配 XLVLib 重构后的武器改装件系统：迁移至完整定义 ID、槽组数据与行为注册，修复改装件适配和战斗后效。
- 普通道具与改装卡接入 XLVLib 统一 tooltip 与稀有度；创造页排序完全交由 Lib 统一处理，按宿主分组并统一稀有度。
- 补齐祭坛配方与 JEI 预览的 `xlvlib_series`，修复变体数据缺失，并在解析变体档位时忽略外部命名空间变体。

### English

For Forge 1.20.1 (Java 17). Built with XLVLib 0.5.6.

- Adapted to XLVLib's refactored weapon modification system: migrated to full definition IDs, slot-group data and behavior registration, and fixed mod adaptation and on-hit effects.
- Standard items and mod cards now use XLVLib's unified tooltips and rarity; creative tab ordering is handled entirely by Lib, grouped by host and unified by rarity.
- Added the `xlvlib_series` data for altar recipes and JEI previews, fixed missing variant data, and ignored foreign-namespace variants when resolving variant tiers.

## v1.2.5-1.20.1

### 中文

适用于 Forge 1.20.1 (Java 17)。本次构建使用 XLVLib 0.5.4。

- 伊甸的「矿物牵引」（默认 V）现在会同时清除以玩家为中心、半径 32 格球形范围内的水、岩浆及其他独立流体方块，包括源头和流动部分。清除时不触发邻居更新，范围外的流体仍可能在后续更新时流入。
- **即使没有矿石也会清除流体**，请留意附近的水池和流体设施。只要搬运了矿石或清除了流体，技能就会进入 10 秒冷却，并显示两项数量。
- 矿石改为逐块搬运，确定落点后才回填原位。没有落点时，矿石留在原处。

### English

For Forge 1.20.1 (Java 17). Built with XLVLib 0.5.4.

- Eden’s ore attraction skill (default: V) now clears water, lava and other standalone fluid blocks within a 32-block sphere around the player. It removes both source and flowing blocks without notifying neighbors. Fluids outside the area can still flow back after later updates.
- **The skill clears fluids even when there are no ores.** Take care near pools and fluid systems. Moving ore or clearing fluid starts the 10-second cooldown and displays both counts.
- Ores now move one block at a time. Each ore stays in place until a destination is found.

## v1.2.4-1.20.1

### 中文

适用于 Forge 1.20.1 (Java 17)。建议搭配 XLVLib 0.5.3。

- 商店目录按 XLVLib 统一的稀有度顺序排列。
- 「天火强化」改由 XLVerGilBaubles 注册，效果 ID 为 `xlvergilbaubles:heaven_fire_apocalypse_buff`。自定义数据包如引用旧 ID，请同步更新。
- 「气息遮蔽」的基础隐身逻辑移至 XLVLib。构建时自动解析兼容的 XLVLib 和 Fused Critical Core 发行版。

### English

For Forge 1.20.1 (Java 17). Recommended with XLVLib 0.5.3.

- The shop catalog now follows XLVLib rarity ordering.
- XLVerGilBaubles now registers the Heaven Fire buff as `xlvergilbaubles:heaven_fire_apocalypse_buff`. Update custom datapacks that reference the previous ID.
- XLVLib now handles base invisibility for Qi Xi Zhe Bi. Builds resolve compatible releases of XLVLib and Fused Critical Core automatically.

## v1.2.3-1.20.1

适用于 Forge 1.20.1，需要 XLVLib 0.5.1。

- **依赖库更名为 XLVLib**：库的 modid 由 `tcclib` 改为 `xlvlib`，本模组同步迁移全部包名、资源命名空间、模型谓词、语言键与 NBT 字段（变体键改为 `xlvlib_variant` / `xlvlib_series`，已安装改装件列表改为 `xlvlib_mods`）。旧存档中的 `tcclib:` 物品与旧 NBT 键不自动迁移，升级前请先备份。
- **战斗结算统一走 XLVLib 共享 combat API**：减伤结算、真我屏障与黑渊白花改用库的统一接口，不再自带混入式减伤挂钩；真我屏障激活期间不会被清除。
- **运行时效果改读已安装改装件**：免疫、减伤与联动效果按武器上实际安装的改装件实时计算；取消安装者属性快照，主手临时属性与事件计数实时求值，卸下或替换逐火之蛾时会联动卸下神之键。
- **神之键联动比例**：未搭配时显示配置值，搭配逐火之蛾后按实际逐火之蛾件属性计算；tooltip 改为功能说明。
- **渲染与同步修复**：真我屏障在玩家开始被追踪与切换维度时重新同步；特效绘制后恢复 GL 渲染状态，修复轮廓高亮与屏障渲染的状态泄漏。
- 清理旧版 Curios 命名与过时的饰品保护标签。
- **天火三档数值加成回归属性修饰符**：T2/T3 的枪械伤害、爆炸伤害与三档点燃改为常驻属性修饰符，T3 的枪械伤害把同组「凯文」虚数抗性的换算并入同一条 `BULLET_GUNDAMAGE`；仅 T1 的血量门枪伤与三档对燃烧目标的增伤留在枪械命中事件里。武器属性加成面板恢复显示天火各项加成。
- **天火燃烧增伤分档**：对燃烧目标的枪伤增伤改为逐档配置 —— T1 +50% / T2 +100% / T3 +200%，移除原来的系列共用键。
- **天火自伤改为单次强制写血**：T1 自损 30% 当前生命、T2 单次透支到配置比例（默认留 1%，保留梵天百兽减免），不再被自身减伤或受击冷却削减；不再施加天火流血与天启延迟 buff，相关配置键、语言键与流血伤害类型标签一并移除。
- **Tooltip 显示调整**：静态属性加成合并为总值并用属性修饰符行显示（天火 T3 枪伤、伊默尔攻伤与生命偷取）；千界一乘恢复「每点幸运提高」的动态公式；苏·天慧改为显示由自身虚数抗性静态算出的总减伤。

For Forge 1.20.1; requires XLVLib 0.5.1.

- **Dependency renamed to XLVLib**: the library mod id changed from `tcclib` to `xlvlib`; all packages, resource namespaces, model predicates, language keys and NBT fields were migrated (variant keys are now `xlvlib_variant` / `xlvlib_series`, installed weapon mods are stored under `xlvlib_mods`). Old `tcclib:` items and NBT keys are not migrated automatically; back up saves before upgrading.
- **Combat resolution routed through the shared XLVLib combat API**: damage mitigation, the Zhen Wo barrier and Heiyuan Baihua now use the library's unified combat interface instead of bundled mitigation mixins; an active Zhen Wo barrier is protected from removal.
- **Runtime effects read installed weapon mods**: immunity, mitigation and synergy effects are computed in real time from the mods actually installed on the weapon. Installer attribute snapshots were removed; temporary main-hand attributes and event counters are evaluated live, and removing or replacing a Flame-Chaser mod uninstalls the linked Divine Key.
- **Divine Key synergy ratio**: shows the configured value when unpaired and is derived from the actual Flame-Chaser piece stats when paired; tooltips now describe the function.
- **Rendering and sync fixes**: Zhen Wo barriers resync when a player starts being tracked or changes dimension; FX drawing restores GL render state, fixing state leaks in outline highlights and barrier rendering.
- Cleaned up legacy Curios naming and obsolete accessory protection tags.
- **Heaven Fire bonuses restored to attribute modifiers**: T2/T3 gun damage, explosion damage and the ignite bonus on all tiers are permanent attribute modifiers again, with T3 folding the same-group "Kevin" Imaginary Resistance conversion into the same `BULLET_GUNDAMAGE` modifier; only T1's health-gated gun damage and all tiers' burning-target bonus stay in the gun hit event. The weapon attribute panel lists these bonuses again.
- **Per-tier burning-target bonus for Heaven Fire**: +50% (T1) / +100% (T2) / +200% (T3), replacing the old series-wide config key.
- **Heaven Fire self-damage is a single forced health write**: T1 loses 30% of current health once; T2 drains directly to the configured ratio (1% left by default, Brahma Beasts reduction preserved). It is no longer reduced by the wearer's own mitigation or hurt cooldown. Heaven Fire Bleeding and Apocalypse Delay are no longer applied; their config keys, language keys and bleeding damage-type tag entries were removed.
- **Tooltip display adjustments**: static bonuses are computed to totals and shown as attribute-modifier lines (Heaven Fire T3 gun damage, Imer attack damage and life steal); Qianjie Yicheng restores the dynamic per-point Luck formula; Su's Tianhui shows the statically computed total damage reduction from its own Imaginary Resistance.

## v1.2.2-1.20.1

适用于 Forge 1.20.1。

- 重做事件刻印：商店出售普通道具「空白刻印」与主条件记录。在祭坛用空白刻印、主条件记录和枪型等限定残片合成对应原有变体的成品；成品从 0 开始计数，主条件记录与空白刻印本身不能安装或计数。
- 可安装标记、安装武器限制和次要条件由刻印配方写入产物。Tooltip 显示主条件、安装条件、次要条件与实际计数；事件记录与空白刻印统一使用记录纸页图标。
- 击杀类事件只读取实际击杀者的主手，枪械击杀与爆头会核对主手武器的 TACZ 注册 id 是否与致死子弹一致。非击杀事件优先读取副手，副手没有对应记录时才回退主手；存活计时与维度到访同样遵守。
- 进阶配方改为要求对应最终记录及其计数门槛；武器提示框继续显示已安装事件改装件的实际计数，存活时间只显示已结算时长。

For Forge 1.20.1.

- Event inscriptions were reworked. The shop sells a Blank Inscription and primary-condition records. Combine them at the altar with gun-type and other qualifying fragments to craft the corresponding existing event variants; new records start at zero and neither blanks nor primary-condition records can be installed or count events.
- The recipe result supplies the installable marker, weapon restrictions, and secondary conditions. Tooltips show the primary condition, installation rule, secondary conditions, and actual count. Event records and blank inscriptions use the record-page icon.
- Kill events read only the actual killer's main hand. Gun kills and headshots also verify that the main-hand weapon's TACZ gun id matches the killing bullet. Non-kill events prefer the off hand and fall back to the main hand only when it has no matching record; survival time and dimension visits follow the same rule.
- Progression recipes now require the corresponding final records and count thresholds. Weapon tooltips continue to show installed event counts, with only settled survival time displayed.

## v1.2.1-1.20.1

适用于 Forge 1.20.1。修复祭坛在卸载区块或停服存档时重新加载宿主区块的问题。卸载不再掉落或清空物品；只有方块实际被替换时才结算。宿主未加载时，自动化暂不取放材料。帕朵系改装件的钓鱼加速现在也支持副手武器，双手不叠加。

For Forge 1.20.1. Fixed altar host chunk loads during chunk unload and server shutdown. Unloading no longer drops or clears items; item settlement runs only when the block is replaced. Automated item handling pauses while the host is unavailable. Pado fishing acceleration now also works from the off hand, without stacking between hands.

## v1.2.0-1.20.1

适用于 Forge 1.20.1，需要 TCCLib 0.4.0。祭坛改用自研特效，中央与外围绘制连续蓝色光带。修复祭坛材料匹配、拆解时的物品退还与仪式中断处理；安装快照按实际安装者属性生成，不再绑定玩家。

For Forge 1.20.1; requires TCCLib 0.4.0. The altar uses the new effect runtime and continuous blue columns. Fixed ingredient matching, dismantling refunds, and interrupted ritual handling. Installation snapshots use the installing player's attributes without permanently binding the item to that player.

## v1.1.2-1.20.1

### 中文

适用于 Forge 1.20.1。神之键 tooltip 文本按 TCC 1.5.7 全面校正；仅文本呈现改动，不涉及数值与结算。

#### 修复

- **神之键 tooltip 文本对齐 TCC 1.5.7**：13 个宿主类 / 37 个变体的效果行、顺序、颜色逐项对齐上游（涤罪七雷、天火圣裁、千界一乘、伊默尔、万物休眠、虚空万藏、往世的苦囚、伊甸之星、地藏御魂、往世的蛇影、羽渡尘、往世的幻梦、黑渊白花）。
- **中英文共用文本直接取自 TCC 1.5.7 语言文件**：`zh_cn` / `en_us` 逐字符一致；修正舍沙、天火三档等大量旧文案错写，补全开镜蓄力、爆头溅射、蛇影溅射等完整说明。
- **天火系列**：三档均恢复「对燃烧中的目标伤害 +50%」；无烬终焉的枪械伤害加成按上游口径并入虚数抗性转化，占位符按文案语义填写实际数值。
- **清理旧神之键效果键**：每个语言文件移除 118 个已不再引用的旧键，补齐缺失的 TCC 1.5.7 对应键。

## v1.1.1-1.20.1

### 中文

适用于 Forge 1.20.1。祭坛支持标签匹配与动态产物（通用附魔合成），修复附魔覆盖与残片客户端显示。

#### 新增

- **祭坛标签匹配**：`ItemReq` 支持 `{"tag": ...}` 写法，可与 `nbt` / `nbt_min` 叠加；JEI 自动轮播标签全成员示例栈，诊断 / KubeJS 全链路适配。标签成员延迟到匹配期解析（1.20.1 配方加载早于标签绑定，解析期不查绑定）。
- **copy_target 动态产物**：`result` 写 `{"type": "xlvergilbaubles:copy_target", "count": ?, "nbt": ?}`，产物物品 = 实际投入的目标物（「铁剑进、铁剑出、只多附魔」）；附魔等内容由配方作者自定，不做等级上限 / 互斥管理。
- **KubeJS 脚本支持 copy_target**：自定义 result 组件（`AltarResult` / `AltarResultComponent`），脚本可写 `{copy_target: true, nbt: ...}`，回写 JSON 与数据包路径对齐。
- **JEI 动态产物展示**：copy_target 配方产物槽轮播目标标签全成员（带配方附魔预览）+「动态产物」提示行 + hover 说明。
- **残片表服务端→客户端同步**：新增 `SyncRecordFragmentsS2CPacket`，登录 / 数据包同步时整表下发，客户端创造页与残片名字不再为空。

#### 修复

- **附魔覆盖抹掉已有附魔**：result 声明的附魔改为与目标物已有附魔**键级合并**（不同 id 保留、同 id 取配方等级），不再整键替换 `Enchantments` 列表。
- **标签配方解析期误杀**：`ofTag` 不再在解析期查标签绑定（1.20.1 配方加载早于 TagLoader，此前所有标签配方被误判「不存在」）；copy_target 展示壳延迟到渲染期取标签首成员。
- **残片客户端不显示具体种类 / 创造页无残片**：残片表此前只在服务端加载，客户端缺同步路径；现照变体 / links 同步机制补齐。

#### 变更

- **网络协议号 11 → 12**：新增残片同步包；部署时两端需同步更新。

## v1.1.0-1.20.1

### 中文

适用于 Forge 1.20.1。祭坛仪式改为「启动即结算」，并补上指南图标 / 崩坏结晶 3D 渲染。

#### 新增

- **祭坛指南自定义图标**：新增 `altar_guide` 物品模型与 16×16 自绘贴图（紫黑封面 + 金色徽记 + 红书签），`book.json` 增加 `"model": "xlvergilbaubles:altar_guide"`，不再使用 Patchouli 默认书图标；指南文本的物品名同步为「祭坛核心 / 刻印台 / 祭坛设计图 / 逐火祭坛」。
- **崩坏结晶 3D 渲染**：新增 bedrock 模型 `models/bedrock/collapse_crystal.geo.json` 与 `client/item` 渲染器（基岩魔方壳 + 中心球面板），替换原来的 2D 贴图模型。

#### 修复

- **祭坛仪式白嫖 / 吞材料**：仪式启动就在 `start` 里真正清空核心槽与 12 座基座（材料快照进动画幽灵 `RitualGhosts` / `AbsorbedTarget`）并算好成品 `pendingResult`；动画期间核心 / 基座右键与物品能力（漏斗等）全部锁死，不能再取回或放入。中断（解散 / 结构被破坏）直接作废、不返还任何东西。
- **`require_owner` 配方启动时未生效**：绑定玩家与操作者不符时现在拒绝开启仪式并提示。
- **产物数量硬编码为 1**：`assembleWithTarget` 改为遵循 `result.count`。
- **基座消耗顺序与光柱不一致**：第 k 拍只清第 k 座基座的幽灵，与基座光柱 `rune_beam_k` 同序；基座物品缩小动画按各自节拍计算。
- **吸收后到落盘前可重开仪式清空成品**：交互锁死 + 启动即结算后此窗口不再存在。

#### 变更

- **祭坛仪式改为「启动即结算」**：材料和目标物在启动那一刻真正消耗，成品当场写入存档；之后 34 秒的基座物品 / 目标物飞入核心 / 成品凝聚全部由幽灵快照 + `timer` 驱动的动画，客户端渲染（`AltarSigilClient`）与 Photon 流光 / 光束（`AltarPhotonEffects`）改读幽灵快照。
- **结构模板自检**：`AltarMultiBlock` 校验模板 palette / 尺寸 13×5×13 / 核心位 / 宿主格 / 12 基座位，不合格拒绝成型并打 warn；`isMatch` 先 `hasChunkAt`，不触发强制区块加载。
- **清理 / 性能**：删除 `AltarPattern` 死代码与 `lock()` 空实现、未使用字段；同步包剔除 `StoredState / HostPos / PosList` 等纯服务端字段（新增同步 `RitualGhosts` / `AbsorbedTarget`）；非宿主格 `clientTick` 不再每 tick `stopAll`，环境音只在宿主格更新；渲染包围盒统一为大盒子（与女仆祭坛一致）；`AltarCoreRenderer` 等文件统一 LF。

## v1.0.9fix2-1.20.1

### 中文

适用于 Forge 1.20.1。v1.0.9fix 的修补版：商店字段面完全对齐 TaczCurios，并修掉祭坛常驻特效跨世界丢失。

#### 变更

- **商店字段面与 TaczCurios 完全一致**：只保留 `item` / `variant` / `currency` / `price` 四个字段，
  撤掉 `count` / `nbt` / `fragment` 三个扩展字段，出货固定 1 件；记录残片用 `variant` 写残片 id，
  语义由宿主物品类型决定。
- **购买按商品配方 id**：请求包里发的是配方 id 而非目录下标（`Line(ResourceLocation, int)`），
  两端排序有差异也不会买错货；价格、货币、货品一律由服务端按 id 重查。
- **货币逐条目生效**：服务端按货币分别校验余额、逐种扣款、失败逐种退回，同一购物车可混用多种货币；
  商品行的价格按条目货币显示。

#### 修复

- **祭坛常驻特效在切世界后消失**：`ACTIVE` 按 `BlockPos` 索引、跨世界不会归零，旧 `FXRuntime`
  仍绑在已卸载的 `Level` 上，导致「返回标题 → 重新进入世界」后 `ensureAmbient` 因
  `ambient` 非空直接返回，法阵光效再也不出现（F3+T 也救不回来，只有 `/xlvb fx reload` 能）。
  现在在 `ClientPlayerNetworkEvent.LoggingOut`（返回标题 / 退服）与客户端 `LevelEvent.Unload`
  （跨维度 / 换存档）时整体复位，并在 `ensureAmbient` 里加了 `Level` 身份校验兜底。
- **资源重载收尾**：`/xlvb fx reload` 保留；`.fx` 仍由启动期生成到 `ldlib/` 并注册为内置包，
  本版没有把特效资源打进 jar。

## v1.0.9fix-1.20.1

### 中文

适用于 Forge 1.20.1。v1.0.9 的修补版：商店整体换成数据包，玩家可见的玩法不变。

#### 变更

- **商店彻底改为数据包**：新增配方类型 `xlvergilbaubles:shop_entry`，每个商品一个文件
  {@code data/xlvergilbaubles/recipes/shop/*.json}，字段与 TaczCurios 的 `tcc:shop_entry` 一致
  （`item` / `variant` / `currency` / `price`，出货 1 件）。条目随原版配方同步，`/reload` 生效。
- **购买按商品 id**：请求包里发的是配方 id 而非下标，两端目录排序有差异也不会买错货；
  价格、货币、货品一律由服务端按 id 重查。
- **不再有目录同步包**：客户端直接读本端配方表（`XlShopClientCatalog`），删掉
  `SyncShopCatalogS2CPacket` 与相关快照链路，少一个包、少一处会过期的状态。
- **货币改为逐条目**：同一个购物车可以混用多种货币，服务端按货币分别校验余额、逐种扣款、
  失败逐种退回；结算回执只带结果码，余额由客户端按背包现数。
- **上架 35 件商品**：14 个事件大类底货 + 21 片记录残片，价格写在各自条目的 `price` 里。

#### 修复

- **记录残片换贴图**：改为撕页 + 墨迹行 + 青色符文 + 金色封印，不再复用计数素材的贴图。

## v1.0.9-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 变更

- **事件饰品改为「基础变体 + 记录残片铭刻」**：商店只按事件大类上架 14 个底货（击杀 / 枪杀 / 爆头 / 维度到访 / 连续存活 / 钓鱼 / 吃鱼 / 挖掘 / 合成 / 交易 / 繁殖 / 袭击 / 巨人杀手 / 矮人之敌），其余 48 个限定变体的 `shopPrice` 置 0 下架；具体条件改由**记录残片**在祭坛上铭刻得到。创造页同步只列在售底货。
- **记录残片**：新增物品 `xlvergilbaubles:record_fragment`（单道具 + NBT 区分种类），条件定义在数据包 `data/<ns>/record_fragments/*.json`，`/reload` 生效；内置 21 片（8 目标 / 5 枪械 / 3 维度 / 距离 / 高度 / 2 生命 / 隐匿），tooltip 直接写出「写入条件」。
- **祭坛铭刻配方**：21 条单片 + 30 条组合，覆盖 74 条祭坛配方实际要求的全部 30 个门槛；组合配方按门槛字段数摆对应片数（例：狙击枪 + 末影龙 + 距离 ≥100 摆 3 片）。产物条件写在 `result.nbt` 里，是真实 JSON 配方，运行时不做动态拼装。
- **74 条祭坛配方材料迁移**：具体变体改为「基础变体 + `eventCond` 门槛」，即玩家必须先铭刻出对应条件才能满足配方。
- **生命门槛按侧区分**：`attacker` 侧比击杀那一刻的当前血量（`getHealth`），`victim` 侧比目标最大生命（`getMaxHealth`）——死亡瞬间目标血量已归零，只有最大生命还有意义。

#### 修复

- **JEI / 预览显示「数据缺失，此物品无效」**：`target` / `result` 为兼容任意变体只写 `item` + `eventCond`，是裸变体宿主。新增 `VariantDisplay`，给预览栈补基础变体 `event_kill`；真实合成产物仍继承祭坛槽里那件饰品的变体，不受影响。
- **实体与效果名被整合包改写后显示空白**：「限定目标」「击杀时自身效果」等行改为自建词条优先（`tooltip.xlvergilbaubles.entity.*` / `effect.*`），原版键兜底，不再受其它模组语言包影响。
- **限定条件行太暗**：`限定枪械 / 目标 / 维度 / 距离 / 高度 / 自身生命 / 目标生命 / 效果` 由暗灰改红色。
- `curio_variants` 92 个文件行尾统一为 LF（原为 CRLF）。

#### 注意

- **旧存档里的限定变体不会失效**：48 个变体文件仍保留（名称、tooltip、配方门槛引用都还在），只是不再上架、创造页也不列。
- 铭刻在祭坛进行：核心槽放任意底货饰品，基座按配方摆对应残片；祭坛要求材料件数**恰好相等**，多一片少一片都不触发。

## v1.0.8-1.20.1

### 中文

适用于 Forge 1.20.1。

**版本号固定为 1.0.8**：本项目不再单独发 1.0.9 / 1.0.10，构建产物统一为 `xlvergilbaubles-<mod_version>.jar`。

#### 变更

- **事件饰品限定改为「商店出厂定型」**：旧机制是首次计数时把那次击杀的上下文（枪型/目标/维度/距离…）快照写进饰品自身 `eventCond`，之后只按快照计数——买到手之前无法预知限定。现在商店造货时直接把变体的 `eventCond` 写进物品 NBT，**买到的那一刻限定就确定**；计数只判定、不再写任何快照。想要别的限定就买对应的那一枚。
- **枪械类型细分为 8 种**：手枪 / 步枪 / 射手步枪（dmr）/ 冲锋枪 / 重型武器 / 机枪 / 狙击枪 / 霰弹枪。事件计数保留 TACZ 原始类型，不再把 dmr 归一成 rifle（tcclib「手持生效」口径不变）。
- **商店上架 43 个限定变体**：gunkill / headshot 各 8 枪型、维度×枪型 5 组、目标/数值特化（凋灵、手枪屠龙、高空屠龙、远距屠龙、隐匿屠龙、重火力屠龙/凋灵、步枪亡灵等）、kill 维度/目标、界域行者下界/末地、健硕讨伐凋灵、残血终结末影龙。43 条祭坛配方全部改指向对应变体，每条进化链都有可买的材料；通用版保留为「不限定」。
- **界域行者限定版只在目标维度记录到访**；创造页拿到的事件饰品同样带出厂限定，与商店货一致。
- **tooltip 补齐限定行**：距离 / 高度 / 双方生命 / 效果门槛现在都会显示；lang 补 dmr / smg，rpg 文案对齐 tcclib「重型武器」。

#### 修复

- **祭坛未匹配只报一句笼统提示**：核心物放上祭坛、基座材料对不上任何配方时，此前只发「逐火祭坛没有反应：刻印台上的材料不构成任何配方。」，玩家看不出是计数差一次还是拿错了变体。现已恢复多行诊断：最接近的那条配方、缺少的材料（形如「缺少：虫豸讨伐｛计数≥20｝」）、数据不符的基座（带坐标与「需要 X，现有 Y」）、多余的材料。
- **事件饰品 tooltip 的怪物类别回退成英文原文**：`mob_type:` 只译了 `undead`，补齐 `mob_type.arthropod` = 节肢动物、`mob_type.water` = 水生生物、`mob_type.illager` = 灾厄村民。

#### 注意

- **旧存档里已「首杀定型」的饰品不再被祭坛认作限定材料**：它们的 `eventCond` 是旧事件快照、变体 id 也是通用版，与新限定变体不匹配。这是机制切换的预期代价，重新购买对应变体即可。

### English

Supported version: Forge 1.20.1.

**Version is pinned to 1.0.8**: there are no separate 1.0.9 / 1.0.10 releases.

#### Changed

- **Event charm restrictions are now factory-set at purchase**: the old mechanic snapshotted the first counted kill's context (gun type / target / dimension / distance…) into the charm's own `eventCond` and only counted within that snapshot — you could never know the restriction before buying. The shop now writes the variant's `eventCond` into the item NBT when building the goods, so **the restriction is fixed the moment you buy it**; counting only checks conditions and never writes snapshots. Want a different restriction? Buy that variant.
- **Gun types split into 8**: Pistol / Rifle / DMR / SMG / Heavy Weapon / Machine Gun / Sniper / Shotgun. Event counting keeps TACZ's raw types and no longer folds dmr into rifle (tcclib's "held-item" semantics unchanged).
- **43 restricted variants on sale**: gunkill / headshot × 8 gun types each, 5 dimension×gun combos, target/numeric specials (Wither, pistol dragon kills, high-altitude / long-range / hidden dragon kills, heavy dragon/Wither, rifle undead…), kill dimension/target variants, Nether/End Realm Walkers, healthy Wither hunt, weakened Ender Dragon. All 43 altar recipes now point at the matching variant, so every evolution chain has purchasable materials; generic versions remain "unrestricted".
- **Restricted Realm Walkers only record visits in their target dimension**; creative-tab event charms carry the same factory restrictions as shop goods.
- **Tooltip shows all restriction lines**: distance / height / both sides' health / effects; lang adds dmr / smg, rpg wording aligned with tcclib "Heavy Weapon".

#### Fixed

- **A mismatched altar reported only one generic line**: restored the multi-line diagnostics (closest recipe, missing materials such as `Missing: …{count ≥ 20}`, pedestals with mismatched data including coordinates and "needs X, has Y", surplus materials).
- **Monster categories fell back to raw English** in the event charm tooltip; added `mob_type.arthropod` = 节肢动物, `mob_type.water` = 水生生物, `mob_type.illager` = 灾厄村民.

#### Note

- **Charms already "locked by first kill" in old saves no longer count as restricted altar materials**: their `eventCond` is an old event snapshot on a generic variant id, which does not match the new restricted variants. This is the expected cost of the mechanic switch — just buy the matching variant again.


## v1.0.7-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 新增

- **伊甸·矿物牵引（默认 V）**：佩戴伊甸 / 璀耀之歌 / 黄金任一即可发动。以玩家为球心、半径 32 扫描 `#forge:ores`，把矿石沿「原位置→玩家」的方向径向牵引到身边 1~8 格；原地回填石头 / 深板岩 / 下界岩，落点直接替换（**基岩不破坏**）；每次 10 秒独立冷却，与光环技能（默认 B）互不影响。提示里显示的数量是**实际放下**的方块数。
- 网络协议版本 8 → 9。

#### 修复

- **虚数侵染被放大**：删除「任何虚数伤害都施侵染」的全局观察者，恢复旧版「仅枪伤自动施加 + 近战饰品显式调用」；支配之键、羽渡尘、凡尘难渡不再凭空叠层。
- **虚空万藏系列附加伤害**：改回魔法伤害入口，不再被目标虚数抗性缩放；原始统括不再双重缩放；T3 侵染补显式调用。
- **真我结界 tooltip**：承伤百分比方向修正为「减伤」，与物品自带行一致。
- **凯文系适应层**：三档改回独立 id、卸下时注销层数、补 `BYPASSES_INVULNERABILITY` / `BYPASSES_EFFECTS` 过滤。
- **七雷蓄力**：曲线回归整秒阶梯（HUD 同步）。
- **羽系门槛**：护甲/移速恢复为仅主手狙击枪生效。
- **受击冷却**：改在 `LivingDamageEvent` 把伤害置 0（击退/动画照常；护甲损耗与旧版一致），完全免伤不再启动冷却。
- **拉之眼**：崩解不再要求手持霰弹枪。
- **黑渊白花**：枪击路径的侵染恢复无条件施加；近战路径补侵染。
- **救世**：装备瞬间补发一次抗性提升（要求主手手枪）。
- **文案**：与 1.21.1 同步修正方向/名词/百分号/数值口径约 25 处，删除约 70 条死键。
- **移除 tooltip 的「服务端同步」配置回显行**（与物品自带描述重复）。
- **祭坛法阵偶发贴图错乱**：法阵的自定义 RenderType 此前每次调用都新建一条，导致同一帧内 GL 纹理绑定被反复改写、收尾顺序随可见层数变化，偶尔出现材质显示错误。改为按贴图缓存（与 1.21.1 一致），渲染效果不变。

#### 注意

- **协议版本 9**：新旧包不能混连，客户端与服务端需同时更新。
- **虚数抗性成长已按设计删除**：旧存档攒下的成长值不再生效。
- 矿物牵引一次性遍历 65³ 方块，服务器上单次约数十毫秒；矿极密集时可能有轻微顿卡。

### English

For Forge 1.20.1.

#### Added

- **Eden: Attract Ores (default V)**: available while wearing Eden / Radiant Song / Gold. Scans a 32-block sphere for `#forge:ores`, pulls each ore radially toward the player (1–8 blocks out), replacing the target block directly (**bedrock is never broken**) and back-filling the source with stone / deepslate / netherrack. 10s independent cooldown, separate from the aura skill (default B). The count shown is the number of blocks actually placed.
- Network protocol 8 → 9.

#### Fixed

- **Imaginary infection over-applied**: the global "any imaginary damage infects" observer was removed; infection is again gun-hit driven plus explicit per-item calls.
- **Void Archive bonus damage** reverted to the magic-damage entry so it is no longer scaled by the target's imaginary resistance; the T3 form no longer double-scales; T3 infection is applied explicitly.
- **True Self barrier tooltip**: the "damage taken" percentage now reads as damage reduction.
- **Kalpas adaptation**: per-tier ids restored, stacks unregistered on unequip, bypass damage-type filter added.
- **Seven Thunders charge curve** back to whole-second steps (HUD aligned).
- **Raven line**: armour/speed bonuses require a sniper in the main hand again.
- **Hurt cooldown** now zeroes the damage in `LivingDamageEvent` (knockback/animation still resolve; armour wear matches the old build); fully mitigated hits no longer start the cooldown.
- **Eye of Ra**: collapse no longer requires a shotgun.
- **Black Abyss White Flower**: gun-path infection unconditional again; melee path applies infection.
- **Salvation**: re-applies the resistance buff on equip (requires a pistol in the main hand).
- **Text**: ~25 direction/term/percent fixes synced with 1.21.1 and ~70 dead keys removed.
- Removed the "server sync" tooltip echo lines.
- **Occasional altar sigil texture corruption**: the sigil's custom RenderTypes were rebuilt on every call, so GL texture bindings were rewritten repeatedly within a single frame and their teardown order varied with the number of visible layers, occasionally showing the wrong texture. They are now cached per texture (matching 1.21.1); visuals are unchanged.

#### Notes

- **Protocol 9**: old and new builds cannot be mixed; update client and server together.
- **Imaginary resistance growth was deliberately removed**; stored growth values no longer apply.
- Ore attraction walks 65³ blocks in one go (tens of ms on a server); very dense areas may hitch briefly.

## v1.0.6-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 变更

- **祭坛特效全面 Photon 化**：基座→核心的多彩拖尾能量流、三层反向旋转光刃环、合成时的脉冲扩散波纹、升腾光柱与核心光晕，全部由 Photon 渲染（.fx 资源，`/photon_editor` 可调参、`/xlvb fx reload` 热重载）。
- **法阵常驻 + 合成叠加**：成型后法阵贴图/符文/环流等常驻显示（符文全亮+整体旋转）；脉冲波纹、升腾光柱、基座光柱与符文牌仅合成时出现，基座符文牌按节拍顺时针逐个点亮。
- **渲染范围与可见性**：祭坛模型渲染范围提升到 128 格；超出范围模型不渲染时常驻特效一并停止，避免远处孤儿粒子。
- **依赖收归 tcclib**：强制 tcclib ≥0.1.7；Photon/LDLib 运行期在场经 tcclib 的 required 声明与 CF relations 保证，xlvb 清单只 required tcclib，Photon 版本由 tcclib 单点钉死。

#### 修复

- **踩自定义方块落地粒子紫黑**：`altar_structure` 原用 air 模型（无 particle 纹理），补含 quartz particle 纹理的模型。
- **CI 发布缺 tcclib 依赖关系**：CurseForge relations 补 `tcc-lib` requiredDependency，玩家/启动器现在能看到并自动装 tcclib。

#### 注意

- **必须使用 tcclib 0.1.7 或更高**（Photon/LDLib 的 required 声明自 0.1.7 起），并自行安装 Photon 1.1.17+ 与 LDLib（Photon 为 CC BY-NC-SA 非商用，不内嵌）。

### English

For Forge 1.20.1.

#### Changed

- Altar VFX fully migrated to Photon: multicolor trailing energy streams, three counter-rotating blade rings, crafting pulse waves, ascend pillar and core halo (.fx assets, editable via `/photon_editor`, hot-reload via `/xlvb fx reload`).
- Sigil now persistent once formed (runes fully lit + rotating); pulse/pillar/pedestal beams & rune plates only appear during crafting, pedestal runes light up clockwise in sequence.
- Model render distance raised to 128 blocks; ambient FX stop when the model is out of range.
- Dependencies consolidated under tcclib: require tcclib ≥0.1.7; Photon/LDLib presence guaranteed by tcclib's required declarations and CF relations.

#### Fixed

- Purple-black landing particles on custom blocks (altar_structure now has a particle texture).
- CI CurseForge relations now include `tcc-lib` as requiredDependency.

#### Notes

- Requires tcclib 0.1.7+ plus self-installed Photon 1.1.17+ and LDLib (Photon is CC BY-NC-SA, not bundled).

## v1.0.5-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 变更

- **祭坛模型改用官方 SimpleBedrockModel 库**：删除自带的 bedrock 解析器（19 个类，其中含 296 行零调用的 `AbstractBedrockModel`）与 `AltarBedrockModel`，改由 tcclib 内嵌的官方库负责解析、坐标系转换、Sodium 快速路径与资源重载；本模组只剩模型注册（`AltarBedrockModels`）。
- **修掉两处隐患**：旧实现在加载失败时没有失败标记，BER 每帧都会重读 classpath 流并解析一次、再打一条 ERROR，日志与帧率都会被拖垮；`format_version` 两种判断都不命中时会静默产出零骨骼模型，画面上什么都不显示且无提示。
- **渲染坐标简化**：从 `translate(-6, 21, -6) + scale(16) + rotateZ(180)` 变为 `translate(-6, -3, -6) + scale(16)`。官方库已内建 Bedrock 左手系到 MC 右手系的转换，且根骨骼 pivot 不再套实体的 24 单位约定，那两处补偿因此不再需要。

#### 修复

- **祭坛整座模型不渲染**：本版把模型注册迁到 `AltarBedrockModels` 时，`@Mod.EventBusSubscriber` 未指定总线。Forge 该注解默认 `Bus.FORGE`（game bus），而 `RegisterBedrockModelEvent` 是 mod bus 事件（`implements IModBusEvent`），注册回调从未被调用、模型 ID 未进库的加载清单 —— 祭坛能成型、法阵与核心正常，但 269 格的整座结构完全不渲染。现显式声明 `bus = Bus.MOD`。
- 顺带补上**模型加载结果日志**：库的 `prepare()` 成功分支不打日志，所以「日志里没有 Loading」并不能说明成功 —— 这个盲区正是本问题未被早发现的原因。现在资源重载收尾会输出 `[altar-model] reload done: altar loaded=…`，失败时额外给出警告与排查提示。

#### 注意

- **必须使用 tcclib 0.1.6 或更高**。基岩版模型库由 tcclib 以 jarJar 内嵌提供，旧版 tcclib 没有它，加载器会在启动时直接报缺依赖。
- 视觉表现与 1.0.4 一致，模型文件 `altar.geo.json` 未改动。

### English

For Forge 1.20.1.

#### Changed

- **The altar now uses the official SimpleBedrockModel library**: the bundled bedrock parser (19 classes, including a 296-line `AbstractBedrockModel` with zero callers) and `AltarBedrockModel` are gone. Parsing, coordinate conversion, the Sodium fast path and resource reloading are handled by the library that tcclib bundles; this mod only registers the model (`AltarBedrockModels`).
- **Two latent bugs fixed**: the old loader had no failure marker, so every frame re-read the classpath stream, re-parsed it and logged another ERROR - both the log and the frame rate suffered. And when neither `format_version` branch matched, it silently produced a model with no bones: nothing rendered and nothing warned.
- **Simpler render transform**: `translate(-6, 21, -6) + scale(16) + rotateZ(180)` became `translate(-6, -3, -6) + scale(16)`. The library already converts Bedrock's left-handed space to Minecraft's right-handed one and no longer applies the entity-style 24-unit pivot convention, so both workarounds are gone.

#### Fixed

- **The whole altar structure was not rendered**: this release moved model registration into `AltarBedrockModels` without specifying a bus. Forge's `@Mod.EventBusSubscriber` defaults to **`Bus.FORGE` (the game bus)**, while SimpleBedrockModel's `RegisterBedrockModelEvent` is a **mod bus** event (`implements IModBusEvent`), so the register callback was never invoked and the model id never entered the library's load list - the altar could still form, the sigil and core still drew, but the 269-cell structure itself was invisible. It now declares `bus = Bus.MOD` explicitly.
- Added a **model load result log**. The library's `prepare()` does not log on success, so "no Loading line in the log" did not mean success - which is exactly why this defect was not caught earlier. A resource reload now reports `[altar-model] reload done: altar loaded=…`, with a warning and hint when it fails.

#### Notes

- **Requires tcclib 0.1.6 or newer.** The bedrock model library ships inside tcclib via jarJar; older tcclib builds lack it and the loader refuses to start.
- Visuals are identical to 1.0.4; `altar.geo.json` is unchanged.

## v1.0.4-1.20.1

### 中文

适用于 Forge 1.20.1。本版为**特效更新**：祭坛合成仪式的视觉全面升级，所有材质图案不变。

#### 变更

- **法阵辉光**：外框、12 符文、中心花与基座符牌各叠一层真加法混合（SRC_ALPHA/ONE）的辉光，整阵共用一条慢正弦「呼吸」；法阵平面下垫金色径向底晕，中心花 ±1.5% 呼吸缩放，悬浮花下加紫色软光。
- **悬浮动画**：基座符牌与祭坛/基座上的物品轻轻上下浮动（12 钟位相位错开），物品脚下加一圈能量光圈。
- **碎屑轨迹重做**：吸收碎屑从直线改为随机贝塞尔弧线 —— 缓入加速（越靠近核心越快）、翻滚自旋、末段缩小淡出，读作「旋着被吞进核心」。寿命与落点不变，仪式时序零改动。
- **金色核心升级**：脉动缩放 + 放大 1.45 倍的反向慢转能量壳 + 正对相机的径向光晕 + 双倾角轨道环 + 祭坛到核心的竖直光柱；吸收收尾（tick 612）前后 8 tick 白闪。
- **能量光束**：吸收期每个还有材料的基座到核心一条脉动软光束，祭坛目标物到核心一条竖束。
- **冲击波**：成品落定那一拍，一圈金环从祭坛向外扩散淡出。
- **环境粒子**（客户端本地生成，不占带宽）：附魔符文字流从基座归巢向核心、法阵边缘缓缓下飘的火花、吸收收尾与成品落定两拍的粒子爆发。
- **结构光照**：整座模型夜间方块光照垫底到 8，金块/钻石块不再糊黑。

#### 注意

- 所有现有材质图案一个像素未动；新增贴图仅一张径向软辉光 `textures/block/altar/glow.png`。
- 纯客户端观感升级：仪式时序、网络同步、配方逻辑全部不变，服务端可不更新。

### English

For Forge 1.20.1. This is a **VFX update**: the altar ritual visuals were overhauled while every material pattern stays untouched.

#### Changed

- **Sigil glow**: the frame, all 12 runes, the central flower and the pedestal rune plaques each get an additive-blended (SRC_ALPHA/ONE) glow pass sharing one slow breathing sine; a golden radial halo underlays the sigil plane, the central flower breathes ±1.5% in scale, and a soft purple glow sits under the floating bloom.
- **Floating motion**: pedestal plaques and displayed items bob gently (phase-offset per clock position), with a small energy glow disc under each item.
- **Shard trajectories reworked**: absorption shards now fly along randomized quadratic Bezier arcs with ease-in acceleration, tumbling roll, and shrink/fade near the core - "swirled into the core" instead of sliding pixels. Lifetime and landing point unchanged; ritual timing untouched.
- **Golden core upgraded**: pulsing scale, a 1.45x counter-rotating energy shell, a camera-facing radial halo, two tilted orbit rings, and a vertical light pillar from altar to core; a white flash around the absorption finish (tick 612).
- **Energy beams**: during absorption, each pedestal still holding material projects a pulsing soft beam to the core, plus a vertical beam from the altar target.
- **Shockwave**: a golden ring expands and fades from the altar the moment the result lands.
- **Ambient particles** (client-side only): enchanting glyphs streaming from pedestals to the core, sparks drifting down from the sigil rim, and particle bursts at absorption finish and result landing.
- **Structure lighting**: block light floored at 8 for the whole model at night so gold/diamond blocks no longer go black.

#### Notes

- Not a single pixel of any existing material pattern changed; the only new texture is the radial glow `textures/block/altar/glow.png`.
- Purely visual: ritual timing, network sync and recipe logic are unchanged; servers may skip this update.

## v1.0.3-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 变更

- **祭坛改为模板驱动的多方块结构**：结构定义在 `data/xlvergilbaubles/structures/altar.nbt`（13×5×13，269 格），结构比对与发放都读同一份模板，不再由代码推导。成型后拿祭坛设计图右键任意一格即可解散，269 格逐格还原成玩家原本放的方块。
- **整座结构改由一个 Bedrock 几何模型渲染**：模型在 `models/bedrock/altar.geo.json`，以祭坛方块下方一格为宿主统一绘制；法阵、金色核心、物品与碎屑共用同一套坐标基准。
- **成型后在祭坛方块正上方一格放 `minecraft:light[level=15]`**，整座祭坛因此有亮度；解散时同格清理。不给占位方块加 `lightLevel`，避免 269 格全部当发光方块。
- **祭坛 / 基座 / 计数素材台三个方块模型重做**：材质统一收到 `textures/block/altar50/`。计数素材台改成方鼎形制 —— 铜绿器身配金口沿、四足与双立耳，器口是真实空腔。
- **方块改名**：`altar` 显示为「祭坛核心」，`pedestal` 显示为「刻印台」，`altar_structure` 显示为「逐火祭坛」。
- **成型 / 解散 / 失败不再弹文字提示**：成型与解散本来就有音效，动作栏文字是多余的。

#### 修复

- 计数素材台的粒子环移除（原先每 6 tick 生成 44 枚深蓝 dust 围成一圈）。
- 祭坛粉色花瓣落到主槽物品所在高度；收场音改成信标升调叠一层附魔台余韵。
- fusedcrit 的 CurseForge 坐标换成新项目（该项目改过名，slug 与 fileId 都变了）。
- 构建：去掉 `mavenLocal` 解析源与 `-PlocalTcclib` 通道，前置模组统一走 CurseForge 分发。

#### 注意

- 旧存档里已经摆好的祭坛不会自动成型，需要拿祭坛设计图右键一次。
- 信标不再参与祭坛：`BeaconBlockEntityMixin` 已删除，信标压在祭坛下方不会再被强制激活。

### English

#### Changed

- **The altar is now a template-driven multiblock**: the structure lives in `data/xlvergilbaubles/structures/altar.nbt` (13x5x13, 269 blocks). Matching and construction read the same template, so nothing is derived in code any more. Once formed, right-clicking any of its cells with the Altar Blueprint disbands it and restores all 269 cells to the blocks the player placed.
- **The whole structure is drawn by a single Bedrock geometry model** (`models/bedrock/altar.geo.json`), rendered from the cell below the altar block. The sigil, the golden core, the displayed items and the shards all share that one coordinate frame.
- **Forming places `minecraft:light[level=15]` one block above the altar block**, so the altar lights its surroundings; disbanding clears it again. The placeholder block does not get a `lightLevel`, which would turn all 269 cells into light sources.
- **The altar, the pedestal and the counting bench got new block models**: their textures now share `textures/block/altar50/`. The counting bench became a square ding - oxidised copper body with gold rim, four legs and two loop handles, and a genuinely hollow mouth.
- **Renamed blocks**: `altar` shows as "Altar Core", `pedestal` as "Engraving Pedestal", `altar_structure` as "Flame-Chasing Altar".
- **Forming, disbanding and failing no longer print chat messages**; the sounds remain.

#### Fixed

- The counting bench's particle ring is gone (44 dark-blue dust particles every 6 ticks).
- The altar's pink bloom now sits at the main-slot item height, and the closing sound is a beacon rising chord with an enchanting-table tail.
- The fusedcrit CurseForge coordinate now points at the renamed project (slug and fileId both changed).
- Build: `mavenLocal` resolution and the `-PlocalTcclib` channel were removed; prerequisites are distributed through CurseForge only.

#### Notes

- Altars already built in existing worlds are not formed automatically; right-click once with the Altar Blueprint.
- The beacon no longer takes part in the altar: `BeaconBlockEntityMixin` is gone, so a beacon under the altar is not force-activated any more.

## v1.0.2-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 变更

- **适配 TCC Lib 0.1.5 的变体 id 改造**：变体 id 在库内已收口为 `ResourceLocation`——在 NBT 读取边界一次性 `tryParse`，解析失败即视为「无变体」，`VariantDatapackSource.get(String)` 与裸 path 支持一并移除。
  - 删除 `KeyTier.tierOf(String)` 与 `KeyTier.normalizeId`：三仓实测零调用，四条业务路径（装备补键 / 卸下权限 / 复制判定 / 伤害结算）走的都是 `tierOf(ItemStack)`。
  - 删除 `XlCurioDelivery.variantStack(String)`：零调用，发奖逻辑改由调用方直接给 `ResourceLocation`。
  - `ItemVariantKey`、`XlvbImmunityEvents`、`XlCreativeTab`、`XlShopEntry` 的变体 id 取值改用 `ResourceLocation`。
- Fused Critical Core 改为独立必需依赖（随 TCC Lib 0.1.5 一起改走 CurseForge 坐标），不再由 TCC Lib 以 jarJar 内嵌。
- **祭坛配方支持 KubeJS 脚本**：祭坛配方不再只能写数据包，「12 个基座 + 祭坛槽」的完整语义搬到了脚本侧。
  - 新增配方组件 `xlvergilbaubles:item_req`，保留 `nbt_min` 数值下限（如「event_count ≥ 50」）——原版 `ItemStack` 组件表达不了这一层。
  - 脚本用法：`event.recipes.xlvergilbaubles.altar(材料, 产物[, 目标物[, 进度[, 是否要求绑定]]])`。材料既可以是 `'minecraft:diamond'`，也可以是 `{ item: 'xlvergilbaubles:event_charm', nbt_min: { event_count: 50 } }`。
  - KubeJS 是**可选软依赖**：插件类由 jar 根的 `kubejs.plugins.txt` 发现，没装 KubeJS 的服根本不会加载它，也不会 `NoClassDefFoundError`；发布 jar 不含 KubeJS 代码，`mods.toml` 不声明。
- **修复祭坛配方在 JEI 里的产物显示紫黑**：74 个配方 JSON 的 `tcc_variant` 全部改写为全限定 id（`xlvergilbaubles:aomie`）。变体 id 收口为 `ResourceLocation` 后裸 path 不再解析，产物栈上的变体因此丢失。

#### 注意

- **必须同时把 TCC Lib 升到 0.1.5**：0.1.4 及更早的库没有本次使用的类型，混装会在启动时抛 `NoSuchMethodError`。
- **需要新建存档**：旧存档里以裸 path 保存的 `tcc_variant` 值不再被解析，对应饰体会变成无效变体。
- 装了 KubeJS 时，脚本里写祭坛材料请用全限定变体 id（`xlvergilbaubles:aomie`），裸 path 不会匹配。

### English

Supported version: Forge 1.20.1.

#### Changed

- **Adapted to the TCC Lib 0.1.5 variant-id rework**: variant ids are now narrowed to `ResourceLocation` — parsed once at the NBT read boundary, with a parse failure meaning "no variant". `VariantDatapackSource.get(String)` and bare-path support are gone.
  - Removed `KeyTier.tierOf(String)` and `KeyTier.normalizeId`: measured zero call sites across all three repos, and all four business paths (cap-counter refill on equip, unequip permission, duplication check, damage settlement) go through `tierOf(ItemStack)`.
  - Removed `XlCurioDelivery.variantStack(String)`: zero call sites; granting now passes a `ResourceLocation` directly.
  - Variant id lookups in `ItemVariantKey`, `XlvbImmunityEvents`, `XlCreativeTab` and `XlShopEntry` now use `ResourceLocation`.
- Fused Critical Core is now a standalone required dependency (moved to CurseForge coordinates together with TCC Lib 0.1.5); it is no longer jarJar-embedded by the library.
- **Altar recipes are now scriptable through KubeJS**: recipes no longer have to be datapack JSON — the full "12 pedestals + altar slot" semantics moved to the script side.
  - New recipe component `xlvergilbaubles:item_req`, keeping the `nbt_min` numeric floor (e.g. "event_count ≥ 50") that the built-in `ItemStack` component cannot express.
  - Script usage: `event.recipes.xlvergilbaubles.altar(ingredients, result[, target[, advancement[, require_owner]]])`. An ingredient is either `'minecraft:diamond'` or `{ item: 'xlvergilbaubles:event_charm', nbt_min: { event_count: 50 } }`.
  - KubeJS is an **optional soft dependency**: the plugin class is discovered through `kubejs.plugins.txt` at the jar root, so servers without KubeJS never load it and never see `NoClassDefFoundError`. The published jar contains no KubeJS code and `mods.toml` does not declare it.
- **Fixed altar recipes rendering a purple/black result in JEI**: all 74 recipe JSONs now write `tcc_variant` as a fully qualified id (`xlvergilbaubles:aomie`). Bare paths stopped resolving once variant ids were narrowed to `ResourceLocation`, which dropped the variant from the result stack.

#### Note

- **TCC Lib must be upgraded to 0.1.5**: 0.1.4 and earlier lack the types used here; mixing versions throws `NoSuchMethodError` at startup.
- **A fresh world is required**: `tcc_variant` values saved as bare paths are no longer parsed, so those items become invalid variants.
- When KubeJS is installed, write altar ingredients with fully qualified variant ids (`xlvergilbaubles:aomie`); bare paths will not match.

## v1.0.1hotfix-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 修复

- 进度条件里的物品 NBT 写成裸路径（`tcc_variant:"aponia"`），与物品实际的完整 id（`xlvergilbaubles:aponia`）不匹配，导致获得饰品后对应成就永不触发。
- 进度前置锁的 `requirements` 误写成组内 OR，导致进服后所有进度被链式点亮；改为组间 AND。
- 系列首档进度错误地以「真我之路」为前置，改挂根节点，真我之路不再阻塞后续成就。

#### 变更

- 「真我之路」达成条件改为累计获得 24 个顶级饰品（22 个 T3 + 2 个 special）。
- 真我 / 黑渊白花的祭坛配方锁定「真我之路」成就。
- 产物文件名改为 `xlvergilbaubles-<mod_version>-<minecraft_version>.jar`。

> 旧存档说明：本次调整了进度结构，旧存档请执行 `/advancement revoke @s from xlvergilbaubles:tcc_root` 后重新触发。

### English

Supported version: Forge 1.20.1.

#### Fixed

- Advancement item NBT used bare paths (`tcc_variant:"aponia"`) that never matched the full item ids (`xlvergilbaubles:aponia`), so obtaining a curio never granted its advancement.
- Prerequisite gating used per-group OR in `requirements`, which let the whole tree light up on login; each criterion is now its own AND group.
- Series entry advancements incorrectly used "Path of True Self" as their prerequisite; they now hang off the root node.

#### Changed

- "Path of True Self" now requires owning all 24 top-tier curios (22 T3 + 2 special).
- The True Self / Black Abyss White Flower altar recipes are gated behind "Path of True Self".
- Shipped jar is now named `xlvergilbaubles-<mod_version>-<minecraft_version>.jar`.

> Old saves: the advancement layout changed. Run `/advancement revoke @s from xlvergilbaubles:tcc_root` to reset.

## v1.0.1-1.20.1

### 中文

适用于 Forge 1.20.1。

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

Supported version: Forge 1.20.1.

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

## v1.0.0-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 新增

- 事件护符首次计数时把事件上下文（目标、维度、枪械、距离、高度、双方生命与效果）快照写进自身 `eventCond`，之后只按这套限定计数；配方匹配改为「记录是否满足配方条件」的门槛语义。
- 祭坛配方补齐显式成就门：48 条配方写上 `advancement`，复用既有 75 个 advancement。
- JEI 祭坛页显示成就门标题、信标满层与「核心物品须绑定你」两类硬性条件。
- 祭坛未匹配时改为多行诊断：最接近的配方、缺少的材料、数据不符的基座（带坐标与需要的值）、多余的材料。

#### 变更

- 诊断与 JEI 的 NBT 展示改为游戏内文案：分体道具显示「变体名｛条件｝」，普通物品只列配方用到的 NBT 键。
- 玩家可见文案里的「目标物」统一改称「核心物品」。

### English

Supported version: Forge 1.20.1.

#### Added

- Event charms now snapshot their first counted event (target, dimension, gun type, distance, height, both sides' health and effects) into their own `eventCond`; recipes match with threshold semantics against that record.
- Altar recipes now carry explicit achievement gates (48 recipes), reusing the existing 75 advancements.
- The JEI altar page shows the gate title, the full-beacon requirement and "core item must be bound to you".
- No-match diagnostics are now multi-line: closest recipe, missing materials, pedestals with wrong data (with coordinates and required values), surplus materials.

#### Changed

- NBT display in diagnostics and JEI is now in-game text: split items show "variant name {conditions}", plain items list only the NBT keys the recipe asks for.
- Player-facing wording "目标物" is now "核心物品" (core item).

## v0.1.1-1.20.1

### 中文

适用于 Forge 1.20.1。

#### 修复

- 适配 tcclib 0.1.2：变体定义改由服务端权威下发，多人服与客户端资源重载后变体不再丢失。
- 依赖升级到 tcclib 0.1.2；Curios / TACZ / TAA 依赖不变。

### English

Supported version: Forge 1.20.1.

#### Fixed

- Updated for tcclib 0.1.2: variant definitions are now pushed by the server, so variants survive multiplayer sessions and client resource reloads.
- Dependency bumped to tcclib 0.1.2; Curios / TACZ / TAA requirements are unchanged.

## v0.1.0-1.20.1

### 中文

适用于 Forge 1.20.1。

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

Supported version: Forge 1.20.1.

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
