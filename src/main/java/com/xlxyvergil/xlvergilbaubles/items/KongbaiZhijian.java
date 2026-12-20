package com.xlxyvergil.xlvergilbaubles.items;
import net.minecraft.core.registries.BuiltInRegistries;

import net.neoforged.fml.loading.FMLEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.xlxyvergil.xlvergilbaubles.curio.XlvbCurioItem;
import com.xlxyvergil.tcclib.util.AttributeHelper;
import com.xlxyvergil.xlvergilbaubles.curio.XlvbCurioSearch;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.link.CurioLinkData;
import com.xlxyvergil.xlvergilbaubles.link.CurioLinkRegistry;
import com.xlxyvergil.xlvergilbaubles.weapon.XlvbWeaponSlots;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMod;
import com.xlxyvergil.tcclib.weapon.api.InstalledWeaponMods;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.api.distmarker.Dist;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

/**
 * 神之键「空白之键」：把「某件饰品戴在某个槽位」翻译成「一条属性修饰符」。
 *
 * <p><b>刻意不继承 {@code XlBoundCurioItem}：</b>旧版空白之键的 {@code canUnequip} 恒 true、
 * 没有绑定玩家语义、也没有 T1/T2/T3 变体档位；继承绑定基类会把「需要崩坏结晶」红字与
 * 「无变体定义」警告一起带进来。</p>
 *
 * <p>联动来源全部是数据包（{@link CurioLinkRegistry}），本类只负责三件事：</p>
 * <ol>
 *   <li>解析「当前佩戴组合」命中了哪些规则（{@link #resolveRules}，与旧
 *       {@code ResolveRules} 语义逐条一致：规则里的 {@code slot} 是<b>被联动饰品</b>所在槽位，
 *       {@code curio} 是该槽里必须戴着的物品；空白之键自身永不参与匹配）；</li>
 *   <li>把命中的规则换算成目标属性上的修饰符（{@link #applyValue}）；</li>
 *   <li>真正施加时先按 {@code xlvergilbaubles.link.} 前缀摘掉自己挂过的全部修饰符，再按当前
 *       规则表重新声明（{@link #applySideEffects}）；卸下 / 重载时同样按前缀清空
 *       （{@link #clearLinkModifiers}）。</li>
 * </ol>
 *
 * <p><b>为什么清理按名称前缀扫、且只发生在非收集模式：</b>声明收集模式
 * （{@code AttributeHelper.isCollecting()}）下 {@code removeModifier} 直接 return，收集阶段只能
 * 「声明」。而 {@code applyDeclaredEffects} 的语义是「只写入本轮声明到的 UUID」，它不会撤销
 * 上一轮有、这一轮没有的规则——数据包里删掉一条规则后，那个 UUID 不再出现在声明里，
 * 没有任何环节会去摘它。只有「先按前缀全清、再按当前表声明」才能把删掉的规则真正清干净，
 * 所以该动作放在 {@link #applySideEffects}（{@code BaseCurioItem} 只在真正写入实体时调用它），
 * 不会破坏收集模式的整体替换。</p>
 */
public class KongbaiZhijian extends XlvbCurioItem {

    /** 「装上过」标记。旧版存的是规则快照 + 版本号，1.20.1 已不需要快照，只保留一个布尔标记。 */
    public static final String BOUND_TAG = "XlKongbaiBound";

    /** 自身物品 id：规则里写到自己时直接跳过（不允许「空白之键联动空白之键」）。 */
    public static final String SELF_ID = Xlvergilbaubles.MODID + ":kongbai_zhijian";

    /** 解析失败/属性不存在只警告一次，避免每 tick 刷屏。 */
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    public KongbaiZhijian(Properties properties) {
        // 空白之键也属 xlvb 饰品线，不被火/岩浆烧毁。
        super(properties.fireResistant());
    }

    // ================================================================== 佩戴门槛

