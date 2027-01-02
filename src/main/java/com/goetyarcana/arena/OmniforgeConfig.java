package com.goetyarcana.arena;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

public final class OmniforgeConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.BooleanValue HIDE_EMPOWERED_RELICS = BUILDER
            .comment("在创造栏和 JEI 中隐藏六件增效万法圣物。修改后重启客户端生效。")
            .define("hideEmpoweredRelics", true);

    public static final ForgeConfigSpec.DoubleValue VERDICT_FORCED_RATIO = BUILDER
            .defineInRange("verdictForcedRatio", 0.01, 0.0, 1.0);
    public static final ForgeConfigSpec.IntValue VERDICT_FORCED_INTERVAL = BUILDER
            .defineInRange("verdictForcedInterval", 10, 1, 1200);
    public static final ForgeConfigSpec.DoubleValue VERDICT_CHANCE = BUILDER
            .defineInRange("verdictChance", 0.15, 0.0, 1.0);
    public static final ForgeConfigSpec.IntValue VERDICT_INTERVAL = BUILDER
            .defineInRange("verdictInterval", 20, 1, 1200);
    public static final ForgeConfigSpec.DoubleValue VERDICT_HEAVY_CHANCE = BUILDER
            .defineInRange("verdictHeavyChance", 1.0, 0.0, 1.0);
    public static final ForgeConfigSpec.IntValue VERDICT_LIMIT = BUILDER
            .defineInRange("verdictLimit", 11, 1, 11);
    public static final ForgeConfigSpec.IntValue VERDICT_DELAY = BUILDER
            .defineInRange("verdictExecutionTicks", 15, 1, 1200);
    public static final ForgeConfigSpec.IntValue VERDICT_COLUMN = BUILDER
            .defineInRange("verdictColumnCleanse", 1, 0, 11);
    public static final ForgeConfigSpec.IntValue VERDICT_DODGE = BUILDER
            .defineInRange("verdictDodgeCleanse", 1, 0, 11);
    public static final ForgeConfigSpec.IntValue VERDICT_PHASE = BUILDER
            .defineInRange("verdictPhaseCleanse", 2, 0, 11);

    public static final ForgeConfigSpec.DoubleValue CORONATION_COST_SCALE = BUILDER
            .defineInRange("coronationCostScale", 0.34, 0.01, 1.0);
    public static final ForgeConfigSpec.DoubleValue CORONATION_CAST_TIME_SCALE = BUILDER
            .defineInRange("coronationCastTimeScale", 0.34, 0.01, 1.0);
    public static final ForgeConfigSpec.DoubleValue CORONATION_RETALIATE_RATIO = BUILDER
            .defineInRange("coronationRetaliateRatio", 0.02, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue CORONATION_BANISH_CHANCE = BUILDER
            .defineInRange("coronationBanishChance", 0.15, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue CORONATION_INTERCEPT_RADIUS = BUILDER
            .defineInRange("coronationInterceptRadius", 6.0, 1.0, 32.0);
    public static final ForgeConfigSpec.IntValue CORONATION_PHANTOM_INTERVAL_TICKS = BUILDER
            .defineInRange("coronationPhantomIntervalTicks", 50, 1, 2400);
    public static final ForgeConfigSpec.IntValue CORONATION_HURT_IFRAME_TICKS = BUILDER
            .comment("万律加冕法袍受击后强行进入绝对无敌帧 tick 数（20 = 1.0 秒，0 关闭）")
            .defineInRange("coronationHurtIframeTicks", 20, 0, 200);
    public static final ForgeConfigSpec.DoubleValue EDICT_CAP_BYPASS_RATIO = BUILDER
            .comment("普通敕令聚晶补回实际掉血与原伤之间差额的比例")
            .defineInRange("edictCapBypassRatio", 0.5, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue FINAL_EDICT_CAP_BYPASS_RATIO = BUILDER
            .comment("增效敕令聚晶补回实际掉血与原伤之间差额的比例")
            .defineInRange("finalEdictCapBypassRatio", 1.0, 0.0, 1.0);
    public static final ForgeConfigSpec.IntValue FINAL_EDICT_CHANNEL_TICKS = BUILDER
            .defineInRange("finalEdictChannelTicks", 120, 40, 1200);
    public static final ForgeConfigSpec.IntValue FINAL_EDICT_WAVE_INTERVAL_TICKS = BUILDER
            .defineInRange("finalEdictWaveIntervalTicks", 6, 1, 120);
    public static final ForgeConfigSpec.DoubleValue FINAL_EDICT_ERASE_CHANCE = BUILDER
            .defineInRange("finalEdictEraseChance", 0.80, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue FINAL_EDICT_ERASE_RANGE = BUILDER
            .defineInRange("finalEdictEraseRange", 24.0, 1.0, 64.0);
    public static final ForgeConfigSpec.BooleanValue VIZIER = BUILDER.define("enableVizierCameo", true);
    public static final ForgeConfigSpec.BooleanValue APOSTLE = BUILDER.define("enableApostleCameo", true);
    public static final ForgeConfigSpec.BooleanValue REVIVE = BUILDER.comment("Allow lethal damage saves and totems during sub-25% erasure.")
            .define("allowErasureRevival", false);

    public static final ForgeConfigSpec.DoubleValue EMPOWERED_MAX_HEALTH = BUILDER.comment("固定 3000 血（不受灵魂能量压血影响）")
            .defineInRange("empoweredMaxHealth", 3000.0, 1.0, 1000000.0);
    public static final ForgeConfigSpec.IntValue EMPOWERED_SOUL_COST = BUILDER.comment("手持绯红星律印开启增效模式的灵魂消耗（物品不消耗，创造免扣）")
            .defineInRange("empoweredSoulCost", 5000, 0, 10000000);
    public static final ForgeConfigSpec.BooleanValue EMPOWERED_REQUIRE_FIRST_CLEAR = BUILDER.comment("是否要求首杀普通万法后才可使用绯红星律印")
            .define("empoweredRequireFirstClear", true);
    public static final ForgeConfigSpec.BooleanValue EMPOWERED_CHECKPOINTS = BUILDER.comment("默认关闭 P4/P7 检查点（一命贯八律）")
            .define("empoweredCheckpoints", false);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_WINDUP_SCALE = BUILDER.comment("常规招前摇倍率（重招下限 0.85）")
            .defineInRange("empoweredWindupScale", 0.78, 0.1, 1.0);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_FINAL_PHASE_RESISTANCE = BUILDER.comment("P8 常驻 50% 全类型抗性（与 adaptiveDr 乘算！）")
            .defineInRange("empoweredFinalPhaseResistance", 0.50, 0.0, 0.95);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_ZOMBIE_LEADER_CHANCE = BUILDER.comment("15% 概率套用原版领头僵尸（增援）模板")
            .defineInRange("empoweredZombieLeaderChance", 0.15, 0.0, 1.0);
    public static final ForgeConfigSpec.IntValue EMPOWERED_ZOMBIE_LEADER_CAP = BUILDER.comment("同时最多存在 2 只僵尸队长")
            .defineInRange("empoweredZombieLeaderCap", 2, 0, 64);
    public static final ForgeConfigSpec.IntValue UNDEAD_TOTAL_CAP = BUILDER.comment("全场亡灵总上限（含增援，防卡服）")
            .defineInRange("undeadTotalCap", 12, 1, 64);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_VIZIER_CHANCE = BUILDER.comment("灾厄宰相 goety:vizier 概率（普通 8% -> 增效 35%）")
            .defineInRange("empoweredVizierChance", 0.35, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_LEADER_HEALTH = BUILDER.comment("非宰相队长血量（普通维持原状，增效提至 100 HP）")
            .defineInRange("empoweredLeaderHealth", 100.0, 1.0, 1024.0);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_RIMECASTER_CHANCE = BUILDER.comment("凛冬霜巫概率（独立判定）")
            .defineInRange("empoweredRimecasterChance", 0.20, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_APOSTLE_CHANCE = BUILDER.comment("全头衔下界使徒概率（按用户拍板由 15% 降至 10%，双王同屏率 2%）")
            .defineInRange("empoweredApostleChance", 0.10, 0.0, 1.0);
    public static final ForgeConfigSpec.BooleanValue APOSTLE_HELLFIRE_CONVERSION = BUILDER.comment("使徒存在时，斗场内所有火焰伤害转为 Goety 狱火伤害")
            .define("apostleHellfireConversion", true);
    public static final ForgeConfigSpec.DoubleValue RIMECASTER_FROST_DAMAGE_MULT = BUILDER.comment("霜巫存在时，斗场内所有冰系伤害倍率（可配置）")
            .defineInRange("rimecasterFrostDamageMult", 1.35, 1.0, 10.0);

    public static final ForgeConfigSpec.IntValue EMPOWERED_VIZIER_PHASE_CAP = BUILDER
            .comment("增效模式单阶段最多召唤灾厄宰相次数（0 禁用）")
            .defineInRange("empoweredVizierPhaseCap", 1, 0, 10);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_VIZIER_HEALTH = BUILDER
            .comment("客串灾厄宰相最大血量")
            .defineInRange("empoweredVizierHealth", 150.0, 20.0, 1024.0);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_RIMECASTER_HEALTH = BUILDER
            .comment("客串凛冬霜巫最大血量")
            .defineInRange("empoweredRimecasterHealth", 120.0, 20.0, 1024.0);
    public static final ForgeConfigSpec.DoubleValue EMPOWERED_APOSTLE_HEALTH = BUILDER
            .comment("客串全头衔下界使徒最大血量")
            .defineInRange("empoweredApostleHealth", 160.0, 20.0, 1024.0);

    public static final ForgeConfigSpec.DoubleValue USURPER_DAMAGE_REDUCTION = BUILDER
            .comment("僭神之印常驻全类型减伤比例（0.99 = 99%）")
            .defineInRange("usurperDamageReduction", 0.99, 0.0, 0.999);
    public static final ForgeConfigSpec.DoubleValue USURPER_BANISH_CHANCE = BUILDER
            .comment("僭神之印对普通敌人概率驱逐（保留正常死亡掉落，对万法无效）")
            .defineInRange("usurperBanishChance", 0.10, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue USURPER_BANISH_BOSS_CHANCE = BUILDER
            .comment("僭神之印对非万法 Boss 概率驱逐（保留正常死亡掉落）")
            .defineInRange("usurperBanishBossChance", 0.08, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue USURPER_DEBUFF_REFLECT_RATIO = BUILDER
            .comment("僭神之印免疫 Debuff 时反噬施加者的最大生命比例")
            .defineInRange("usurperDebuffReflectRatio", 0.03, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue USURPER_DEBUFF_REFLECT_CAP = BUILDER
            .comment("僭神之印反噬伤害单次硬上限（<= 0 表示无上限）")
            .defineInRange("usurperDebuffReflectCap", 0.0, 0.0, 100000.0);
    public static final ForgeConfigSpec.DoubleValue USURPER_MAX_HIT_RATIO = BUILDER
            .comment("僭神之印单次最大承伤占最大生命比例（0.05 = 5%）")
            .defineInRange("usurperMaxHitRatio", 0.05, 0.001, 1.0);
    public static final ForgeConfigSpec.DoubleValue USURPER_SILENCE_RADIUS = BUILDER
            .comment("僭神之印禁魔领域半径（对增效万法无效）")
            .defineInRange("usurperSilenceRadius", 6.0, 1.0, 32.0);
    public static final ForgeConfigSpec.DoubleValue USURPER_TIME_SLOW_RADIUS = BUILDER
            .comment("僭神之印真时间缓慢半径（对增效万法无效）")
            .defineInRange("usurperTimeSlowRadius", 16.0, 2.0, 64.0);
    public static final ForgeConfigSpec.IntValue USURPER_TIME_SLOW_DURATION_TICKS = BUILDER
            .comment("僭神之印时间缓慢持续 tick（300 = 15 秒）")
            .defineInRange("usurperTimeSlowDurationTicks", 300, 20, 2400);
    public static final ForgeConfigSpec.IntValue USURPER_TIME_SLOW_COOLDOWN_TICKS = BUILDER
            .comment("僭神之印时间缓慢冷却 tick（600 = 30 秒）")
            .defineInRange("usurperTimeSlowCooldownTicks", 600, 20, 12000);
    public static final ForgeConfigSpec.BooleanValue USURPER_RESIST_KILL_COMMAND = BUILDER
            .comment("僭神之印是否抵御 /kill 指令杀与高阶抹杀（不拦截主动摘印罚死）")
            .define("usurperResistKillCommand", true);
    public static final ForgeConfigSpec.BooleanValue USURPER_ETERNAL_SATURATION = BUILDER
            .comment("僭神之印是否常驻满饱食度与满饱和度（底层直写 FoodData，防清 Buff）")
            .define("usurperEternalSaturation", true);
    public static final ForgeConfigSpec.IntValue USURPER_REGEN_INTERVAL_TICKS = BUILDER
            .comment("僭神之印自愈触发间隔 tick（20 = 1 秒，<= 0 关闭）")
            .defineInRange("usurperRegenIntervalTicks", 20, 0, 1200);
    public static final ForgeConfigSpec.DoubleValue USURPER_REGEN_FLAT = BUILDER
            .comment("僭神之印每次自愈保底回复生命值（2.0 = 1 颗心）")
            .defineInRange("usurperRegenFlat", 2.0, 0.0, 10000.0);
    public static final ForgeConfigSpec.DoubleValue USURPER_REGEN_RATIO = BUILDER
            .comment("僭神之印每次自愈按最大生命比例回复（0.05 = 5%，与保底取高者）")
            .defineInRange("usurperRegenRatio", 0.05, 0.0, 1.0);
    public static final ForgeConfigSpec.BooleanValue USURPER_IGNORE_TARGET_IFRAMES = BUILDER
            .comment("僭神之印攻击时是否无视目标无敌帧")
            .define("usurperIgnoreTargetIframes", true);
    public static final ForgeConfigSpec.BooleanValue USURPER_IGNORE_DAMAGE_CAP = BUILDER
            .comment("僭神之印攻击时是否无视目标限伤（事件层抬回 + 实扣差额补血）")
            .define("usurperIgnoreDamageCap", true);
    public static final ForgeConfigSpec.BooleanValue USURPER_BYPASS_OMNIFORGE_CAP = BUILDER
            .comment("僭神之印破限破帧是否作用于万法织骸本体（开启后仍保留阶段下限 floor 防卡转场）")
            .define("usurperBypassOmniforgeCap", false);

    public static final ForgeConfigSpec.DoubleValue CHARM_DAMAGE_REDUCTION = BUILDER
            .comment("织骸共鸣印常驻减伤比例")
            .defineInRange("charmDamageReduction", 0.50, 0.0, 0.99);
    public static final ForgeConfigSpec.DoubleValue CHARM_MAX_HIT_RATIO = BUILDER
            .comment("织骸共鸣印单次最大承伤占最大生命比例（无冷却）")
            .defineInRange("charmMaxHitRatio", 0.35, 0.01, 1.0);
    public static final ForgeConfigSpec.DoubleValue CHARM_HALVE_CHANCE = BUILDER
            .comment("律法折半触发概率（对万法织骸无效）")
            .defineInRange("charmHalveChance", 0.06, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue CHARM_ENV_CAST_TIME_SCALE = BUILDER
            .comment("环境共鸣吟唱和蓄力耗时倍率")
            .defineInRange("charmEnvCastTimeScale", 0.70, 0.1, 1.0);
    public static final ForgeConfigSpec.DoubleValue CHARM_ENV_DAMAGE_BONUS = BUILDER
            .comment("环境共鸣法术伤害加成")
            .defineInRange("charmEnvDamageBonus", 0.10, 0.0, 5.0);

    public static final ForgeConfigSpec.IntValue ROBE_BOSS_LETHAL_COOLDOWN_TICKS = BUILDER
            .comment("织律长袍抵挡 Boss 致命攻击的冷却 tick 数，0 表示无限次")
            .defineInRange("robeBossLethalCooldownTicks", 0, 0, Integer.MAX_VALUE);

    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, BUILDER.build(), "goetyarcana-omniforge.toml");
    }
}
