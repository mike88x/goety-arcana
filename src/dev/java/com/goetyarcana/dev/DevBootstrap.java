package com.goetyarcana.dev;

import com.goetyarcana.registry.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;

/**
 * dev 构建的入口：只有在 dev jar 里存在。
 *
 * <p>由主类通过反射调用（正式版里没有这个类，{@code ClassNotFoundException} 直接跳过），
 * 所以正式 jar 不会注册任何 dev 物品/资源。</p>
 */
public final class DevBootstrap {

    public static final String MOD_ID = "goetyarcana";

    private static RegistryObject<Item> devWand;

    private DevBootstrap() {
    }

    /** 在 {@code ModItems.register(modBus)} 之前调用，把 dev 物品挂到同一个 DeferredRegister。 */
    public static void registerItems() {
        devWand = ModItems.registerExtra("dev_wand",
                () -> new DevWandItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    }

    /** 创造栏：把法杖放到本模组标签页最前面。 */
    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Events {
        @SubscribeEvent
        public static void onBuildTab(BuildCreativeModeTabContentsEvent event) {
            if (devWand == null) {
                return;
            }
            if (event.getTabKey().location().getNamespace().equals(MOD_ID)) {
                event.accept(devWand.get());
            }
        }

        private Events() {
        }
    }
}
