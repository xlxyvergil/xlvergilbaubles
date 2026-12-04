# WBS §12 六条不确定项 — 核查报告

- 核查对象：旧工程 `D:\Mods Engineering\TaczCurios\TaczCurios 1.20.1\TaczCurios`（Forge 1.20.1）
- 被核查文档：`D:\Mods Engineering\TccMods\1.20.1\xlvergilbaubles\WORKBREAKDOWN.md` §12（L819-826）及其引用到的 §9.2（L613-666）、§10.1（L693-711）、§11.2（L808-812）
- 核查性质：**只读**。本报告是唯一写入物；`WORKBREAKDOWN.md` 未改动。
- 路径缩写：`OLD/` = `D:\Mods Engineering\TaczCurios\TaczCurios 1.20.1\TaczCurios\`
- Forge jar（javap 反编译用）：`C:\Users\xlvergil\.gradle\caches\forge_gradle\minecraft_user_repo\net\minecraftforge\forge\1.20.1-47.3.0_mapped_official_1.20.1\forge-1.20.1-47.3.0_mapped_official_1.20.1.jar`；javap = `C:\Program Files\Java\jdk-17\bin\javap.exe`

## 结论速览

| # | 问题 | 结论 | 与原文档的关系 |
|---|---|---|---|
| 1 | 未知 item id 的 advancement icon | **抛 `JsonSyntaxException`，丢弃该条 advancement + ERROR 日志**（不是回退 AIR）；当前 75/75 图标全合法、0 悬空，风险未触发 | §10.1 L711 / §12-1 L821 的"回退 air"论断**错**；"必然触发"**不成立** |
| 2 | `tcc_curios` 顶层段 | **102 个段 + 1 个裸键**（103 个逻辑节点）；除 `vill_v` 外 101 段共 **189 键**；`vill_v` 下 **71 段 184 键** | §11.2 L808「63 嵌在 vill_v / 5 在顶层（9 键）」、§12-2 L822「68 段里 5 个在顶层」**都错** |
| 3 | `data/tcc/tcc_links/` | **目录不存在，0 个数据文件**（只有 `docs\空白之键示例数据包\...\tcc_links` 一个空目录）；缺数据时静默空表 | §12-3 L823 成立，可结案 |
| 4 | 25 条规则 `type` 分布 | **`attribute` = 25，其它 = 0**；`progress` 恒定 5 键（`attribute`/`operation`/`cap`/`nbtKey`/`capCounterKey`），**无 `target` 字段** | §12-4 L824 可结案；§9 键名映射表**不用**补行 |
| 5 | 每档 `cap` 是否都 20.0 | **是，25/25 全部 `20.0`，无例外** | §12-5 L825 属平衡项，无需改 |
| 6 | `tier3MaxLevel` 旧默认值 | **6**（`defineInRange("tier3MaxLevel", 6, 1, 99)`，L791-793）；路径 `tcc_curios.imaginary_infection_by_tier.tier3MaxLevel` | §12-6 L826 的推测值 6 **正确**，可结案 |

---

## 1. advancement icon 指向不存在的 item id 会怎样

### 结论（一句话）

1.20.1 **不回退 `Items.AIR`**：`GsonHelper.getAsItem` → `convertToItem` 对未注册 id 走 `BuiltInRegistries.ITEM.getOptional(..).orElseThrow(..)`，抛 `JsonSyntaxException("Expected item to be an item, was unknown string '<id>'")`；该异常被 `ServerAdvancementManager` 的 per-file try/catch 吞成 `LOGGER.error("Parsing error loading custom advancement ...")`，**结果 = 丢掉这一条 advancement（其子节点因 parent 缺失也一起丢），其余照常加载**。本工程 **75 个 icon 全部合法（0 悬空）**，该风险在现状下**不会被触发**。

### 证据 1：75 个 icon 全量比对（全部非 `minecraft:` 前缀，全部在册）

`OLD/src/main/resources/data/tcc/advancements/` 下 75 个 json：**75 个都有 `display.icon`，distinct icon id = 75，75 个全部 `tcc:` 前缀，0 个 `minecraft:` 前缀**。注册表 `OLD/src/main/java/com/xlxyvergil/tcc/registries/TccItems.java` 用 `registry.register(id("..."))` 注册 **162** 个唯一 id（无 DeferredRegister，`id()` 为 `new ResourceLocation(TaczCurios.MODID, path)`）。逐个比对：**指向未注册 id 的 icon = 0**。

全部 75 个非 `minecraft:` 前缀的 item id（icon ← 来源文件）：

```
tcc:aponia                            <- aponia_grant.json
tcc:shenzui_zhijian                   <- aponia_to_shenzui_zhijian.json
tcc:salvation                         <- brahma_to_salvation.json
tcc:bushi_shiwu                        <- bushi_shiwu_grant.json
tcc:huangjin                          <- cuiyao_zhi_ge_to_huangjin.json
tcc:dizang_yuhun                      <- dizang_yuhun_grant.json
tcc:qinshi_zhijian                    <- dizang_yuhun_to_qinshi_zhijian.json
tcc:fusheng                           <- duchen_zhi_yu_to_fusheng.json
tcc:eden                              <- eden_grant.json
tcc:eden_star                         <- eden_star_grant.json
tcc:tuntian_zhijian                   <- eden_star_to_tuntian_zhijian.json
tcc:cuiyao_zhi_ge                     <- eden_to_cuiyao_zhi_ge.json
tcc:griseo                            <- griseo_grant.json
tcc:huishi_zhijuan                    <- griseo_to_huishi_zhijuan.json
tcc:heaven_fire_apocalypse_endless    <- heaven_fire_apocalypse_endless.json
tcc:heaven_fire_judgment              <- heaven_fire_judgment.json
tcc:aomie                             <- huajie_to_aomie.json
tcc:hua                               <- hua_grant.json
tcc:duchen_zhi_yu                     <- hua_to_duchen_zhi_yu.json
tcc:fanxing                           <- huishi_to_fanxing.json
tcc:imer                              <- imer_grant.json
tcc:dominance_key                     <- imer_to_dominance_key.json
tcc:judgement_key                     <- judgement_key.json
tcc:heaven_fire_apocalypse            <- judgment_to_apocalypse.json
tcc:tianhui                           <- juezhe_to_tianhui.json
tcc:kalpas                            <- kalpas_grant.json
tcc:huajie_zhiyan                     <- kalpas_to_huajie_zhiyan.json
tcc:kosma                             <- kosma_grant.json
tcc:liming_zhi_shao                   <- kosma_to_liming_zhi_shao.json
tcc:la_zhi_yan                        <- la_zhi_yan_grant.json
tcc:xuguang                           <- liming_zhi_shao_to_xuguang.json
tcc:kongmeng                          <- lueji_zhi_shou_to_kongmeng.json
tcc:luoxuan                           <- luoxuan_grant.json
tcc:mebius                            <- mebius_grant.json
tcc:shijie_zhi_she                    <- mebius_to_shijie_zhi_she.json
tcc:meta_morph                        <- meta_morph_grant.json
tcc:seven_thunders                    <- my_island.json
tcc:pado_philipis                     <- pado_philipis_grant.json
tcc:lueji_zhi_shou                    <- pado_philipis_to_lueji_zhi_shou.json
tcc:yongjie_zhijian                   <- qianjie_to_yongjie_zhijian.json
tcc:qianjie_yicheng                   <- qianjie_yicheng_grant.json
tcc:qidian_chonggou                   <- qidian_chonggou_grant.json
tcc:qishi_zhijian                     <- qishi_zhijian_grant.json
tcc:island_boom_raven                 <- raven_to_island.json
tcc:shenen_jiejie                     <- shenen_jiejie_grant.json
tcc:jielv                             <- shenzui_zhijian_to_jielv.json
tcc:shesha                            <- shesha_grant.json
tcc:shijie_fanyan                     <- shijie_fanyan_grant.json
tcc:wuxian                            <- shijie_zhi_she_to_wuxian.json
tcc:summer_beach                      <- summer_beach_grant.json
tcc:brahma_beasts                     <- summer_to_brahma.json
tcc:su                                <- su_grant.json
tcc:juezhe                            <- su_to_juezhe.json
tcc:soldier_basic_tag                 <- tcc_root.json
tcc:seven_thunders_thunder_seen       <- thunder_seen.json
tcc:yinguo_zhuanlun                   <- tingzhi_zhijian_to_yinguo_zhuanlun.json
tcc:vill_v                            <- vill_v_grant.json
tcc:wangshi_de_huanmeng               <- wangshi_de_huanmeng_grant.json
tcc:ye_zhi_tong                       <- wangshi_de_huanmeng_to_ye_zhi_tong.json
tcc:wangshi_de_kuqiu                  <- wangshi_de_kuqiu_grant.json
tcc:wangshi_de_kuqiu_mingzhiqi        <- wangshi_de_kuqiu_to_wangshi_de_kuqiu_mingzhiqi.json
tcc:wangshi_de_sheying                <- wangshi_de_sheying_grant.json
tcc:si_zhi_yi                         <- wangshi_de_sheying_to_si_zhi_yi.json
tcc:wanwu_xiumian                     <- wanwu_xiumian_grant.json
tcc:tingzhi_zhijian                   <- wanwu_xiumian_to_tingzhi_zhijian.json
tcc:xiora                             <- xiora_mission.json
tcc:raven                             <- xiora_to_raven.json
tcc:xukong_wancang                    <- xukong_wancang_grant.json
tcc:xukong_wancang_yzth               <- xukong_wancang_yzth_grant.json
tcc:yuduchen                          <- yuduchen_grant.json
tcc:fanchen_nandu                     <- yuduchen_to_fanchen_nandu.json
tcc:yuhun_shixian                     <- yuhun_shixian_grant.json
tcc:yuxi_zhixia                       <- yuxi_zhixia_grant.json
tcc:zhen_wo                           <- zhen_wo.json
tcc:heiyuan_baihua                    <- zhen_wo_series.json
```

（`OLD/src/main/resources/data/tcc/advancements/tcc_root.json:3-5`：`"icon": { "item": "tcc:soldier_basic_tag" }` —— 文档 §10.1 说"根节点 icon 引用 tcc 物品"属实，但该物品**存在**，不触发任何错误。）

### 证据 2：1.20.1 `DisplayInfo` 没有 CODEC，走手写 `fromJson` / `getIcon`

`javap -p net.minecraft.advancements.DisplayInfo`（forge jar）成员只有 `title/description/icon/background/frame/showToast/announceChat/hidden/x/y` 与构造/`setLocation/getTitle/getDescription/getIcon/getBackground/getFrame/getX/getY`：

```
has CODEC field: False
```

`DisplayInfo.getIcon` 字节码：

```
 11: invokestatic  #119   // Method getIcon:(Lcom/google/gson/JsonObject;)Lnet/minecraft/world/item/ItemStack;
 13: ldc           #170   // String Unsupported icon type, currently only items are supported (add 'item' key)
 22: invokestatic  #174   // Method net/minecraft/util/GsonHelper.getAsItem:(Lcom/google/gson/JsonObject;Ljava/lang/String;)Lnet/minecraft/world/item/Item;
 39: ldc           #180   // String Disallowed data tag found