    /**
     * 佩戴条件：玩家 + 栏位标签 + 未重复佩戴 + （规则表非空，或「装上过」豁免）。
     *
     * <p><b>女仆刻意排除</b>（产品口径）：空白之键不是给女仆用的。Curios 5.14.1 的槽位注册
     * （{@code SlotTypeMessage.Builder}）本来就没有实体白名单参数，{@code ISlotType} 也没有
     * {@code getValidEntities()} —— 槽位层面无法区分实体，所以「谁能戴」唯一的落点就是这里。
     * 旧版也是 {@code instanceof Player}，本方法保持该语义，<b>不要</b>改成
     * {@code MaidCompat.isPlayerOrMaid}：那会让女仆戴上联动饰品，而规则表是给玩家配装设计的。</p>
     *
     * <p>规则表全空时新拿到的空白之键戴不上（旧行为）。{@link #BOUND_TAG} 豁免照旧版
     * 「快照豁免」的用途保留：Curios 在重生 / 换维度恢复饰品栏时会重新校验一次
     * {@code canEquip}，而那一刻数据包刚落地、规则可能还没解析完，不放行会把已戴着的
     * 空白之键退回背包。</p>
     */
    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        if (slotContext == null || !(slotContext.entity() instanceof Player)) {
            return false;
        }
        if (!super.canEquip(slotContext, stack)) {
            return false;
        }
        return !resolveRules(slotContext.entity()).isEmpty() || isBoundMarkerSet(stack);
    }

    @Override
    public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
        ItemNbtHelper.updateTag(stack, tag -> tag.putBoolean(BOUND_TAG, true));
        super.onEquip(slotContext, prevStack, stack);
    }

    // ================================================================== 属性声明与清理

    @Override
    protected void declareModifiers(LivingEntity entity, ItemStack stack) {
        // 收集模式只能声明：这里不允许出现任何 remove/clear（收集模式的 removeModifier 是空操作，
        // 而且会把上一轮已生效的修饰符误删）。真正落地时的「先清后加」在 applySideEffects 里做。
        for (CurioLinkData link : resolveRules(entity)) {
            applyValue(entity, link);
        }
    }

    /**
     * 真正写入实体后执行：先清掉本模组前缀的全部联动修饰符，再按当前规则表重新声明。
     *
     * <p>这就是「数据包里被删掉的规则也能清掉」的落点：{@code applyDeclaredEffects} 只写本轮
     * 声明到的 UUID，认不出上一轮留下、这一轮已消失的规则；前缀扫描才认得出。
     * {@code BaseCurioItem} 只在 {@code applyDeclaredEffects} 的非收集分支末尾调用本方法。</p>
     */
    @Override
    protected void applySideEffects(LivingEntity entity, ItemStack stack) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        clearLinkModifiers(entity);
        for (CurioLinkData link : resolveRules(entity)) {
            applyValue(entity, link);
        }
    }

    @Override
    protected void removeModifiers(LivingEntity entity) {
        clearLinkModifiers(entity);
    }

    /**
     * 按名称前缀扫掉本模组联动施加的全部修饰符。
     *
     * <p>遍历属性注册表而不是「规则表 ∪ 快照」：规则被数据包改过、或者上一轮解析到的属性
     * 与这一轮不同，前缀扫描都能扫干净；代价是一次全属性表遍历（只在真正施加/卸下/重载时发生）。
     * 唯一调用方是非收集模式的 {@link #applySideEffects} 与 {@link #removeModifiers}，
     * 收集模式下不会走到这里（{@code rebuildEffects} 的 removeModifiers 也在收集模式之外）。</p>
     */
    /** 本类实际挂上的联动修饰符（uuid → 目标属性）：1.21.1 的修饰符没有 name，只能自己记账才能精确回收。 */
    private static final Map<UUID, Holder<Attribute>> LINK_MODIFIERS = new ConcurrentHashMap<>();
    private static void clearLinkModifiers(@Nullable LivingEntity entity) {
        if (entity == null) {
            return;
        }
        // 1.21.1 的 AttributeModifier 是 record，没有 name 字段（旧实现靠 NAME_PREFIX 前缀识别自己的修饰符）。
        // 这里改为「自己记账」：applyValue 每挂一条就把 uuid→属性 记进 LINK_MODIFIERS，
        // 清理时按这份账本精确摘除 —— 语义（只清本类加的联动修饰符）与旧版一致，且不受其它模组同名修饰符影响。
        for (Map.Entry<UUID, Holder<Attribute>> entry : LINK_MODIFIERS.entrySet()) {
            AttributeInstance instance = entity.getAttribute(entry.getValue());
            if (instance != null) {
                instance.removeModifier(AttributeHelper.modifierId(entry.getKey()));
            }
        }
        LINK_MODIFIERS.clear();
    }

    // ================================================================== 规则解析

    /**
     * 当前佩戴组合命中的规则（旧 {@code resolveRules} 的等价实现）。
     *
     * <p>规则里的 {@code slot} 指向<b>被联动饰品</b>所在的槽位，{@code curio} 是那一格里
     * 必须存在的物品 id；同一条规则只命中一次。空白之键占的是 {@code tcc_kb}，所以本条目的
     * 默认数据包规则都落在 {@code tcc_3rd / tcc_tdk} 上。</p>
     */
    public static List<CurioLinkData> resolveRules(@Nullable LivingEntity entity) {
        if (entity == null) {
            return List.of();
        }
        ICuriosItemHandler inventory = CuriosApi.getCuriosInventory(entity).orElse(null);
        if (inventory == null) {
            return List.of();
        }
        Map<String, ICurioStacksHandler> handlers = inventory.getCurios();
        if (handlers.isEmpty()) {
            return List.of();
        }
        List<CurioLinkData> matched = new ArrayList<>();
        for (CurioLinkData link : CurioLinkRegistry.links()) {
            if (SELF_ID.equals(link.curio())) {
                continue;
            }
            // 逐火之蛾/神之键已装在主手武器的 tcclib_mods 里：旧规则的 tcc_3rd/tcc_tdk 槽位
            // 改读主手武器对应槽组中已安装的模块（item id 保持不变）。
            ResourceLocation linkedGroup = legacyWeaponGroup(link.slot());
            if (linkedGroup != null) {
                if (hasInstalledLinkedMod(entity, linkedGroup, link.curio())) {
                    matched.add(link);
                }
                continue;
            }
            ICurioStacksHandler handler = handlers.get(link.slot());
            if (handler == null) {
                continue;
            }
            if (containsCurio(handler, link.curio())) {
                matched.add(link);
            }
        }
        return matched;
    }

    @Nullable
    private static ResourceLocation legacyWeaponGroup(String legacySlot) {
        if ("tcc_3rd".equals(legacySlot)) {
            return XlvbWeaponSlots.FLAME_MOTH;
        }
        if ("tcc_tdk".equals(legacySlot)) {
            return XlvbWeaponSlots.DIVINE_KEY;
        }
        return null;
    }

    private static boolean hasInstalledLinkedMod(LivingEntity entity, ResourceLocation group, String curioId) {
        ResourceLocation wanted = ResourceLocation.tryParse(curioId);
        if (wanted == null) {
            warnOnce("curio:" + curioId, "rule references an invalid item id \"" + curioId + "\"");
            return false;
        }
        for (InstalledWeaponMod installed : InstalledWeaponMods.installedOn(entity.getMainHandItem())) {
            if (!group.equals(installed.group())) {
                continue;
            }
            if (wanted.equals(BuiltInRegistries.ITEM.getKey(installed.stack().getItem()))) {
                return true;
            }
        }
        return false;
    }

    /** 主手武器/已安装件变化后，重算正在佩戴空白之键的实体。 */
    public static void refreshOnEquipmentChange(@Nullable LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        ItemStack worn = XlvbCurioSearch.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof KongbaiZhijian);
        if (!worn.isEmpty()) {
            ((KongbaiZhijian) worn.getItem()).refreshEffects(entity, worn);
        }
    }

    private static boolean containsCurio(ICurioStacksHandler handler, String curioId) {
        ResourceLocation id = ResourceLocation.tryParse(curioId);
        if (id == null) {
            warnOnce("curio:" + curioId, "rule references an invalid item id \"" + curioId + "\"");
            return false;
        }
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack worn = handler.getStacks().getStackInSlot(i);
            if (worn.isEmpty()) {
                continue;
            }
            if (id.equals(BuiltInRegistries.ITEM.getKey(worn.getItem()))) {
                return true;
            }
        }
        return false;
    }

    // ================================================================== 施加

    /**
     * 把一条规则换算成目标属性上的修饰符。
     *
     * <p>数值一律取「源属性的<b>当前值</b>」× 倍率：目标属性上已有的其它来源（含本规则上一轮
     * 的值）不参与计算，因此不会自我累乘。源/目标相同、源属性不存在、结果为 0 时只清理不加。</p>
     */
    private static void applyValue(LivingEntity entity, CurioLinkData link) {
        Holder<Attribute> target = AttributeHelper.resolveAttribute(link.target());
        if (target == null) {
            warnOnce("target:" + link.id(), "unknown target attribute \"" + link.target()
                    + "\" in rule \"" + link.id() + "\"");
            return;
        }
        UUID uuid = link.modifierUuid();
        if (link.source().isEmpty()) {
            // 无源属性的规则只负责「确保自己不挂任何修饰符」（旧 applyValue 的 null 分支）。
            AttributeHelper.removeModifier(entity, target, uuid);
            return;
        }
        Holder<Attribute> source = AttributeHelper.resolveAttribute(link.source());
        if (source == null) {
            warnOnce("source:" + link.id(), "unknown source attribute \"" + link.source()
                    + "\" in rule \"" + link.id() + "\"");
            AttributeHelper.removeModifier(entity, target, uuid);
            return;
        }
        if (source.equals(target)) {
            AttributeHelper.removeModifier(entity, target, uuid);
            return;
        }
        double value = entity.getAttributeValue(source) * link.ratio();
        if (value == 0.0D) {
            AttributeHelper.removeModifier(entity, target, uuid);
            return;
        }
        AttributeHelper.applyModifier(entity, target, value, uuid, link.modifierName(), link.operation());
        LINK_MODIFIERS.put(uuid, target);
    }

    /**
     * 攻击/命中时把联动修饰符对齐到「源属性当前值」（旧 {@code KongbaiZhijian#recalculate} 的等价实现）。
     *
     * <p><b>为什么需要它</b>：联动规则的数值是从源属性读出来的，而源属性会被完全不相关的东西改写
     * （药水、装备、其它饰品、外部模组的临时 buff）。这些改写没有任何事件会通知到本模组，
     * 靠「事件驱动重算」永远追不齐；旧工程的做法是在玩家出手那一刻就地重算一遍——
     * 便宜、及时，且只在佩戴空白之键时发生。</p>
     *
     * <p><b>为什么不写声明缓存</b>：本方法只在非收集模式下运行，直接落到
     * {@link #applyValue} → {@code AttributeHelper#applyModifier}，后者对新旧 (amount, operation)
     * 做相等判断，一样就跳过。所以一次「什么都没变」的出手只有几次属性读，不产生任何属性写，
     * 不会引起属性重算或客户端同步（这就是本路径的节流，不需要额外的 tick 去重）。</p>
     *
     * <p><b>为什么不用 {@code refreshEffects}</b>：那会先 {@code removeModifiers}
     * （扫全属性表清前缀）再全量重声明，代价是「每 hit 一次全属性表遍历」。这里只重算规则表里的
     * 条目，且规则表被数据包换掉时 {@link CurioLinkRegistry} 自己会调 {@link #refreshOnline}，
     * 所以不存在「规则变了但缓存是旧表」的问题（旧工程因此才需要快照陈旧判断）。</p>
     */
    public static void recalculate(@Nullable LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        ItemStack worn = XlvbCurioSearch.findFirstEquippedStack(entity,
                stack -> stack.getItem() instanceof KongbaiZhijian);
        if (worn.isEmpty()) {
            return;
        }
        for (CurioLinkData link : resolveRules(entity)) {
            applyValue(entity, link);
        }
    }

    /**
     * 数据包重载后刷新在线玩家身上已佩戴的空白之键。
     *
     * <p>由 {@link CurioLinkRegistry#apply} 在服务端线程调用；没有服务端实例（纯客户端、
     * 启动期数据加载）时直接返回。</p>
     */
    public static void refreshOnline(@Nullable MinecraftServer server) {
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ItemStack worn = XlvbCurioSearch.findFirstEquippedStack(player,
                    stack -> stack.getItem() instanceof KongbaiZhijian);
            if (worn.isEmpty()) {
                continue;
            }
            ((KongbaiZhijian) worn.getItem()).refreshEffects(player, worn);
        }
    }

    // ================================================================== 标记与 tooltip

    /** 是否记录过「装上过」（旧版规则快照的替代物，纯展示 + 佩戴豁免）。 */
    public static boolean isBoundMarkerSet(ItemStack stack) {
        return !stack.isEmpty() && ItemNbtHelper.hasTag(stack)
                && ItemNbtHelper.getTag(stack).getBoolean(BOUND_TAG);
    }

    /**
     * tooltip：条目文本由客户端根据服务端下发的规则快照渲染（{@code client.XlvbKongbaiTooltip}），
     * 这里只做 Dist 隔离 —— 专用服务器上反射不到客户端类，也就不会加载它。
     */
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            com.xlxyvergil.xlvergilbaubles.client.XlvbKongbaiTooltip.append(stack, tooltip);
        }
    }

    /** 同一类错误（同一规则/同一属性 id）只记一次日志。 */
    private static void warnOnce(String key, String message) {
        if (WARNED.add(key)) {
            Xlvergilbaubles.LOGGER.warn("[blank key] {}", message);
        }
    }
}
