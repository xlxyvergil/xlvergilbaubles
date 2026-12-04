package com.xlxyvergil.xlvergilbaubles.items;

import com.xlxyvergil.tcclib.api.items.IBindable;
import com.xlxyvergil.tcclib.compat.maid.MaidCompat;
import com.xlxyvergil.tcclib.util.ItemNbtHelper;
import com.xlxyvergil.tcclib.variant.CurioVariantItem;
import com.xlxyvergil.tcclib.variant.VariantDefinition;
import com.xlxyvergil.xlvergilbaubles.config.XlvbConfig;
import com.xlxyvergil.xlvergilbaubles.registry.KeyTierRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurio.DropRule;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 神之键 / 逐火之蛾饰品的绑定语义层（本 mod 私有，tcclib 中没有这一层）。
 *
 * <p>继承关系：{@code BaseCurioItem}（tcclib，属性引擎）→ {@code CurioVariantItem}（tcclib，变体机制）
 * → 本类（xlvb，绑定语义）→ 26 个具体饰品类。</p>
 *
 * <p>绑定语义有四件事，缺一件就会出可玩性问题：</p>
 * <ol>
 *   <li>装上时把归属玩家写进 NBT（{@link #TAG_BOUND} / {@link #TAG_BOUND_PLAYER} /
 *       {@link #TAG_BOUND_PLAYER_NAME}），此后只有该玩家能装；</li>
 *   <li>只有 {@link #BOUND_SLOT_IDS} 里的槽位受「需崩坏结晶才能卸下」限制，
 *       空白之键所在的 {@code tcc_kb} 故意<b>不受限</b>；</li>
 *   <li>卸下时按需消耗背包里<b>不带 NBT</b>的崩坏结晶；</li>
 *   <li>死亡掉落走 {@link DropRule#ALWAYS_KEEP}，女仆例外走 {@link DropRule#DEFAULT}。</li>
 * </ol>
 *
 * <p><b>为什么这一层不在 tcclib</b>：绑定只服务神之键，而且档位判定依赖本 mod 私有的
 * {@code key_tiers.json}；把档位搬进库等于让共享库认识「神之键有特殊档」。
 * 库侧只保留中性的 {@link IBindable} 标记，供 tooltip 基座替代 {@code instanceof} 具体类。</p>
 */
public class XlBoundCurioItem extends CurioVariantItem implements IBindable {

    // ------------------------------------------------------------------ NBT 键

    /** 是否已绑定（缺省视为未绑定）。 */
    public static final String TAG_BOUND = "IsBound";
    /** 绑定归属玩家的 UUID 字符串。 */
    public static final String TAG_BOUND_PLAYER = "BoundPlayer";
    /** 绑定归属玩家的名字，仅用于显示。 */
    public static final String TAG_BOUND_PLAYER_NAME = "BoundPlayerName";

    // ------------------------------------------------------------------ 常量

    /**
     * 受「需崩坏结晶」限制的槽位。
     *
     * <p>刻意<b>不含</b> {@code tcc_kb}：空白之键可以免费取回，它重写 {@code canUnequip} 为恒 {@code true}。</p>
     */
    private static final String[] BOUND_SLOT_IDS = {"tcc_3rd", "tcc_tdk"};

    /**
     * 崩坏结晶的物品 id。
     *
     * <p>用注册名而不是类引用：材料物品尚未在 S4 阶段注册，按 id 判定可以避免前向依赖，
     * 材料一注册即刻生效。命名空间必须与本 mod 一致。</p>
     */
    private static final ResourceLocation COLLAPSE_CRYSTAL_ID =
            new ResourceLocation("xlvergilbaubles", "collapse_crystal");

    public XlBoundCurioItem(Properties properties) {
        super(properties);
    }

    // ------------------------------------------------------------------ 1 掉落规则

    /**
     * 死亡掉落规则：默认永不掉落，避免玩家死亡后饰物流失；女仆例外（走原版掉落），
     * 因为女仆的死亡与重建由 TLM 自己管理，物品不能留在女仆身上。
     */
    @Override
    public DropRule getDropRule(SlotContext slotContext, DamageSource source, int lootingLevel,
                                boolean recentlyHit, ItemStack stack) {
        if (slotContext != null && MaidCompat.isMaid(slotContext.entity())) {
            return DropRule.DEFAULT;
        }
        return DropRule.ALWAYS_KEEP;
    }

    // ------------------------------------------------------------------ 2 卸载门禁

    /**
     * 能否卸下。六个放行分支，任一成立即放行：
     * <ol>
     *   <li>{@code slotContext} 为空（无上下文，别拦）</li>
     *   <li>女仆且已濒死 —— 死亡流程必须能脱下，否则物品卡在尸体上</li>
     *   <li>解析不到归属玩家 —— 非玩家非女仆的载体，不施加限制</li>
     *   <li>创造模式 —— 便于测试与搭建</li>
     *   <li>不在 {@link #BOUND_SLOT_IDS} 内的槽位</li>
     *   <li>当前档位允许直接卸下，或背包里有可用的崩坏结晶</li>
     * </ol>
     */
    @Override
    public boolean canUnequip(SlotContext slotContext, ItemStack stack) {
        if (slotContext == null) {
            return true;
        }
        LivingEntity wearer = slotContext.entity();
        if (wearer != null && MaidCompat.isMaid(wearer) && wearer.isDeadOrDying()) {
            return true;
        }
        Player owner = resolveOwner(slotContext);
        if (owner == null) {
            return true;
        }
        if (owner.isCreative()) {
            return true;
        }
        if (!isBoundSlot(slotContext)) {
            return true;
        }
        return isTierRemovable(stack) || hasCollapseCrystal(owner);
    }

    // ------------------------------------------------------------------ 3 卸下时消耗结晶

    /**
     * 卸下钩子：走 {@link #canUnequip} 放行但<b>不是</b>靠档位豁免时，消耗一枚崩坏结晶。
     *
     * <p>必须与 {@link #canUnequip} 用同一套条件，否则会出现「门禁说要有结晶、真卸下却没扣」的免费开门。</p>
     */
    @Override
    public void onUnequip(SlotContext slotContext, ItemStack newStack, ItemStack stack) {
        if (slotContext != null) {
            LivingEntity wearer = slotContext.entity();
            boolean maidDying = wearer != null && MaidCompat.isMaid(wearer) && wearer.isDeadOrDying();
            Player owner = resolveOwner(slotContext);
            if (owner != null && !owner.isCreative() && isBoundSlot(slotContext)
                    && !maidDying && !isTierRemovable(stack)) {
                consumeCollapseCrystal(owner);
            }
        }
        super.onUnequip(slotContext, newStack, stack);
    }

    // ------------------------------------------------------------------ 4 装上时绑定

    /**
     * 装备钩子：首次装备时把归属玩家写进 NBT，之后不再改写（避免换主人后把旧归属冲掉）。
     */
    @Override
    public void onEquip(SlotContext slotContext, ItemStack prevStack, ItemStack stack) {
        bindIfNeeded(slotContext, stack);
        ensureCapCounters(stack);
        super.onEquip(slotContext, prevStack, stack);
    }

    // ------------------------------------------------------------------ 5 归属校验

    /**
     * 装备前置：已绑定且归属不是当前载体玩家时拒绝。
     *
     * <p>顺序上是「归属判定 **与** 父类判定」——父类要负责无效变体、槽位标识、同物品去重与互斥表，
     * 不能被这里的返回值短路掉。</p>
     */
    @Override
    public boolean canEquip(SlotContext slotContext, ItemStack stack) {
        return canEquipOwner(slotContext, stack) && super.canEquip(slotContext, stack);
    }

    // ------------------------------------------------------------------ 8 tooltip

    /**
     * 补一行「需崩坏结晶才能卸下」。
     *
     * <p>已绑定提示不在这里追加：库的 {@code CurioTooltipHandler} 会读 {@link #getBindHint} 画那一行，
     * 这里再写一次会重复。</p>
     */
    @Override
    protected void appendVariantTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip,
                                        TooltipFlag flag, VariantDefinition definition) {
        super.appendVariantTooltip(stack, level, tooltip, flag, definition);
        if (requiresCollapseCrystal(stack)) {
            tooltip.add(Component.translatable("tooltip.xlvergilbaubles.requires_collapse_crystal")
                    .withStyle(ChatFormatting.RED));
        }
    }

    // ------------------------------------------------------------------ IBindable

    @Override
    public boolean isBound(ItemStack stack) {
        return isBoundTag(stack);
    }

    /** 静态版本：装备钩子等静态上下文需要它（{@link #bindIfNeeded} 是静态的）。 */
    private static boolean isBoundTag(ItemStack stack) {
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        return tag != null && tag.getBoolean(TAG_BOUND);
    }

    @Override
    @Nullable
    public Component getBindHint(ItemStack stack) {
        if (!isBound(stack)) {
            return null;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        String name = tag == null ? "" : tag.getString(TAG_BOUND_PLAYER_NAME);
        if (name.isEmpty()) {
            return Component.translatable("tooltip.xlvergilbaubles.bound_unknown")
                    .withStyle(ChatFormatting.RED);
        }
        return Component.translatable("tooltip.xlvergilbaubles.bound", name)
                .withStyle(ChatFormatting.RED);
    }

    // ------------------------------------------------------------------ 7 结晶

    /**
     * 卸下是否必须消耗崩坏结晶（供 tooltip 与门禁共用同一判据）。
     */
    public boolean requiresCollapseCrystal(ItemStack stack) {
        return isBound(stack) && !isTierRemovable(stack);
    }

    /**
     * 是否是可当「钥匙」用的崩坏结晶：类型匹配，且<b>不带任何 NBT</b>。
     *
     * <p>带 NBT 的结晶可能是玩家的收藏品或被别的模组标记过的物品，不能拿来当消耗品。</p>
     */
    private static boolean isConsumableCrystal(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (!COLLAPSE_CRYSTAL_ID.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()))) {
            return false;
        }
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        return tag == null || tag.isEmpty();
    }

    private static boolean hasCollapseCrystal(Player player) {
        for (ItemStack stack : player.getInventory().items) {
            if (isConsumableCrystal(stack)) {
                return true;
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (isConsumableCrystal(stack)) {
                return true;
            }
        }
        return false;
    }

    private static void consumeCollapseCrystal(Player player) {
        for (ItemStack stack : player.getInventory().items) {
            if (isConsumableCrystal(stack)) {
                stack.shrink(1);
                return;
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (isConsumableCrystal(stack)) {
                stack.shrink(1);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ 6 槽位与档位

    /** 当前槽位是否受「需崩坏结晶」限制。 */
    private static boolean isBoundSlot(SlotContext slotContext) {
        String identifier = slotContext.identifier();
        if (identifier == null) {
            return false;
        }
        for (String slotId : BOUND_SLOT_IDS) {
            if (slotId.equals(identifier)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 当前档位是否允许直接卸下。
     *
     * <p>档位来自本 mod 私有的 {@code key_tiers.json}（经 {@link KeyTierRegistry}）；
     * 查不到档位（{@code NONE}）视为不受限——那是数据缺失，不能因此把玩家的饰品锁死。</p>
     */
    private static boolean isTierRemovable(ItemStack stack) {
        return switch (KeyTierRegistry.tierOf(stack)) {
            case T1 -> XlvbConfig.TIER1_CURIO_REMOVABLE.get();
            case T2 -> XlvbConfig.TIER2_CURIO_REMOVABLE.get();
            case T3 -> XlvbConfig.TIER3_CURIO_REMOVABLE.get();
            case SPECIAL -> XlvbConfig.SPECIAL_CURIO_REMOVABLE.get();
            default -> true;
        };
    }

    // ------------------------------------------------------------------ 归属

    /**
     * 解析「归属玩家」：玩家本人，或女仆的主人。
     *
     * <p>与 tcclib 枪械触发器的约定一致 —— 女仆身上发生的一切都记在主人名下。</p>
     */
    @Nullable
    private static Player resolveOwner(SlotContext slotContext) {
        LivingEntity wearer = slotContext.entity();
        if (wearer == null) {
            return null;
        }
        return MaidCompat.resolveOwnerPlayer(wearer);
    }

    /** 首次装备时写入绑定 NBT；已绑定则原样保留。 */
    private static void bindIfNeeded(SlotContext slotContext, ItemStack stack) {
        if (isBoundTag(stack)) {
            return;
        }
        Player owner = resolveOwner(slotContext);
        if (owner == null) {
            return;
        }
        ItemNbtHelper.updateTag(stack, tag -> {
            if (tag.getBoolean(TAG_BOUND)) {
                return;
            }
            tag.putBoolean(TAG_BOUND, true);
            tag.putString(TAG_BOUND_PLAYER, owner.getStringUUID());
            tag.putString(TAG_BOUND_PLAYER_NAME, owner.getGameProfile().getName());
        });
    }

    /** 归属校验：未绑定 / 无归属玩家 → 放行；已绑定但归属不同 → 拒绝。 */
    private static boolean canEquipOwner(SlotContext slotContext, ItemStack stack) {
        CompoundTag tag = ItemNbtHelper.getTag(stack);
        if (tag == null || !tag.getBoolean(TAG_BOUND)) {
            return true;
        }
        Player owner = resolveOwner(slotContext);
        if (owner == null) {
            return true;
        }
        String boundPlayer = tag.getString(TAG_BOUND_PLAYER);
        return boundPlayer.isEmpty() || boundPlayer.equals(owner.getStringUUID());
    }

    // ------------------------------------------------------------------ 扩展点

    /**
     * 装备时确保「档位成长计数」NBT 存在。
     *
     * <p>S6（进化系统）实现：旧工程在这里读 {@code evolution_rules.json} 的 attribute 规则，
     * 为每条的 {@code Progress_} 计数键补默认值。S4 阶段没有进化数据，留空。</p>
     */
    protected void ensureCapCounters(ItemStack stack) {
    }
}