```

即：`display.icon` 缺 `item` 键 → `JsonSyntaxException`；含 `data` 键 → `JsonParseException("Disallowed data tag found")`；`item` 值交给 `GsonHelper.getAsItem`。1.20.1 只认 `item`（1.20.2+ 才改 codec）。

### 证据 3：`GsonHelper.convertToItem` 是 `orElseThrow`，不是 `orElse(AIR)`

`javap -p -c net.minecraft.util.GsonHelper`：

```
  public static net.minecraft.world.item.Item convertToItem(com.google.gson.JsonElement, java.lang.String);
      12: getstatic     #164   // Field net/minecraft/core/registries/BuiltInRegistries.ITEM:Lnet/minecraft/core/DefaultedRegistry;
      23: invokeinterface #173 // InterfaceMethod BuiltInRegistries.ITEM.getOptional:(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;
      35: invokevirtual #198   // Method java/util/Optional.orElseThrow:(Ljava/util/function/Supplier;)Ljava/lang/Object;

  public static net.minecraft.world.item.Item getAsItem(com.google.gson.JsonObject, java.lang.String);
      14: invokestatic  #209   // Method convertToItem:(Lcom/google/gson/JsonElement;Ljava/lang/String;)Lnet/minecraft/world/item/Item;

  private static com.google.gson.JsonSyntaxException lambda$convertToItem$0(java.lang.String, java.lang.String);
       0: new           #102   // class com/google/gson/JsonSyntaxException
       6: invokedynamic #857,  0  // makeConcatWithConstants
