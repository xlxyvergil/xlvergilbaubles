package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarBlock;
import com.xlxyvergil.xlvergilbaubles.block.AltarBlockEntity;
import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlock;
import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlockEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 方块注册。
 *
 * <p>目前只有 {@code altar}：祭坛台座。上方的法阵由客户端渲染器绘制，
 * 方块本身不包含任何几何——这样法阵可以做成 15 格大的发光面，
 * 而不用担心方块模型/碰撞箱被撑爆。</p>
 */
public final class XlBlocks {

    private XlBlocks() {
    }

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, Xlvergilbaubles.MODID);

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, Xlvergilbaubles.MODID);

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Xlvergilbaubles.MODID);

    public static final RegistryObject<Block> ALTAR =
            BLOCKS.register("altar", AltarBlock::new);

    public static final RegistryObject<Item> ALTAR_ITEM =
            ITEMS.register("altar", () -> new BlockItem(ALTAR.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<AltarBlockEntity>> ALTAR_BE =
            BLOCK_ENTITIES.register("altar", () -> BlockEntityType.Builder
                    .of(AltarBlockEntity::new, ALTAR.get())
                    .build(null));

    /** 祭坛基座：12 个环绕祭坛摆放，每个容纳一件材料。 */
    public static final RegistryObject<Block> PEDESTAL =
            BLOCKS.register("pedestal", AltarPedestalBlock::new);

    public static final RegistryObject<Item> PEDESTAL_ITEM =
            ITEMS.register("pedestal", () -> new BlockItem(PEDESTAL.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<AltarPedestalBlockEntity>> PEDESTAL_BE =
            BLOCK_ENTITIES.register("pedestal", () -> BlockEntityType.Builder
                    .of(AltarPedestalBlockEntity::new, PEDESTAL.get())
                    .build(null));

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }
}
