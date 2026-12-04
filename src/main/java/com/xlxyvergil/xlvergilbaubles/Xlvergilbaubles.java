package com.xlxyvergil.xlvergilbaubles;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(Xlvergilbaubles.MODID)
public class Xlvergilbaubles {
    public static final String MODID = "xlvergilbaubles";

    public Xlvergilbaubles() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        // TODO: DeferredRegister 注册（mod bus）+ 游戏事件监听（MinecraftForge.EVENT_BUS）。
    }
}