```

常量池（`javap -v`）：

```
  #855 = Utf8   Expected \u0001 to be an item, was unknown string '\u0001'
  #856 = String #855   // Expected \u0001 to be an item, was unknown string '\u0001'
```

→ 未注册 id 的实际表现：`JsonSyntaxException: Expected item to be an item, was unknown string 'tcc:xxx'`。`DefaultedRegistry` 的 `getOptional(..)` 对未注册 key 返回空 Optional，**默认值机制只在 `get(..)` 路径生效**——这是"回退 AIR"推断不成立的根本原因。

### 证据 4：失败被 per-file 捕获，只丢一条

`javap -p -c net.minecraft.server.ServerAdvancementManager`（**注意包名是 `net.minecraft.server`**）：

```
  private void lambda$apply$0(java.util.Map, net.minecraft.resources.ResourceLocation, com.google.gson.JsonElement);
       1: ldc  #159  // String advancement
       3: invokestatic  #165 // GsonHelper.convertToJsonObject
      26: invokestatic  #174 // Advancement$Builder.fromJson:(...Lnet/minecraftforge/common/crafting/conditions/ICondition$IContext;)...
      39: ldc  #178  // String Skipping loading advancement {} as its conditions were not met
      52: invokeinterface #190 // Map.put
      66: ldc  #196  // String Parsing error loading custom advancement {}: {}
      74: invokeinterface #204 // org/slf4j/Logger.error
    Exception table:
       from 0 to 47  target 61  Class java/lang/Exception
       from 48 to 58 target 61  Class java/lang/Exception
```

`apply(..)` 之后：`new AdvancementList()` → `add(HashMap)` → 对每个根节点 `TreeNodePosition.run(..)`；`AdvancementList` 常量池含 `Couldn't load advancement {}: {}` 与 `Loaded {} advancements`。→ 单个 json 抛异常时**只有它自己缺席**，随后 `AdvancementList.add` 会把 parent 缺失的子节点一并丢弃（成就树整枝掉），并打 `ERROR Parsing error loading custom advancement <id>: <msg>`。

### 对施工的影响（一句话）

影响 **S15（advancement 全量改名）**：`WORKBREAKDOWN.md` **§10.1 L711 与 §12-1 L821 必须改**——把"未知 item 回退 `Items.AIR`（图标空白但 advancement 仍加载）"改为"抛 `JsonSyntaxException`、整条 advancement 被丢弃（子节点连带）"，把"`tcc_root` 让这条必然触发"改为"当前 75 个 icon 全部指向已注册物品，0 悬空，未触发"；"必须先换掉根节点 icon"的结论仍正确，但理由从"图标会空白"升级为"成就树会少一条"。

---

## 2. `tcc_curios/` 顶层有哪几个配置段

### 结论（一句话）

不是"68 段里 5 个在顶层"：`tcc_curios` 的直接子节点是 **102 个段 + 1 个裸键 `coreEffectMapGuard`**（共 103 个逻辑节点）；除 `vill_v` 外的 **101 个段合计 189 键**；唯一深层容器 `vill_v` 之下 **71 段 / 184 键**，且再没有任何第 3 层嵌套（`vill_v` 全部子键都在深度 3）。

### 证据 1：统计口径与总量自校验

