package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 自定义音效与尖啸之夜音乐事件。 */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, GoetyArcanaMod.MOD_ID);

    /** 虚空爆炸：低沉的爆响 + 虚空回响。 */
    public static final RegistryObject<SoundEvent> VOID_EXPLOSION = register("void_explosion");

    /** 尖啸祭坛搭建成型：清越幽邃共鸣音。 */
    public static final RegistryObject<SoundEvent> SHRIEK_ALTAR_FORMED = register("shriek_altar_formed");

    /** 尖啸祭坛 5 秒激活仪式：低频震颤蓄力与汇流裂响。 */
    public static final RegistryObject<SoundEvent> SHRIEK_ALTAR_RITUAL = register("shriek_altar_ritual");

    /** 尖啸之夜降临：裂月撕裂 + 远渊长啸。 */
    public static final RegistryObject<SoundEvent> SHRIEK_NIGHT_START = register("shriek_night_start");

    /** 尖啸之夜随机氛围音（包含远啸与裂月寒风双变体）。 */
    public static final RegistryObject<SoundEvent> SHRIEK_NIGHT_AMBIENT = register("shriek_night_ambient");

    /** 尖啸之夜黎明退散：纯五度清冷余韵。 */
    public static final RegistryObject<SoundEvent> SHRIEK_NIGHT_END = register("shriek_night_end");

    /** 尖啸之夜 64 秒无缝循环氛围音乐（stream: true）。 */
    public static final RegistryObject<SoundEvent> SHRIEK_NIGHT_BGM = register("shriek_night_bgm");

    private ModSounds() {
    }

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUND_EVENTS.register(name,
                () -> SoundEvent.createVariableRangeEvent(
                        new ResourceLocation(GoetyArcanaMod.MOD_ID, name)));
    }

    public static void register(IEventBus bus) {
        SOUND_EVENTS.register(bus);
    }
}
