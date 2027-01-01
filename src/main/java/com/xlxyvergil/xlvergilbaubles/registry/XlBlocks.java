package com.xlxyvergil.xlvergilbaubles.registry;

import com.xlxyvergil.xlvergilbaubles.Xlvergilbaubles;
import com.xlxyvergil.xlvergilbaubles.block.AltarBlock;
import com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity;
import com.xlxyvergil.xlvergilbaubles.block.AltarPedestalBlock;
import com.xlxyvergil.xlvergilbaubles.block.XlCountingBenchBlock;
import com.xlxyvergil.xlvergilbaubles.block.XlCountingBenchBlockEntity;
import com.xlxyvergil.xlvlib.modding.LibBlockItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 方块注册。
 *
 * <p>法阵完全由客户端渲染器绘制，祭坛方块本身不含大几何 —— 这样法阵可以做到 15 格大，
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

    /** 成型后整座 269 格用的占位方块 —— 方块层不渲染，由 BER 画整座。 */
    public static final RegistryObject<Block> ALTAR_STRUCTURE =
            BLOCKS.register("altar_structure",
                    com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlock::new);

    /**
     * 成型后的占位方块：268 格（结构除核心外全部）。
     *
     * <p>{@code ENTITYBLOCK_ANIMATED} 让它不在方块层渲染，整座模型由核心的 BER 画。
     * 不给它注册 BlockItem —— 玩家既拿不到也不该拿到。</p>
     */

    /** 占位方块的方块实体：每格存原方块 / 能否放物品 / 核心坐标。 */
    public static final RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<
            com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity>> ALTAR_STRUCTURE_BE =
            BLOCK_ENTITIES.register("altar_structure", () -> net.minecraft.world.level.block.entity
                    .BlockEntityType.Builder.of(
                            com.xlxyvergil.xlvergilbaubles.block.AltarStructureBlockEntity::new,
                            ALTAR_STRUCTURE.get())
                    .build(null));

    public static final RegistryObject<Item> ALTAR_ITEM =
            ITEMS.register("altar", () -> new LibBlockItem(ALTAR.get(), new Item.Properties().rarity(Rarity.UNCOMMON)));

    /** 祭坛基座：12 个环绕祭坛摆放，每个容纳一件材料。 */
    public static final RegistryObject<Block> PEDESTAL =
            BLOCKS.register("pedestal", AltarPedestalBlock::new);

    public static final RegistryObject<Item> PEDESTAL_ITEM =
            ITEMS.register("pedestal", () -> new LibBlockItem(PEDESTAL.get(), new Item.Properties().rarity(Rarity.COMMON)));

    /**
     * 泰辛工作台：右键打开事件改装件商店。
     *
     * <p>属性 {@code strength(3.0F, 6.0F) + lightLevel(8) + noOcclusion()}；
     * noOcclusion 是因为模型顶部要露出自旋核心，不能挡住后面。</p>
     */
    public static final RegistryObject<Block> COUNTING_BENCH =
            BLOCKS.register("counting_bench", () -> new XlCountingBenchBlock(
                    BlockBehaviour.Properties.of()
                            .strength(3.0F, 6.0F)
                            .lightLevel(state -> 8)
                            .noOcclusion()));

    public static final RegistryObject<Item> COUNTING_BENCH_ITEM =
            ITEMS.register("counting_bench",
                    () -> new LibBlockItem(COUNTING_BENCH.get(), new Item.Properties().rarity(Rarity.RARE)));

    public static final RegistryObject<BlockEntityType<XlCountingBenchBlockEntity>> COUNTING_BENCH_BE =
            BLOCK_ENTITIES.register("counting_bench", () -> BlockEntityType.Builder
                    .of(XlCountingBenchBlockEntity::new, COUNTING_BENCH.get())
                    .build(null));

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }
}