文件 `OLD/src/main/java/com/xlxyvergil/tcc/config/TaczCuriosConfig.java`，共 **2521 行**（全文 CRLF；`Get-Content | Measure-Object -Line` 会漏空行报 2360，不可信）。

解析方法（可复核）：逐行用正则抽 `\.push\("([^"]*)"\)`、`\.pop\(\)`、`\.define[A-Za-z]*\("([^"]+)"`，同一行内按出现位置排序后维护一个栈；每个 define 记 `栈.join('.') + '.' + key`。校验输出：

```
total .push(" = 174          total .pop() = 172      （注释里不含 push/pop 伪 token）
total defines = 374         全部 374 个 define 的路径都以 tcc_curios. 开头
深度 1 段（含零键 summer_beach） = 102 ；段内键数合计 = 373 ；另有裸键 1 个 → 374 对齐
vill_v 子段 = 71 ；键数合计 = 184 ；vill_v 下深度 > 3 的键 = 0
顶层 101 段键数 = 373 − 184 = 189
```

`tcc_curios` 与 `vill_v` 都**没有 pop**（push 174 / pop 172，尾部残留栈 `tcc_curios > vill_v`），属正常收尾写法，不是 bug。

- `OLD/.../config/TaczCuriosConfig.java:668`：`public Common(ForgeConfigSpec.Builder builder) {`
- `:669`：`builder.comment("TACZ Curios 饰品配置").push("tcc_curios");`
- `:671-674`（裸键，无段）：`coreEffectMapGuard = builder` / `.comment("效果保护：效果列表的 getter 返回受控视图，禁止通过直接改表移除 tcc 效果", "关闭后只剩 API 级保护（removeEffect / MobEffectEvent.Remove）")` / `.define("coreEffectMapGuard", true);`
- `:1456-1457`（唯一零键空段）：`builder.comment("夏日沙滩饰品配置").push("summer_beach");` 紧跟 `builder.pop();`
- `:1599`（唯一嵌套壳）：`builder.comment("维尔薇饰品配置").push("vill_v");`，其后第一个子段 `:1602` `builder.comment("格蕾修饰品配置").push("griseo");`
- `:1583` 是 `vill_v` 之前最后一个顶层段的 `builder.pop();`，其后 `:1586` `builder.comment("掎角一阵饰品配置").push("kikaku_ichijin");` 仍是顶层段。

### 证据 2：`tcc_curios` 直接子段完整名单（102 段，按名排序；`段名 | push 行 | 键数`）

```
alloy_drill 960 1                  gilded_steel_slash 1146 3          sacrifice_oppression 1136 1
argon_scope 1000 1                 heaven_fire_apocalypse 898 8       sacrifice_set 1158 1
blaze_storm 1163 3                 heaven_fire_bleeding 750 4         sacrifice_steel 1141 1
blaze_storm_prime 1176 3           heaven_fire_ignite 743 1           salvation 1460 2
bullet_spread 1336 1               heaven_fire_judgment 734 2         seven_thunders 851 5
burst_reload 1357 1                heavy_caliber_tag 1388 2           seven_thunders_thunder_seen 870 8
burst_reload_prime 1536 1          heavy_firepower 1237 2             sharp_ammo 1109 1
careful_heart 967 4                heiyuan_baihua 816 1               sharp_bullet 1012 1
chamber 1271 1                     hollow_point 1081 2                shotgun_expansion 1571 1
chamber_prime 1278 1               hydraulic_crosshair 1097 1         shotgun_expansion_prime 1550 1
close_combat_prime 1199 1          imaginary_collapse 777 1           soldier_basic_tag 1495 1
close_range_shot 1230 1            imaginary_infection 766 2          soldier_specific_tag 1512 1
condition_overload 1153 1          imaginary_infection_by_tier 784 4   split_chamber 933 1
corrupt_magazine 1378 2            infected_magazine 1316 2           steel_slash 1126 1
critical_delay 984 2               infernal_chamber 1302 1            summer_beach 1456 0
curio_removable_by_tier 800 4      island_boom_raven 1437 5           sustained_fire 1309 1
deadly_surge 1326 2                judgement_key 823 8                sword_wind 1364 1
depleted_reload 1526 2             kikaku_ichijin 1586 3              sword_wind_prime 1371 1
despicable_acceleration 940 2      laser_scope 1049 1                 tactical_reload 1285 1
destruction 1029 1                 lethal_crit 990 1                  tactical_reload_prime 1543 1
destruction_prime 1034 1           limit_speed 1216 1                 tandem_magazine 1579 1
dismemberment 1131 1               magazine_boost 1502 2              tandem_magazine_prime 1564 1
endless 1470 7                     magazine_boost_prime 1557 1        thunder_barrel 1039 1
evil_accuracy 1206 2               malignant_spread 1261 2            thunder_barrel_prime 1044 1
ferocious_extension 1223 1         merged_rifling 950 2               ural_wolf_tag 1519 1
fish_food_items 693 1              oppression_point 1343 1            vill_v 1599 184
fish_food_tags 679 1               oppression_point_prime 1350 1      wasp_stinger 1247 1
fragment_shot 1054 1               overloaded_magazine 1292 2         weakness_mastery 1071 1
gilded_argon_scope 1005 3          pistol_mastery 1087 1              weakness_mastery_prime 1076 1
gilded_bullet_spread 1119 3        pistol_mastery_prime 1092 1        weakness_sense 995 1
gilded_hydraulic_crosshair 1102 3  prophecy_pact 1254 1               xiora 1405 4
gilded_infernal_chamber 1064 3     raven 1421 4
gilded_marksman 1114 1             red_movement_tag 1398 1
gilded_rifle_aptitude 1017 1       rifling 926 1
gilded_shotgun_savvy 1059 1        ripping_prime 1189 2
gilded_split_chamber 1022 3
```

