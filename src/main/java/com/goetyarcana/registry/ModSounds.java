package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 自定义音效与尖啸之夜音乐事件（完整超集：含既有 21 项 + Phase 3 新增 9 项，共 30 项）。 */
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

    // -----------------------------------------------------------------------
    // Phase 3：限定精英怪「尖啸拼骸」+ 异形武器「骸啸裂颚」音效
    // -----------------------------------------------------------------------

    /** 尖啸拼骸 1B 三魂撕裂拼装开场：抽魂扯裂 + 三拍骨铁咬合 + 落地双首战吼。 */
    public static final RegistryObject<SoundEvent> SHRIEK_AMALGAM_INTRO = register("shriek_amalgam_intro");

    /** 尖啸拼骸受击：黑铁骨笼闷震与骨裂嘶声。 */
    public static final RegistryObject<SoundEvent> SHRIEK_AMALGAM_HURT = register("shriek_amalgam_hurt");

    /** 尖啸拼骸死亡：缝合核心过载碎裂与三魂溃散长余韵。 */
    public static final RegistryObject<SoundEvent> SHRIEK_AMALGAM_DEATH = register("shriek_amalgam_death");

    /** 尖啸拼骸重击震地：巨爪/提灯砸地低频冲击与暗鸣。 */
    public static final RegistryObject<SoundEvent> SHRIEK_AMALGAM_SLAM = register("shriek_amalgam_slam");

    /** 骸啸裂颚左键断面蛇腹鞭刃：骨节脱节破风抽击与收刀脆响。 */
    public static final RegistryObject<SoundEvent> SHRIEKMAW_WHIP = register("shriekmaw_whip");

    /** 骸啸裂颚短按右键套臂骸骨重炮：铁肋扣臂锁死 + 膛口炮轰鸣。 */
    public static final RegistryObject<SoundEvent> SHRIEKMAW_CANNON = register("shriekmaw_cannon");

    /** 骸啸裂颚重炮弹撞击目标或地形轰爆：低频重锤冲击 + 骨壳碎裂深渊滚雷。 */
    public static final RegistryObject<SoundEvent> NIGHTQUELL_WARD_USE =
            register("nightquell_ward_use");

    public static final RegistryObject<SoundEvent> FROST_RIMEFALL_CAST = register("frost.rimefall_cast");
    public static final RegistryObject<SoundEvent> FROST_SHATTER_BURST = register("frost.shatter_burst");
    public static final RegistryObject<SoundEvent> FROST_PERMAFROST_DOMAIN_OPEN = register("frost.permafrost_domain_open");
    public static final RegistryObject<SoundEvent> FROST_PERMAFROST_DOMAIN_LOOP = register("frost.permafrost_domain_loop");
    public static final RegistryObject<SoundEvent> FROST_EVERWINTER_WARD_BREAK = register("frost.everwinter_ward_break");
    public static final RegistryObject<SoundEvent> FROST_BLIZZARD_WIND_LOOP = register("frost.blizzard_wind_loop");
    public static final RegistryObject<SoundEvent> FROST_RIME_CALLER_ACTIVATE = register("frost.rime_caller_activate");
    public static final RegistryObject<SoundEvent> FROST_RIMECASTER_INTRO = register("frost.rimecaster_intro");
    public static final RegistryObject<SoundEvent> FROST_RIMECASTER_SHIELD_DEFLECT = register("frost.rimecaster_shield_deflect");
    public static final RegistryObject<SoundEvent> FROST_RIMECASTER_SHIELD_BREAK = register("frost.rimecaster_shield_break");
    public static final RegistryObject<SoundEvent> FROST_RIMECASTER_ICICLE_CAST = register("frost.rimecaster_icicle_cast");
    public static final RegistryObject<SoundEvent> FROST_RIMECASTER_ICE_WALL = register("frost.rimecaster_ice_wall");
    public static final RegistryObject<SoundEvent> FROST_RIMECASTER_SPIKE = register("frost.rimecaster_spike");
    public static final RegistryObject<SoundEvent> FROST_RIMECASTER_ORB = register("frost.rimecaster_orb");
    public static final RegistryObject<SoundEvent> FROST_RIMECASTER_DEATH = register("frost.rimecaster_death");

    public static final RegistryObject<SoundEvent> VOID_PHASE_SHIFT = register("void_phase_shift");
    public static final RegistryObject<SoundEvent> VOID_RIFT_STEP = register("void_rift_step");
    public static final RegistryObject<SoundEvent> SOUL_AEGIS_CAST = register("soul_aegis_cast");
    public static final RegistryObject<SoundEvent> SOUL_AERIAL_DASH = register("soul_aerial_dash");
    public static final RegistryObject<SoundEvent> SOUL_DIVE_WHOOSH = register("soul_dive_whoosh");
    public static final RegistryObject<SoundEvent> SOUL_DIVE_IMPACT = register("soul_dive_impact");
    public static final RegistryObject<SoundEvent> SOUL_PHOENIX_CRY = register("soul_phoenix_cry");

    public static final RegistryObject<SoundEvent> RESONANT_SHRIEK_CAST =
            register("resonant_shriek_cast");
    public static final RegistryObject<SoundEvent> RESONANT_SHRIEK_CHAIN =
            register("resonant_shriek_chain");
    public static final RegistryObject<SoundEvent> RESONANT_SHRIEK_BEAM =
            register("resonant_shriek_beam");

    public static final RegistryObject<SoundEvent> SHRIEKMAW_CANNON_IMPACT = register("shriekmaw_cannon_impact");

    /** 骸啸裂颚长按右键肋骨魂盾展开：6 肋扇形张开与魂膜嗡鸣。 */
    public static final RegistryObject<SoundEvent> SHRIEKMAW_SHIELD_OPEN = register("shriekmaw_shield_open");

    /** 骸啸裂颚举盾左键尖锥冲撞：魂盾破风突进与闷雷撞击爆震。 */
    public static final RegistryObject<SoundEvent> SHRIEKMAW_SHIELD_BASH = register("shriekmaw_shield_bash");

    public static final RegistryObject<SoundEvent> DREAM_ABYSS_BGM = register("dream_abyss_bgm");
    public static final RegistryObject<SoundEvent> DREAM_ABYSS_AMBIENT = register("dream_abyss_ambient");
    public static final RegistryObject<SoundEvent> DREAM_MIMIC_SHIFT = register("dream_mimic_shift");
    public static final RegistryObject<SoundEvent> DREAM_MIMIC_AMBIENT = register("dream_mimic_ambient");
    public static final RegistryObject<SoundEvent> SANCTUM_WARDEN_CAST = register("sanctum_warden_cast");
    public static final RegistryObject<SoundEvent> SANCTUM_WARDEN_SLASH = register("sanctum_warden_slash");
    public static final RegistryObject<SoundEvent> SANCTUM_WARDEN_HURT = register("sanctum_warden_hurt");
    public static final RegistryObject<SoundEvent> SANCTUM_WARDEN_DEATH = register("sanctum_warden_death");
    public static final RegistryObject<SoundEvent> DREAM_GAZER_STARE = register("dream_gazer_stare");
    public static final RegistryObject<SoundEvent> DREAM_GAZER_JUMPSCARE = register("dream_gazer_jumpscare");
    public static final RegistryObject<SoundEvent> DREAM_GAZER_VANISH_EERIE = register("dream_gazer_vanish_eerie");
    public static final RegistryObject<SoundEvent> DREAM_GAZER_VANISH = register("dream_gazer_vanish");
    public static final RegistryObject<SoundEvent> SOUL_TRICKSTER_GIGGLE = register("soul_trickster_giggle");
    public static final RegistryObject<SoundEvent> SOUL_TRICKSTER_FLEE = register("soul_trickster_flee");
    public static final RegistryObject<SoundEvent> DREAM_MANTA_CALL = register("dream_manta_call");
    public static final RegistryObject<SoundEvent> DREAM_MANTA_FLAP = register("dream_manta_flap");
    public static final RegistryObject<SoundEvent> DREAM_ATLAS_OPEN = register("dream_atlas_open");
    public static final RegistryObject<SoundEvent> DREAM_ATLAS_RESONATE = register("dream_atlas_resonate");
    public static final RegistryObject<SoundEvent> SANCTUM_NODE_ACTIVATE = register("sanctum_node_activate");
    public static final RegistryObject<SoundEvent> SANCTUM_SEAL_BREAK = register("sanctum_seal_break");

    public static final RegistryObject<SoundEvent> DREAM_JELLY_PULSE = register("dream_jelly_pulse");
    public static final RegistryObject<SoundEvent> MOSS_FAWN_AMBIENT = register("moss_fawn_ambient");
    public static final RegistryObject<SoundEvent> LUNAR_HARE_HOP = register("lunar_hare_hop");
    public static final RegistryObject<SoundEvent> LUNAR_SNAIL_CHIME = register("lunar_snail_chime");

    public static final RegistryObject<SoundEvent> DREAM_GAZER_TAPE_STATIC = register("dream_gazer_tape_static");

    // Omniforge Revenant — combat cues, four acts and a one-shot coda.
    public static final RegistryObject<SoundEvent> OMNIFORGE_INTRO = register("omniforge_intro");
    public static final RegistryObject<SoundEvent> OMNIFORGE_PHASE_SHIFT = register("omniforge_phase_shift");
    public static final RegistryObject<SoundEvent> OMNIFORGE_BANISH_CHAIN = register("omniforge_banish_chain");
    public static final RegistryObject<SoundEvent> OMNIFORGE_BANISH_FINALE = register("omniforge_banish_finale");
    public static final RegistryObject<SoundEvent> OMNIFORGE_LAW_REJECT = register("omniforge_law_reject");
    public static final RegistryObject<SoundEvent> OMNIFORGE_LAW_BREAK = register("omniforge_law_break");
    public static final RegistryObject<SoundEvent> OMNIFORGE_CAST_LIGHT = register("omniforge_cast_light");
    public static final RegistryObject<SoundEvent> OMNIFORGE_CAST_HEAVY = register("omniforge_cast_heavy");
    public static final RegistryObject<SoundEvent> OMNIFORGE_EDICT_CHARGE = register("omniforge_edict_charge");
    public static final RegistryObject<SoundEvent> OMNIFORGE_EDICT_VOLLEY = register("omniforge_edict_volley");
    public static final RegistryObject<SoundEvent> OMNIFORGE_EDICT_FINALE = register("omniforge_edict_finale");
    public static final RegistryObject<SoundEvent> OMNIFORGE_IMPACT_ARCANE = register("omniforge_impact_arcane");
    public static final RegistryObject<SoundEvent> OMNIFORGE_IMPACT_CATACLYSM = register("omniforge_impact_cataclysm");
    public static final RegistryObject<SoundEvent> OMNIFORGE_RESONANCE_CLAIM = register("omniforge_resonance_claim");
    public static final RegistryObject<SoundEvent> OMNIFORGE_SIGIL_INVOKE = register("omniforge_sigil_invoke");
    public static final RegistryObject<SoundEvent> OMNIFORGE_BGM_ACT1 = register("omniforge_bgm_act1");
    public static final RegistryObject<SoundEvent> OMNIFORGE_BGM_ACT2 = register("omniforge_bgm_act2");
    public static final RegistryObject<SoundEvent> OMNIFORGE_BGM_ACT3 = register("omniforge_bgm_act3");
    public static final RegistryObject<SoundEvent> OMNIFORGE_BGM_ACT4 = register("omniforge_bgm_act4");
    public static final RegistryObject<SoundEvent> OMNIFORGE_BGM_BANISH = register("omniforge_bgm_banish");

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
