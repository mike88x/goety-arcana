package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 自定义音效与尖啸之夜音乐事件（完整含 Phase 1 + Phase 2A + Phase 2B 共 21 项）。 */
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

    /** 尖啸之夜 48 秒无缝循环结构化氛围音乐。 */
    public static final RegistryObject<SoundEvent> SHRIEK_NIGHT_BGM = register("shriek_night_bgm");

    // -----------------------------------------------------------------------
    // Phase 2A：灵魂盾 / 残魂 / 跨维度传送裂隙音效
    // -----------------------------------------------------------------------

    /** 怪物灵魂盾受击：清脆冰晶格挡音。 */
    public static final RegistryObject<SoundEvent> SHRIEK_SHIELD_HIT = register("shriek_shield_hit");

    /** 怪物灵魂盾击碎：脆裂瞬态与灵能泄压轰鸣。 */
    public static final RegistryObject<SoundEvent> SHRIEK_SHIELD_BREAK = register("shriek_shield_break");

    /** 死亡原地凝结残魂：冷幽风啸与空洞铜钟。 */
    public static final RegistryObject<SoundEvent> SHRIEK_ECHO_SPAWN = register("shriek_echo_spawn");

    /** 跨维度传送裂隙撕开：空间撕扯爆响与深渊回响。 */
    public static final RegistryObject<SoundEvent> SHRIEK_RIFT_OPEN = register("shriek_rift_open");

    /** 怪物自传送裂隙钻出：柔和空间跃迁吐出脉冲。 */
    public static final RegistryObject<SoundEvent> SHRIEK_RIFT_SPAWN = register("shriek_rift_spawn");

    /** 传送裂隙打爆封口或坍缩：晶核碎裂与封口回响。 */
    public static final RegistryObject<SoundEvent> SHRIEK_RIFT_CLOSE = register("shriek_rift_close");

    // -----------------------------------------------------------------------
    // Phase 2B：三只专属小怪 + 魂啸狂暴 / 魂啸侵蚀音效
    // -----------------------------------------------------------------------

    /** 幽鸣怨灵施放尖啸声波：空灵尖啸共振与金属鬼面颤音。 */
    public static final RegistryObject<SoundEvent> SHRIEK_WRAITH_SHRIEK = register("shriek_wraith_shriek");

    /** 幽鸣怨灵受击：骨质鬼面脆裂空响。 */
    public static final RegistryObject<SoundEvent> SHRIEK_WRAITH_HURT = register("shriek_wraith_hurt");

    /** 提灯招魂俑抽吸残魂或续命裂隙：阴冷铜铃与吸魂气鸣。 */
    public static final RegistryObject<SoundEvent> SHRIEK_LANTERN_CHANT = register("shriek_lantern_chant");

    /** 提灯招魂俑释放群体回血与狂暴脉冲：幽青铜钟共振。 */
    public static final RegistryObject<SoundEvent> SHRIEK_LANTERN_PULSE = register("shriek_lantern_pulse");

    /** 裂隙潜猎者高速扑击：撕风利爪与暗兽尖啸。 */
    public static final RegistryObject<SoundEvent> SHRIEK_STALKER_LUNGE = register("shriek_stalker_lunge");

    /** 裂隙潜猎者吞噬残魂狂化：吸扯升调后爆发低吼。 */
    public static final RegistryObject<SoundEvent> SHRIEK_STALKER_DEVOUR = register("shriek_stalker_devour");

    /** 「魂啸狂暴」+200% 下次伤害爆发并自损：炽紫电爆重击。 */
    public static final RegistryObject<SoundEvent> SHRIEK_FRENZY_STRIKE = register("shriek_frenzy_strike");

    /** 「魂啸侵蚀」挂上玩家瞬间：寒骨侵蚀低鸣。 */
    public static final RegistryObject<SoundEvent> SHRIEK_EROSION_APPLY = register("shriek_erosion_apply");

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