（另有 1 个裸键：`tcc_curios.coreEffectMapGuard`，L674，键数 1。合计 102 段 / 373 键 + 1 裸键 = 374。）

### 证据 3：`vill_v` 的 71 个子段（合计 184 键，全在深度 3，无更深层）

```
adaptation 1, aomie 3, aponia 3, attribute_bonus_blacklist 1, bushi_shiwu 1, cuiyao_zhi_ge 5,
curio_conflicts 1, discipline_buff_blacklist 1, dizang_yuhun 1, duchen_zhi_yu 1, eden 5, eden_star 1,
fanchen_nandu 2, fanxing 4, fusion_upgrade 12, fusion_vessel_loot 6, golden_buff_blacklist 1, griseo 1,
hua 1, huajie_zhiyan 3, huangjin 5, huishi_zhijuan 3, imer 1, jielv 3, juezhe 3, kalpas 2, kongmeng 1,
kosma 2, la_zhi_yan 1, liming_zhi_shao 3, lueji_zhi_shou 1, luoxuan 2, mebius 1, meta_morph 2,
pado_door_easter_egg 3, pado_philipis 1, qianjie_yicheng 1, qidian_chonggou 1, qinshi_zhijian 1,
qishi_zhijian 4, riven_cost 5, riven_loot 4, riven_roll 1, shenen_jiejie 3, shenzui_zhijian 3,
shesha 3, shesha_line_kill_type 1, shijie_fanyan 5, shijie_zhi_she 1, si_zhi_yi 3, su 3, teshin_shop 1,
tianhui 4, tingzhi_zhijian 3, tuntian_zhijian 1, vill_v 2, wangshi_de_huanmeng 1, wangshi_de_kuqiu 3,
wangshi_de_kuqiu_mingzhiqi 3, wangshi_de_sheying 3, wanwu_xiumian 2, wuxian 1, xuguang 3,
xukong_wancang 4, xukong_wancang_yzth 5, ye_zhi_tong 1, yinguo_zhuanlun 3, yongjie_zhijian 3,
yuduchen 2, yuxi_zhixia 2, zhen_wo 10
```

注：`vill_v` 之下还有一个同名子段 `tcc_curios.vill_v.vill_v`（2 键），迁移时注意不要与容器混为一谈。

### 证据 4："68 段"出处无法复现

- `WORKBREAKDOWN.md:742` 有 `| XLVB_item（26 物品段） | 68 | 193 | xlvb | …` —— 68 出现在这里；
- `:808` 写「68 个物品段里有 63 个嵌在 `tcc_curios/vill_v/` 这层容器下（合计 184 键），另 5 个在 `tcc_curios/` 顶层（9 键）」；
- `:812` 写「68 个平段 → 26 个物品段（24 个含三层）+ 4 chain 段 + 7 mech 段 + 3 tierGlobal 段」（26+4+7+3=40，与 68 也不自洽）。

**184 键与本次统计的 `vill_v` 完全吻合**，说明原作者确实看过这份文件，但"63 段""5 段""9 键"无法用任何机械口径复现：顶层实为 101 段 189 键、`vill_v` 下实为 71 段。文档 L797 那份段名清单是**抽样手写**（其中混列了顶层段与 `vill_v` 子段），不能当全量清单用。

### 对施工的影响（一句话）

影响 **S9（配置搬迁）**：`WORKBREAKDOWN.md` **§11.2 L808 与 §12-2 L822 必须改**——"63 个嵌在 `vill_v`（184 键）/ 5 个在顶层（9 键）"应改为"**71 个嵌在 `vill_v`（184 键）；顶层 101 段共 189 键 + 裸键 `coreEffectMapGuard`**"，并直接用本报告 §2 的全量表逐段核对迁移，否则会漏搬 ~96 个段。

---

## 3. `data/tcc/tcc_links/` 是否真有数据文件

### 结论（一句话）

**没有**：目录本身不存在，工程内 0 个 `tcc_links` 数据文件（只有 `docs\空白之键示例数据包\data\tcc\tcc_links` 一个**空目录**）；缺数据时 `AttributeLinkRegistry` 静默加载成空表（槽位数=0 / 规则数=0，只打一行 INFO），**不抛异常、不影响启动与编译**，但"空白之键"的属性联动在此状态下不产生任何效果。

### 证据

