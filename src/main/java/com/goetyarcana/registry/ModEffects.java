package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModEffects {

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, GoetyArcanaMod.MOD_ID);

    public static final RegistryObject<MobEffect> DREAM_GLITCH =
            EFFECTS.register("dream_glitch", com.goetyarcana.effect.DreamGlitchEffect::new);

    /** 魂啸狂暴：下一次攻击 3 倍伤害，用后反噬。 */
    public static final RegistryObject<MobEffect> SHRIEK_FRENZY =
            EFFECTS.register("shriek_frenzy", com.goetyarcana.effect.ShriekFrenzyEffect::new);

    /** 魂啸侵蚀：受伤增加、治疗减少、减速。 */
    public static final RegistryObject<MobEffect> SHRIEK_EROSION =
            EFFECTS.register("shriek_erosion", com.goetyarcana.effect.ShriekErosionEffect::new);

    /** 爱既是恨：治疗转伤害。 */
    public static final RegistryObject<MobEffect> LOVE_IS_HATE =
            EFFECTS.register("love_is_hate", com.goetyarcana.effect.LoveIsHateEffect::new);

    /** 恨既是爱：伤害转治疗。 */
    public static final RegistryObject<MobEffect> HATE_IS_LOVE =
            EFFECTS.register("hate_is_love", com.goetyarcana.effect.HateIsLoveEffect::new);

    /** 星渊坍缩：虚空套主动技的领域状态。 */
    public static final RegistryObject<MobEffect> ABYSSAL_COLLAPSE =
            EFFECTS.register("abyssal_collapse",
                    com.goetyarcana.effect.AbyssalCollapseEffect::new);

    /** 灵魂溢流：10 秒内消耗灵魂不扣。 */
    public static final RegistryObject<MobEffect> SOUL_OVERFLOW =
            EFFECTS.register("soul_overflow", com.goetyarcana.effect.SoulOverflowEffect::new);

    /** 群魂汲取：施法进度 / 受害者锁魂标记。 */
    public static final RegistryObject<MobEffect> SOUL_SIPHON =
            EFFECTS.register("soul_siphon", com.goetyarcana.effect.SoulSiphonEffect::new);

    /** 凤凰的恩赐（正面）：+70% 速度，死亡 40% 复活。 */
    public static final RegistryObject<MobEffect> PHOENIX_GRACE =
            EFFECTS.register("phoenix_grace", com.goetyarcana.effect.PhoenixGraceEffect::new);

    /** 凤凰的惩戒（负面）：受伤转为灵魂伤害、禁止复活。 */
    public static final RegistryObject<MobEffect> PHOENIX_WRATH =
            EFFECTS.register("phoenix_wrath", com.goetyarcana.effect.PhoenixWrathEffect::new);

    /** 处决：5 秒后结算。 */
    public static final RegistryObject<MobEffect> EXECUTION =
            EFFECTS.register("execution", com.goetyarcana.effect.ExecutionEffect::new);

    /** 虚空之眼：弩命中叠层。 */
    public static final RegistryObject<MobEffect> VOID_EYE =
            EFFECTS.register("void_eye", com.goetyarcana.effect.VoidEyeEffect::new);

    /** 虚空爆炸：4 秒后爆炸。 */
    public static final RegistryObject<MobEffect> VOID_EXPLOSION =
            EFFECTS.register("void_explosion", com.goetyarcana.effect.VoidExplosionEffect::new);

    /** 流血：每秒 2 点伤害，持续 6 秒。 */
    public static final RegistryObject<MobEffect> BLEED =
            EFFECTS.register("bleed", com.goetyarcana.effect.BleedEffect::new);

    /** 砰砰诅咒：被虚空苦力怕仆从炸后，普通怪生命上限压到 1 / 精英记加成。 */
    public static final RegistryObject<MobEffect> VOID_BLAST_CURSE =
            EFFECTS.register("void_blast_curse", com.goetyarcana.effect.VoidBlastCurseEffect::new);

    /** 藤毒：荒野长袍加成下的持续递增伤害（标记型 effect）。 */
    public static final RegistryObject<MobEffect> VINE_POISON =
            EFFECTS.register("vine_poison", com.goetyarcana.effect.VinePoisonEffect::new);

    /** 虚空印记：减防减伤，满 5 层爆炸。 */
    public static final RegistryObject<MobEffect> VOID_MARK =
            EFFECTS.register("void_mark", com.goetyarcana.effect.VoidMarkEffect::new);

    /** 灵魂形态：灵魂套的濒死状态。 */
    public static final RegistryObject<MobEffect> SOUL_FORM =
            EFFECTS.register("soul_form", com.goetyarcana.effect.SoulFormEffect::new);

    /** 砰砰诅咒：没被虚空苦力怕炸死的玩家受到的易伤。 */
    public static final RegistryObject<MobEffect> BOMB_CURSE =
            EFFECTS.register("bomb_curse", com.goetyarcana.effect.BombCurseEffect::new);

    /** 虚空恩庇：护身符救命后被炸出来的减伤，随时间衰减。 */
    public static final RegistryObject<MobEffect> VOID_AEGIS =
            EFFECTS.register("void_aegis", com.goetyarcana.effect.VoidAegisEffect::new);

    /** 扎根：禁止瞬移（替代 Goety 的 ender_ground）。 */
    public static final RegistryObject<MobEffect> ROOTED =
            EFFECTS.register("rooted", com.goetyarcana.effect.RootedEffect::new);

    /** 缠绕：禁止移动与使用物品/技能。 */
    public static final RegistryObject<MobEffect> ENTANGLED =
            EFFECTS.register("entangled", com.goetyarcana.effect.EntangledEffect::new);

    private ModEffects() {
    }

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
    }
}


