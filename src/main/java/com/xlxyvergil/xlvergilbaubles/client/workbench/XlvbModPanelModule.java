package com.xlxyvergil.xlvergilbaubles.client.workbench;

import java.util.Set;

import com.xlxyvergil.tcclib.client.workbench.ClientWeaponModPanelModule;
import com.xlxyvergil.tcclib.client.workbench.WeaponModPanelView;
import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import com.xlxyvergil.tcclib.weapon.WeaponModSlots;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelFrame;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelLayout;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelResolution;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelSize;
import com.xlxyvergil.tcclib.workbench.menu.TeshinShopMenu;
import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.weapon.XlvbWeaponSlots;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * xlvb 自有的武器改装槽位面板模块（仅物理客户端加载）。
 *
 * <p>模块只认领 {@code xlvergilbaubles:flame_moth / divine_key / event_record} 三组，每组当前各 1 格。
 * 槽组定义仍完全来自 {@code data/xlvergilbaubles/weapon_mod_slots/*.json}；本模块只负责把真实槽位
 * 只声明一个 62×18 的横排区域，由 TCCLib 按唯一序号排在 TCC 模块下方，并自绘槽框、数据包背景图、物品与悬停高亮。
 * 不读取、不校验也不绘制 TCC 的槽组，
 * 不实现容量、极性、Forma 或 Catalyst 业务。</p>
 *
 * <p><b>原生交互：</b>槽位坐标由 TCCLib 解析后写回真实 {@code Slot}，物品点击、拖拽、Shift、数字键与容器
 * 同步仍走 TCCLib 菜单的原版路径。本模块没有额外图标、按钮或弹层，因此不消费鼠标/键盘事件；
 * {@code renderForeground} 只读菜单同步的物品栈，不写 NBT、不预测扣料。</p>
 */
public final class XlvbModPanelModule implements ClientWeaponModPanelModule {

    /** 稳定模块 id（只在本模组命名空间内）。 */
    public static final ResourceLocation MODULE_ID =
            ResourceLocation.fromNamespaceAndPath(Xlvergilbaubles.MODID, "modding_panel");

    /** 客户端 setup 在 {@code FMLClientSetupEvent#enqueueWork} 注册的单例。 */
    public static final XlvbModPanelModule INSTANCE = new XlvbModPanelModule();

    /** 全页唯一模块序号：TCC 为 1，xlvb 为 2，因此由库排在 TCC 模块下方。 */
    public static final int MODULE_ORDER = 2;

    /** 只读认领集合：恰好三个 xlvb 自有槽组。 */
    public static final Set<ResourceLocation> CLAIMED_GROUPS = Set.of(
            XlvbWeaponSlots.FLAME_MOTH,
            XlvbWeaponSlots.DIVINE_KEY,
            XlvbWeaponSlots.EVENT_RECORD);

    /** 自上而下固定展示顺序：逐火之蛾 → 神之键 → 事件计数。 */
    private static final ResourceLocation[] ORDERED_GROUPS = {
            XlvbWeaponSlots.FLAME_MOTH,
            XlvbWeaponSlots.DIVINE_KEY,
            XlvbWeaponSlots.EVENT_RECORD
    };

    /** 参考槽位视觉边长（与原生 Slot/数据包约定一致）。 */
    private static final int SLOT_SIZE = 18;
    /** 三槽横排在右侧槽群下方，列距 18px 槽宽 + 4px 间距。 */
    private static final int HORIZONTAL_PITCH = 22;
    /** 模块自报尺寸：三格横排总宽 18 + 22 + 22 = 62，槽高 18。 */
    private static final int MODULE_WIDTH = SLOT_SIZE + HORIZONTAL_PITCH * (ORDERED_GROUPS.length - 1);
    private static final int MODULE_HEIGHT = SLOT_SIZE;

    /** 与其他 TCCLib 槽位一致的半透明能量蓝悬停外辉光。 */
    private static final int HOVER_GLOW = 0x3C2E7FA8;

    private XlvbModPanelModule() {
    }

    @Override
    public ResourceLocation id() {
        return MODULE_ID;
    }

    @Override
    public int order() {
        return MODULE_ORDER;
    }

    @Override
    public WeaponModPanelSize size(WeaponModPanelFrame frame) {
        return new WeaponModPanelSize(MODULE_WIDTH, MODULE_HEIGHT);
    }

    @Override
    public Set<ResourceLocation> claimedGroups() {
        return CLAIMED_GROUPS;
    }

    /**
     * 为 xlvb 三组各声明唯一一格、相对自己模块盒左上角的本地坐标。三格横排在 62×18 的盒内，列距 22px。
     * 库负责按序号分配并居中该盒，xlvb 不再猜测其它模块的坐标，也不声明武器格或默认托盘。
     */
    @Override
    public WeaponModPanelLayout layout(WeaponModPanelFrame frame) {
        return WeaponModPanelLayout.builder()
                .slots(XlvbWeaponSlots.FLAME_MOTH, new int[]{0}, new int[]{0})
                .slots(XlvbWeaponSlots.DIVINE_KEY, new int[]{HORIZONTAL_PITCH}, new int[]{0})
                .slots(XlvbWeaponSlots.EVENT_RECORD, new int[]{HORIZONTAL_PITCH * 2}, new int[]{0})
                .build();
    }

    @Override
    public void renderForeground(GuiGraphics g, WeaponModPanelView view, int mouseX, int mouseY,
                                 float partialTick) {
        if (g == null || view == null || view.tab() != TeshinShopMenu.TAB_MOD || view.menu() == null) {
            return;
        }
        // 本模块未生效时绝不重复绘制其它模块或默认槽位。
        if (!view.resolution().isModuleActive(MODULE_ID) || view.resolution().layoutOf(MODULE_ID) == null) {
            return;
        }
        ItemStack weapon = view.menu().weaponStack();
        if (weapon == null || weapon.isEmpty()) {
            // 没有待改装武器时不画孤立槽位，保留库的空武器提示。
            return;
        }
        int originX = view.leftPos();
        int originY = view.topPos();
        int relX = mouseX - originX;
        int relY = mouseY - originY;
        Font font = view.font();
        for (ResourceLocation groupId : ORDERED_GROUPS) {
            // ordinal 完全由当前数据包注册表按 group + index 动态求得，不假设 10..12 或固定全局顺序。
            int ordinal = WeaponModSlots.ordinalOf(groupId, 0);
            if (ordinal < 0 || !view.resolution().isModuleOwned(ordinal)
                    || view.resolution().ownerOf(ordinal) != this) {
                continue;
            }
            int sx = view.resolution().slotX(ordinal);
            int sy = view.resolution().slotY(ordinal);
            if (sx == WeaponModPanelResolution.HIDDEN_COORD || sy == WeaponModPanelResolution.HIDDEN_COORD) {
                continue;
            }
            drawOwnedSlot(g, view, font, groupId, ordinal, originX + sx, originY + sy, relX, relY, sx, sy);
        }
    }

    /** 自绘一枚认领槽位：悬停外辉光 → 数据包槽框/底色 → 数据包背景图（flush 后立即 blit）→ 物品及装饰。 */
    private static void drawOwnedSlot(GuiGraphics g, WeaponModPanelView view, Font font, ResourceLocation groupId,
                                      int ordinal, int itemX, int itemY, int relX, int relY,
                                      int slotRelX, int slotRelY) {
        WeaponModSlotGroup group = WeaponModSlots.get(groupId);
        if (group == null) {
            return;
        }
        boolean hovered = relX >= slotRelX - 1 && relX < slotRelX + SLOT_SIZE - 1
                && relY >= slotRelY - 1 && relY < slotRelY + SLOT_SIZE - 1;
        int frameX = itemX - 1;
        int frameY = itemY - 1;
        if (hovered) {
            g.fill(frameX - 1, frameY - 1, frameX + SLOT_SIZE + 1, frameY + SLOT_SIZE + 1, HOVER_GLOW);
        }
        g.fill(frameX, frameY, frameX + SLOT_SIZE, frameY + SLOT_SIZE,
                hovered ? group.hoverBorderColor() : group.borderColor());
        g.fill(frameX + 1, frameY + 1, frameX + SLOT_SIZE - 1, frameY + SLOT_SIZE - 1,
                hovered ? group.hoverFillColor() : group.fillColor());
        ResourceLocation texture = group.texture();
        if (texture != null) {
            // GuiGraphics.fill 是缓冲绘制，blit 立即绘制：必须先提交槽框/底色，背景图才不会被随后 flush 覆盖。
            g.flush();
            g.blit(texture, frameX, frameY, SLOT_SIZE, SLOT_SIZE,
                    0.0F, 0.0F, 256, 256, 256, 256);
        }
        ItemStack stack = view.menu().installedMod(ordinal);
        if (stack != null && !stack.isEmpty()) {
            g.renderItem(stack, itemX, itemY);
            g.renderItemDecorations(font, stack, itemX, itemY);
        }
    }

    // 本模块没有按钮、图标、角标或弹层。槽位上的原生物品点击/拖拽必须继续交给 TCCLib 菜单的真实 Slot，
    // 因此鼠标与键盘钩子保持默认不消费（返回 false），不拦截、不预测、也不写菜单或物品状态。
}