- `OLD/src/main/resources/data/tcc/` 下只有 8 个子目录：`advancements / affixes / curios / damage_type / loot_tables / recipes / riven_pools / tags` —— **无 `tcc_links`**。
- 全工程搜 `tcc_links` 唯一命中的路径：`OLD/docs/空白之键示例数据包/data/tcc/tcc_links/`（递归列目录：只有目录项，**0 个文件**）。
- `OLD/src/main/java/com/xlxyvergil/tcc/link/AttributeLinkRegistry.java:54`：`private static final String DIRECTORY = "tcc_links";`
- `:62`：`super(GSON, DIRECTORY);`（`SimpleJsonResourceReloadListener` → 扫 `data/<namespace>/tcc_links/*.json`）
- `:56`（默认值）：`private static volatile Map<String, List<AttributeLinkData>> linksBySlot = Collections.emptyMap();`
- `:84-86`：`public static List<AttributeLinkData> getLinks(String slot) { return linksBySlot.getOrDefault(slot, Collections.emptyList()); }`
- `:47`（类注释）：`未提供任何文件时规则为空，此时空白之键不产生任何效果。`
- `:106-107`（单文件容错）：`} catch (Exception e) { LOGGER.warn("[TCC] 解析属性联动数据包失败: {}", entry.getKey(), e); }`
- `:114-115`（唯一加载痕迹）：`int total = frozen.values().stream().mapToInt(List::size).sum();` / `LOGGER.info("[TCC] 属性联动规则已加载: 槽位数={}, 规则数={}", frozen.size(), total);`
- 注册：`:73-76` `@SubscribeEvent public static void onAddReloadListener(AddReloadListenerEvent event) { event.addListener(new AttributeLinkRegistry()); }`（全工程唯一注册点）
- 空表下的短路消费：`OLD/src/main/java/com/xlxyvergil/tcc/event/CuriosItemEventHandler.java:61` `if (slot == null || AttributeLinkRegistry.getLinks(slot).isEmpty()) {`、`:91` `if (AttributeLinkRegistry.getLinksBySlot().isEmpty()) {`；`OLD/src/main/java/com/xlxyvergil/tcc/items/curios/kongbai/KongbaiZhijian.java:133` `Map<String, List<AttributeLinkData>> configured = AttributeLinkRegistry.getLinksBySlot();`

### 对施工的影响（一句话）

影响 **S14（link 切片）**：`WORKBREAKDOWN.md` **§12-3 L823 可以结案**（"若为空就是空监听器"成立），但 S14 行内验收标准"装上源 curio 时目标属性按 ratio 生效"**搬运后不会自动成立**（25 条 evolution 规则不产生 `tcc_links` 数据），S14 需明确"空表搬运、功能默认关闭"，或另开数据设计单，否则验收必挂。

---

## 4. `tcc_defaults/evolution_rules.json` 的 `type` 分布与 `progress` 结构

### 结论（一句话）

25 条规则**全部 `type:"attribute"`（25/25），其它类型 0 条**；`progress` 结构统一为 5 键 `attribute` / `operation` / `cap` / `nbtKey` / `capCounterKey`，**没有 `target` 字段**（文档口中的 `target` 实际是 `progress.attribute`，配合 `progress.operation`）；`attribute`、`operation`、`cap`、`nbtKey` 全 25 条完全相同，仅 `capCounterKey` 逐条不同。

### 证据 1：文件结构

`OLD/src/main/resources/tcc_defaults/evolution_rules.json`：23944 B / 805 行；顶层只有一个 `rules` 键，其值是 **id → 规则对象 的 map**（不是数组）。规则对象字段：`enabled, trigger, type, item, description, requirements, progress, kills`。字段出现次数（对全文做精确串计数）：`"type"` 25、`"cap"` 25、`"nbtKey"` 25、`"capCounterKey"` 25、`"operation"` 25、`"item"` 25、`"trigger"` 25、`"attribute"` 50（= 25 个 `"type": "attribute"` 取值 + 25 个 `progress."attribute"` 键）、`"value"` 46（= `kills` 条目总数）。

首条原文（L3-32）：

```json
    "tcc_summer_beach_gain_imaginary_resistance": {
      "enabled": true,
      "trigger": "gun_kill",
      "type": "attribute",
      "item": "tcc:summer_beach",
      "description": { "zh_cn": "使用手枪击杀凋灵，每次+2虚数抗性（上限20）", "en_us": "…" },
      "requirements": { "holdingGunTypes": [ "pistol" ] },
      "progress": {
        "attribute": "tcc:imaginary_damage_resistance",
        "operation": "ADDITION",
        "cap": 20.0,
        "nbtKey": "Progress_tcc_imaginary_damage_resistance",
        "capCounterKey": "CapCounter_summer_beach_imaginary"
      },
      "kills": [ { "entity": { "key": "minecraft:wither" }, "value": 2.0 } ]
    },
```

### 证据 2：逐条 `id` / `type`（type 行）/ `cap`（cap 行）/ `capCounterKey`

| # | id | type | type 行 | cap | cap 行 | capCounterKey |
|---|---|---|---|---|---|---|
| 1 | tcc_summer_beach_gain_imaginary_resistance | attribute | 6 | 20.0 | 20 | CapCounter_summer_beach_imaginary |
| 2 | tcc_brahma_beasts_gain_imaginary_resistance | attribute | 36 | 20.0 | 50 | CapCounter_brahma_beasts_imaginary |
| 3 | tcc_xiora_gain_imaginary_resistance | attribute | 67 | 20.0 | 79 | CapCounter_xiora_imaginary |
| 4 | tcc_raven_gain_imaginary_resistance | attribute | 95 | 20.0 | 107 | CapCounter_raven_imaginary |
| 5 | tcc_griseo_imaginary_from_days | attribute | 124 | 20.0 | 136 | CapCounter_griseo_imaginary |
| 6 | tcc_huishi_zhijuan_imaginary_from_days | attribute | 144 | 20.0 | 156 | CapCounter_huishi_zhijuan_imaginary |
| 7 | tcc_fanxing_imaginary_from_days | attribute | 164 | 20.0 | 176 | CapCounter_fanxing_imaginary |
| 8 | tcc_kalpas_imaginary_from_melee | attribute | 185 | 20.0 | 197 | CapCounter_kalpas_imaginary |
| 9 | tcc_huajie_zhiyan_imaginary_from_wither | attribute | 206 | 20.0 | 216 | CapCounter_huajie_zhiyan_imaginary |
| 10 | tcc_su_imaginary_from_raid | attribute | 233 | 20.0 | 245 | CapCounter_su_imaginary |
| 11 | tcc_juezhe_imaginary_from_wither_rifle | attribute | 254 | 20.0 | 268 | CapCounter_juezhe_imaginary |
| 12 | tcc_vill_v_imaginary_from_enchant | attribute | 285 | 20.0 | 297 | CapCounter_vill_v_imaginary |
| 13 | tcc_yuxi_zhixia_imaginary_from_heavy_wither | attribute | 306 | 20.0 | 318 | CapCounter_yuxi_zhixia_imaginary |
| 14 | tcc_aponia_imaginary_from_zombie | attribute | 335 | 20.0 | 349 | CapCounter_aponia_imaginary |
| 15 | tcc_shenzui_zhijian_imaginary_from_wither | attribute | 365 | 20.0 | 379 | CapCounter_shenzui_zhijian_imaginary |
| 16 | tcc_eden_imaginary_from_nether | attribute | 396 | 20.0 | 410 | CapCounter_eden_imaginary |
| 17 | tcc_cuiyao_zhi_ge_imaginary_from_wither | attribute | 450 | 20.0 | 464 | CapCounter_cuiyao_zhi_ge_imaginary |
| 18 | tcc_kosma_imaginary_from_nether | attribute | 481 | 20.0 | 490 | CapCounter_kosma_imaginary |
| 19 | tcc_liming_zhi_shao_imaginary_from_end | attribute | 530 | 20.0 | 539 | CapCounter_liming_zhi_shao_imaginary |
| 20 | tcc_mebius_imaginary_from_nether | attribute | 562 | 20.0 | 576 | CapCounter_mebius_imaginary |
| 21 | tcc_shijie_zhi_she_imaginary_from_wither | attribute | 616 | 20.0 | 630 | CapCounter_shijie_zhi_she_imaginary |
| 22 | tcc_hua_imaginary_from_nether | attribute | 647 | 20.0 | 656 | CapCounter_hua_imaginary |
| 23 | tcc_duchen_zhi_yu_imaginary_from_wither | attribute | 696 | 20.0 | 705 | CapCounter_duchen_zhi_yu_imaginary |
| 24 | tcc_pado_philipis_imaginary_from_nether | attribute | 722 | 20.0 | 736 | CapCounter_pado_philipis_imaginary |
| 25 | tcc_lueji_zhi_shou_imaginary_from_wither | attribute | 776 | 20.0 | 790 | CapCounter_lueji_zhi_shou_imaginary |

分组计数（`Group-Object {$_.type}` / `{$_.progress.cap}`）：

```
type distribution:  attribute = 25      （其它任何 type 值：0 条）
cap  distribution:  cap=20.0 = 25
progress 25 条全部同一组键：attribute=tcc:imaginary_damage_resistance / operation=ADDITION /
                            cap=20.0 / nbtKey=Progress_tcc_imaginary_damage_resistance /
                            capCounterKey=CapCounter_<饰品>_imaginary
```

### 对施工的影响（一句话）

影响 **S15 / §9 键名映射**：`WORKBREAKDOWN.md` **§12-4 L824 可以结案**（"只含 25 条 attribute 规则"已逐条确认），**§9 的键名表不需要为 `grant`/`evolve` 等类型补行**；若 §9 里写了 `target` 字段名，应改为 `progress.attribute` + `progress.operation`（字段名写错会直接解析不到）。

---

## 5. 每档 `cap` 是否都等于 20.0

### 结论（一句话）

**是，25 条规则全部 `cap: 20.0`，没有例外。**

### 证据

同 §4 证据 2 逐条表：cap 行号依次为 20、50、79、107、136、156、176、197、216、245、268、297、318、349、379、410、464、490、539、576、630、656、705、736、790，取值全部 `20.0`；分布计数 `cap=20.0 = 25`，其它取值 0 条。

### 对施工的影响（一句话）

影响 **S15 / §9.2**：`WORKBREAKDOWN.md` **§12-5 L825 属平衡项，不需要改**；因 25 条共用 `cap:20.0`，§9.2 L666「`getMaxExtraResistanceFromProgressRules` 取 max 仍得 20」成立。

---

## 6. `tier3MaxLevel` 的旧默认值

### 结论（一句话）

**6**。完整键路径 `tcc_curios.imaginary_infection_by_tier.tier3MaxLevel`，调用 `defineInRange("tier3MaxLevel", 6, 1, 99)`（默认 6 / 最小 1 / 最大 99），位于 `OLD/src/main/java/com/xlxyvergil/tcc/config/TaczCuriosConfig.java:791-793`。

### 证据

```
 783:             builder.comment("按神之键阶位分级的虚数侵染上限（1阶/2阶/3阶；特殊神之键：黑渊白花、天火劫灭·无烬终焉、第零额定功率·神恩结界可到9级）",
 784:                              "…").push("imaginary_infection_by_tier");
 785:             tier1ImaginaryInfectionMaxLevel = builder
 786:                     .comment("1阶神之键虚数侵染上限")
 787:                     .defineInRange("tier1MaxLevel", 2, 1, 99);
 788:             tier2ImaginaryInfectionMaxLevel = builder
 789:                     .comment("2阶神之键虚数侵染上限")
 790:                     .defineInRange("tier2MaxLevel", 4, 1, 99);
 791:             tier3ImaginaryInfectionMaxLevel = builder
 792:                     .comment("3阶神之键虚数侵染上限")
 793:                     .defineInRange("tier3MaxLevel", 6, 1, 99);
 794:             specialImaginaryInfectionMaxLevel = builder
 795:                     .comment("特殊神之键虚数侵染上限（黑渊白花/天火劫灭·无烬终焉/第零额定功率·神恩结界）")
 796:                     .defineInRange("specialMaxLevel", 9, 1, 99);
 797:             builder.pop();
```

- 字段声明：`:59-62`（`tier1ImaginaryInfectionMaxLevel` / `tier2ImaginaryInfectionMaxLevel` / `tier3ImaginaryInfectionMaxLevel` / `specialImaginaryInfectionMaxLevel`）。
- 易混对照（同名键不同段，迁移别串）：`tcc_curios.imaginary_infection.maxLevel` = 99（`:769`）、`tcc_curios.heaven_fire_bleeding.maxLevel` = 5（`:756`）、`tcc_curios.vill_v.fusion_upgrade.maxLevel_common/uncommon` = 10 且 `maxLevel_rare/epic/rift` = 12。

### 对施工的影响（一句话）

影响 **S9（配置搬迁）**：`WORKBREAKDOWN.md` **§12-6 L826 可以结案**（推测值 6 正确，直接抄 `6, 1, 99`），并把 §7.5 L797 那行 `imaginary_infection_by_tier(4: … tier3MaxLevel / …)` 补成 `tier3MaxLevel=6` 即可。

---

## 7. 需要改 `WORKBREAKDOWN.md` 的地方（汇总）

| 地点 | 现状 | 应改为 | 类型 |
|---|---|---|---|
| §10.1 L711、§12-1 L821 | "未知 item 走 `DefaultedRegistry` 回退成 air，图标空白但 advancement 仍加载" | "`GsonHelper.convertToItem` 用 `getOptional().orElseThrow` 抛 `JsonSyntaxException`，整条 advancement 被丢弃（子节点连带），并打 `ERROR Parsing error loading custom advancement`" | **论断错误，必改** |
| §12-1 L821 | "`tcc_root` 的 icon 引用了 tcc 物品 → 这条变成必然触发" | "75 个 icon 全部指向已注册物品（0 悬空），当前不触发；根节点 icon 仍应换，但理由是改名后旧 id 会消失" | **论断错误，必改** |
| §11.2 L808 | "63 个嵌在 `tcc_curios/vill_v/`（184 键），另 5 个在顶层（9 键）" | "`vill_v` 下 71 段 184 键；顶层 101 段 189 键 + 裸键 `coreEffectMapGuard`" | **数字错误，必改** |
| §12-2 L822 | "68 段里哪 5 个在顶层，没落名单" | 整条删除，替换为 §2 全量名单 | 可结案 |
| §12-3 L823 | "数据文件未 glob 确认" | "已确认：0 个数据文件，`src/main/resources/data/tcc/` 无 `tcc_links` 目录" | 可结案 |
| §12-4 L824 | "没有逐条打印 type 字段" | "已逐条确认：25/25 全为 `attribute`" | 可结案 |
| §12-6 L826 | "tier3 那行没读到值（推测 6）" | "已读到：`defineInRange("tier3MaxLevel", 6, 1, 99)`" | 可结案 |
| §9 键名表 | 若使用 `target` 字段名 | 用 `progress.attribute` + `progress.operation` | 字段名核对 |
| §11.2 L812 | "68 个平段 → 26 + 4 + 7 + 3"（合计 40，自不自洽） | 按 §2 的 102 段重算归属 | 数字错误 |

**需要改的条数：6 条问题里，2 条（Q1、Q2）是文档论断错误、必须改；3 条（Q3、Q4、Q6）已核实、可标结案；1 条（Q5）无需改文档。**

---

## 附：复现要点（全部只读）

```powershell
# Q1 icon 全量比对
$adv = Get-ChildItem -LiteralPath "OLD\src\main\resources\data\tcc\advancements" -Filter *.json
foreach($f in $adv){ ([IO.File]::ReadAllText($f.FullName)|ConvertFrom-Json).display.icon.item }
[regex]::Matches([IO.File]::ReadAllText("OLD\...\registries\TccItems.java"),'registry\.register\(id\("([^"]+)"\)')

# Q1 反序列化行为（forge jar 上 javap）
& javap -p -c -cp $jar net.minecraft.util.GsonHelper
& javap -p -c -cp $jar net.minecraft.advancements.DisplayInfo
& javap -p -c -cp $jar net.minecraft.server.ServerAdvancementManager      # 注意在 server 包

# Q2 / Q6 配置树（按 token 出现位置维护栈）
[regex]::Matches($line,'\.push\("([^"]*)"\)|\.pop\(\)|\.define[A-Za-z]*\("([^"]+)"')

# Q4 / Q5 规则统计
$d = [IO.File]::ReadAllText($json) | ConvertFrom-Json
$d.rules.PSObject.Properties.Value | Group-Object {$_.type}
$d.rules.PSObject.Properties.Value | Group-Object {$_.progress.cap}
```
