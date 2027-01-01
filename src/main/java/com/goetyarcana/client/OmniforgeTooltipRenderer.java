package com.goetyarcana.client;

import com.goetyarcana.GoetyArcanaMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector2ic;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * V5.4 万法圣物禁书风 Tooltip 原生渲染器（纯 Forge 1.20.1，零 Mixin，零第三方库）。
 * <p>
 * 仅接管 9 件万法系列物品的悬停提示框，100% 保留附魔、Curios 槽位、Goety 属性及其他模组追加行；
 * 遵循定稿 4 项微调：正体无斜体诗句、Shift 组间 3px、集齐保留 [Shift] 提示、英文不丢技能项。
 * 内置 FULL → COMPACT → AUTO-SCALE 三层防溢出自适应，适配 GUI Scale 2 / 3 / 4。
 * </p>
 */
@Mod.EventBusSubscriber(modid = GoetyArcanaMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class OmniforgeTooltipRenderer {

    private static final String TEX_ROOT = "textures/gui/omniforge_tooltip/";
    private static final ResourceLocation FRAME_NORMAL = loc(TEX_ROOT + "frame_normal.png");
    private static final ResourceLocation FRAME_EMPOWERED = loc(TEX_ROOT + "frame_empowered.png");
    private static final ResourceLocation FRAME_COMPLETE = loc(TEX_ROOT + "frame_complete.png");
    private static final ResourceLocation FRAME_UNLEASHED = loc(TEX_ROOT + "frame_unleashed.png");
    private static final ResourceLocation ORNAMENTS = loc(TEX_ROOT + "ornaments.png");
    private static final ResourceLocation DIVIDERS = loc(TEX_ROOT + "dividers.png");
    private static final ResourceLocation HALO_RINGS = loc(TEX_ROOT + "tooltip_halo_rings.png");
    private static final ResourceLocation SKILL_ICONS = loc(TEX_ROOT + "skill_icons.png");
    private static final ResourceLocation RELIC_SLOTS = loc(TEX_ROOT + "relic_slots.png");

    private static final int TIER_NORMAL = 0;
    private static final int TIER_EMPOWERED = 1;
    private static final int TIER_COMPLETE = 2;
    private static final int TIER_UNLEASHED = 3;

    // 12 列能力图标索引（与 skill_icons.png 严格一致）
    private static final int ICO_AEGIS = 0;
    private static final int ICO_YIELD = 1;
    private static final int ICO_BANISH = 2;
    private static final int ICO_BACKLASH = 3;
    private static final int ICO_SILENCE = 4;
    private static final int ICO_TIME = 5;
    private static final int ICO_REGEN = 6;
    private static final int ICO_PRICE = 7;
    private static final int ICO_COSMOS = 8;
    private static final int ICO_RETAINER = 9;
    private static final int ICO_RITE = 10;
    private static final int ICO_TROPHY = 11;

    // 状态行索引（与 skill_icons.png 严格一致）
    private static final int ST_LIT = 0;
    private static final int ST_COOLDOWN = 1;
    private static final int ST_INACTIVE = 2;
    private static final int ST_DANGER = 3;

    // 调色板（ARGB）
    private static final int COL_GOLD_HI = 0xFFF8E094;
    private static final int COL_GOLD_MAIN = 0xFFE8C066;
    private static final int COL_SUBTITLE = 0xFF9C84A8;
    private static final int COL_BADGE_NORMAL = 0xFFB8DAF8;
    private static final int COL_BADGE_EMP = 0xFFD8A276;
    private static final int COL_BADGE_UNL = 0xFFFF8898;
    private static final int COL_LORE = 0xFFB6A6CF;
    private static final int COL_DESC = 0xFFC4BCD6;
    private static final int COL_DESC_DANGER = 0xFFE88898;
    private static final int COL_HINT = 0xFFC2B6D4;
    private static final int COL_VALUE_GOLD = 0xFFF4D684;
    private static final int COL_VALUE_CYAN = 0xFF8EE0F8;
    private static final int COL_VALUE_CRIM = 0xFFFF7A90;
    private static final int COL_CD_BLUE = 0xFF80B6EA;
    private static final int COL_CRIM_BRIGHT = 0xFFFF6682;
    private static final int COL_CURSE_LO = 0xFFF2687C;
    private static final int COL_CURSE_HI = 0xFFFF889A;
    private static final int COL_EXTRA = 0xFF9CA4C0;
    private static final int COL_NORMAL_TITLE = 0xFFCEE2FF;

    // 富文本高亮与不可拆分数值/短语匹配规则
    private static final Pattern PAT_CRIMSON = Pattern.compile(
            "对增效万法无效|对万法织骸无效|对万法无效|万法免疫驱逐|立即死亡|无法复活|Boss\\s*除外"
                    + "|no effect on the Empowered Omniforge|no effect on the Omniforge Revenant"
                    + "|except the Revenant|kills you instantly|cannot be resurrected",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PAT_CYAN = Pattern.compile(
            "无视目标限伤与无敌帧|饱食与饱和常驻满额|自动回传安全位置|免疫一切负面效果|全部环境伤害"
                    + "|全派系破律伤|禁用敌人技能|真时间缓慢|保留战利品|保留正面|自由飞行|禁飞结界"
                    + "|拦截敌方投射物|高阶抹杀|指令杀|无上限|全程无敌|十一派系|律法抹除|绝对无敌帧"
                    + "|resists /kill|high-tier erasure|environmental damage|void returns?"
                    + "|omni-school law-breaking damage|ignoring target damage caps and invulnerability frames"
                    + "|free flight|no-fly|no cap|preserve its loot|buffs remain|disables enemy abilities"
                    + "|slow time|permanently full|invulnerable|intercept hostile projectiles|all eleven schools",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PAT_GOLD_ATOMIC = Pattern.compile(
            "\\d+(?:\\.\\d+)?%\\s*[（(][^）)]{1,14}[）)]"
                    + "|[（(](?:无上限|保留正面|Boss\\s*除外|单次上限\\s*\\d+(?:\\.\\d+)?|保底\\s*\\d+(?:\\.\\d+)?\\s*点|at least\\s*\\d+(?:\\.\\d+)?\\s*HP)[）)]"
                    + "|\\[[A-Za-z0-9_+]+\\]"
                    + "|\\d+(?:\\.\\d+)?\\s*[~～-]\\s*\\d+(?:\\.\\d+)?\\s*(?:秒|格|s|b|blocks?|seconds?)?"
                    + "|\\d+(?:\\.\\d+)?%?"
                    + "(?:\\s*(?:秒|格|点|HP|s|b|blocks?|seconds?))?",
            Pattern.CASE_INSENSITIVE
    );
    private static final String NO_LINE_START = "，。；：、）】》」』!?！？,.);:]";
    private static final String NO_LINE_END = "（【《「『([";

    private static final class StyledToken {
        final String text;
        final int color;
        final boolean atomic;

        StyledToken(String text, int color, boolean atomic) {
            this.text = text;
            this.color = color;
            this.atomic = atomic;
        }
    }

    private static final class RightBadgeInfo {
        final String text;
        final int color;

        RightBadgeInfo(String text, int color) {
            this.text = text;
            this.color = color;
        }
    }

    private static final String[] COMPLETE_REPLY_ZH = {
            "「十一道律法，已尽数俯首。」",
            "「而你，成为了第十二道。」"
    };
    private static final String[] COMPLETE_REPLY_EN = {
            "All eleven laws have bowed.",
            "And you became the twelfth."
    };

    private static final int BOX_SLICE = 12;
    private static final int BOX_TEX_SZ = 64;

    private static final Set<String> OMNIFORGE_IDS = Set.of(
            "goetyarcana:omniforge_rite_sigil",
            "goetyarcana:empowered_omniforge_sigil",
            "goetyarcana:omniforge_resonance_charm",
            "goetyarcana:omniforge_robe",
            "goetyarcana:omniforge_edict_focus",
            "goetyarcana:usurper_seal",
            "goetyarcana:coronation_robe",
            "goetyarcana:final_edict_focus",
            "goetyarcana:star_abyss_trophy",
            "goetyarcana:unwoven_staff",
            "goetyarcana:omniforge_staff",
            "goetyarcana:usurper_staff"
    );

    private static final Set<String> ULTIMATE_IDS = Set.of(
            "goetyarcana:usurper_seal",
            "goetyarcana:coronation_robe",
            "goetyarcana:final_edict_focus"
    );

    private static final Map<String, String> EN_SUBTITLES = Map.ofEntries(
            Map.entry("goetyarcana:omniforge_rite_sigil", "RITE SIGIL"),
            Map.entry("goetyarcana:empowered_omniforge_sigil", "EMPOWERED SIGIL"),
            Map.entry("goetyarcana:omniforge_resonance_charm", "RESONANCE CHARM"),
            Map.entry("goetyarcana:omniforge_robe", "WOVEN ROBE"),
            Map.entry("goetyarcana:omniforge_edict_focus", "EDICT FOCUS"),
            Map.entry("goetyarcana:usurper_seal", "USURPER'S SEAL"),
            Map.entry("goetyarcana:coronation_robe", "VESTMENTS OF CORONATION"),
            Map.entry("goetyarcana:final_edict_focus", "FOCUS OF THE FINAL EDICT"),
            Map.entry("goetyarcana:star_abyss_trophy", "WITNESS OF THE STARRY ABYSS"),
            Map.entry("goetyarcana:unwoven_staff", "UNWOVEN STAFF"),
            Map.entry("goetyarcana:omniforge_staff", "OMNIFORGE STAFF · UNITY"),
            Map.entry("goetyarcana:usurper_staff", "OMNIFORGE STAFF · USURPER")
    );

    private static final String[] RELIC_KEYS = {
            "goetyarcana:usurper_seal",
            "goetyarcana:coronation_robe",
            "goetyarcana:final_edict_focus"
    };

    // 悬停缓存（仅在客户端主线程读写）
    private static ItemStack cachedStack = ItemStack.EMPTY;
    private static boolean cachedShift = false;
    private static ParsedTooltip cachedParsed = null;

    // 三圣物持有状态缓存（每 10 tick 刷新一次，杜绝每帧扫描背包/Curios）
    private static long lastRelicScanTick = Long.MIN_VALUE;
    private static final boolean[] relicOwned = new boolean[3];

    // 软反射 Curios 句柄（零硬编译依赖）
    private static boolean curiosInit = false;
    private static Method curiosGetInv = null;

    private OmniforgeTooltipRenderer() {
    }

    private static ResourceLocation loc(String path) {
        return new ResourceLocation(GoetyArcanaMod.MOD_ID, path);
    }

    private static String itemId(ItemStack stack) {
        if (stack.isEmpty()) return "";
        ResourceLocation rl = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return rl == null ? "" : rl.toString();
    }

    private static String transKey(Component c) {
        return c.getContents() instanceof TranslatableContents tc ? tc.getKey() : "";
    }

    private static boolean isEnglishUi() {
        Minecraft mc = Minecraft.getInstance();
        String code = mc.getLanguageManager() == null ? "en_us" : mc.getLanguageManager().getSelected();
        return code != null && code.toLowerCase(Locale.ROOT).startsWith("en_");
    }

    private static boolean isAsciiText(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 127) return false;
        }
        return true;
    }

    private static void refreshRelicOwnership(Player player) {
        if (player == null || player.level() == null) return;
        long now = player.level().getGameTime();
        if (lastRelicScanTick != Long.MIN_VALUE && Math.abs(now - lastRelicScanTick) < 10L) return;
        lastRelicScanTick = now;
        relicOwned[0] = false;
        relicOwned[1] = false;
        relicOwned[2] = false;
        for (ItemStack s : player.getInventory().items) scanStackForRelics(s, 0);
        for (ItemStack s : player.getInventory().armor) scanStackForRelics(s, 0);
        for (ItemStack s : player.getInventory().offhand) scanStackForRelics(s, 0);
        scanCuriosForRelics(player);
    }

    private static void scanStackForRelics(ItemStack stack, int depth) {
        if (stack.isEmpty() || depth > 4) return;
        String id = itemId(stack);
        for (int i = 0; i < RELIC_KEYS.length; i++) {
            if (RELIC_KEYS[i].equals(id)) relicOwned[i] = true;
        }
        if (relicOwned[0] && relicOwned[1] && relicOwned[2]) return;
        if (stack.hasTag()) scanTagForRelics(stack.getTag(), depth);
        stack.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().ifPresent(inv -> {
            for (int i = 0; i < inv.getSlots(); i++) {
                scanStackForRelics(inv.getStackInSlot(i), depth + 1);
            }
        });
    }

    private static void scanTagForRelics(Tag tag, int depth) {
        if (depth > 4) return;
        if (tag instanceof CompoundTag ct) {
            if (ct.contains("id", Tag.TAG_STRING)) {
                String id = ct.getString("id");
                for (int i = 0; i < RELIC_KEYS.length; i++) {
                    if (RELIC_KEYS[i].equals(id)) relicOwned[i] = true;
                }
            }
            for (String k : ct.getAllKeys()) {
                scanTagForRelics(ct.get(k), depth + 1);
            }
        } else if (tag instanceof ListTag lt) {
            for (Tag entry : lt) scanTagForRelics(entry, depth + 1);
        }
    }

    private static void scanCuriosForRelics(Player player) {
        if (!ModList.get().isLoaded("curios")) return;
        if (!curiosInit) {
            curiosInit = true;
            try {
                Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
                curiosGetInv = api.getMethod("getCuriosInventory", net.minecraft.world.entity.LivingEntity.class);
            } catch (ReflectiveOperationException ignored) {
                curiosGetInv = null;
            }
        }
        if (curiosGetInv == null) return;
        try {
            Object opt = curiosGetInv.invoke(null, player);
            if (!(opt instanceof net.minecraftforge.common.util.LazyOptional<?> lazy)) return;
            lazy.resolve().ifPresent(handlerObj -> {
                try {
                    Method getCurios = handlerObj.getClass().getMethod("getCurios");
                    Object mapObj = getCurios.invoke(handlerObj);
                    if (!(mapObj instanceof Map<?, ?> map)) return;
                    for (Object val : map.values()) {
                        Method getStacks = val.getClass().getMethod("getStacks");
                        Object stacksObj = getStacks.invoke(val);
                        if (stacksObj instanceof net.minecraftforge.items.IItemHandler ih) {
                            for (int i = 0; i < ih.getSlots(); i++) {
                                scanStackForRelics(ih.getStackInSlot(i), 0);
                            }
                        }
                    }
                } catch (ReflectiveOperationException ignored) {
                }
            });
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static boolean allRelicsOwned() {
        return relicOwned[0] && relicOwned[1] && relicOwned[2];
    }

    private static int resolveTier(String id, ItemStack stack) {
        if ("goetyarcana:star_abyss_trophy".equals(id)) {
            CompoundTag be = BlockItem.getBlockEntityData(stack);
            int mode = (be != null && be.contains("TrophyMode")) ? Mth.clamp(be.getInt("TrophyMode"), 0, 2) : 0;
            return mode == 2 ? TIER_UNLEASHED : (mode == 1 ? TIER_EMPOWERED : TIER_NORMAL);
        }
        if (ULTIMATE_IDS.contains(id)) {
            return allRelicsOwned() ? TIER_COMPLETE : TIER_EMPOWERED;
        }
        if ("goetyarcana:usurper_staff".equals(id)) {
            return allRelicsOwned() ? TIER_COMPLETE : TIER_EMPOWERED;
        }
        if ("goetyarcana:empowered_omniforge_sigil".equals(id)) {
            return TIER_EMPOWERED;
        }
        return TIER_NORMAL;
    }

    private static int resolveSkillIcon(String id, String key) {
        if (key.endsWith("usurper.skill1")) return ICO_AEGIS;
        if (key.endsWith("usurper.skill2")) return ICO_YIELD;
        if (key.endsWith("usurper.skill3")) return ICO_BANISH;
        if (key.endsWith("usurper.skill4")) return ICO_BACKLASH;
        if (key.endsWith("usurper.skill5")) return ICO_SILENCE;
        if (key.endsWith("usurper.skill6")) return ICO_TIME;
        if (key.endsWith("usurper.skill8")) return ICO_REGEN;
        if (key.endsWith("usurper.skill7")) return ICO_PRICE;
        if (key.endsWith("coronation.skill1")) return ICO_COSMOS;
        if (key.endsWith("coronation.skill2")) return ICO_AEGIS;
        if (key.endsWith("coronation.skill3")) return ICO_SILENCE;
        if (key.endsWith("coronation.skill4")) return ICO_BANISH;
        if (key.endsWith("coronation.skill5")) return ICO_RETAINER;
        if (key.endsWith("coronation.skill6")) return ICO_PRICE;
        if (key.endsWith("final_edict.skill1") || key.endsWith("edict.all_types") || key.endsWith("edict.skill1")) return ICO_COSMOS;
        if (key.endsWith("final_edict.skill2") || key.endsWith("edict.skill2")) return ICO_TIME;
        if (key.endsWith("final_edict.skill3") || key.endsWith("edict.skill3")) return ICO_YIELD;
        if (key.endsWith("final_edict.skill4")) return ICO_BANISH;
        if (key.endsWith("charm.skill1")) return ICO_AEGIS;
        if (key.endsWith("charm.skill2")) return ICO_BACKLASH;
        if (key.endsWith("charm.skill3")) return ICO_BANISH;
        if (key.endsWith("charm.skill4")) return ICO_COSMOS;
        if (key.endsWith("charm.skill5")) return ICO_RITE;
        if (key.endsWith("robe.skill1")) return ICO_COSMOS;
        if (key.endsWith("robe.skill2")) return ICO_RETAINER;
        if (key.endsWith("robe.skill3")) return ICO_AEGIS;
        if (key.contains("rite_sigil") || key.contains("empowered_omniforge_sigil")) return ICO_RITE;
        if (key.contains("unwoven_staff") || key.contains("omniforge_staff") || key.contains("usurper_staff")) return ICO_COSMOS;
        if ("goetyarcana:star_abyss_trophy".equals(id)) return ICO_TROPHY;
        return ICO_COSMOS;
    }

    private static final class SkillEntry {
        final int iconIdx;
        final String key;
        final String name;
        final String body;
        final boolean danger;
        int state;
        String rightBadge;
        int rightBadgeColor;

        SkillEntry(int iconIdx, String key, String name, String body, boolean danger) {
            this.iconIdx = iconIdx;
            this.key = key;
            this.name = name;
            this.body = body;
            this.danger = danger;
            this.state = danger ? ST_DANGER : ST_LIT;
            this.rightBadge = "";
            this.rightBadgeColor = danger ? COL_VALUE_CRIM : COL_VALUE_GOLD;
        }
    }

    private static final class WarningEntry {
        final Component text;
        final boolean fatal; // true=暗红致命底栏, false=古金无害底栏

        WarningEntry(Component text, boolean fatal) {
            this.text = text;
            this.fatal = fatal;
        }
    }

    private static final class ParsedTooltip {
        final String id;
        Component title = Component.empty();
        final List<Component> trophyMeta = new ArrayList<>();
        final List<Component> loreLines = new ArrayList<>();
        final List<SkillEntry> skills = new ArrayList<>();
        final List<WarningEntry> warnings = new ArrayList<>();
        Component shiftHint = null;
        final List<Component> extraLines = new ArrayList<>();

        ParsedTooltip(String id) {
            this.id = id;
        }
    }

    private static SkillEntry splitSkill(String id, String key, Component line) {
        String raw = line.getString();
        String name = "";
        String body = raw;
        int idxColon = raw.indexOf('：');
        int idxMid = raw.indexOf(" · ");
        int idxEn = raw.indexOf(": ");
        if (idxColon > 0 && idxColon <= 14) {
            name = raw.substring(0, idxColon).trim();
            body = raw.substring(idxColon + 1).trim();
        } else if (idxMid > 0 && idxMid <= 20) {
            name = raw.substring(0, idxMid).trim();
            body = raw.substring(idxMid + 3).trim();
        } else if (idxEn > 0 && idxEn <= 26) {
            name = raw.substring(0, idxEn).trim();
            body = raw.substring(idxEn + 2).trim();
        } else {
            name = raw;
            body = "";
        }
        boolean danger = key.endsWith("usurper.skill7");
        return new SkillEntry(resolveSkillIcon(id, key), key, name, body, danger);
    }

    private static String extractFirst(Pattern pat, String src) {
        Matcher m = pat.matcher(src);
        return m.find() ? m.group(0).trim() : "";
    }

    private static RightBadgeInfo extractRightBadge(SkillEntry sk, boolean enUi) {
        String key = sk.key;
        String body = sk.body;
        if (sk.danger || key.endsWith("usurper.skill7")) {
            return new RightBadgeInfo(enUi ? "Unequip = Death" : "摘除即死", COL_VALUE_CRIM);
        }
        if (key.endsWith("usurper.skill1")) {
            Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?%)").matcher(body);
            String dr = m.find() ? m.group(1) : "99%";
            String cap = m.find() ? m.group(1) : "5%";
            return new RightBadgeInfo(enUi ? "-" + dr + " · Cap " + cap : "-" + dr + " · 上限" + cap, COL_VALUE_GOLD);
        }
        if (key.endsWith("usurper.skill2")) {
            return new RightBadgeInfo(enUi ? "Omni · Flight" : "全系破律 · 飞行", COL_VALUE_CYAN);
        }
        if (key.endsWith("usurper.skill3")) {
            Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?%)").matcher(body);
            String n1 = m.find() ? m.group(1) : "10%";
            String n2 = m.find() ? m.group(1) : "8%";
            return new RightBadgeInfo(n1 + " / Boss " + n2, COL_VALUE_GOLD);
        }
        if (key.endsWith("usurper.skill4")) {
            String pct = extractFirst(Pattern.compile("\\d+(?:\\.\\d+)?%"), body);
            if (pct.isEmpty()) pct = "3%";
            boolean noCap = body.contains("无上限") || body.toLowerCase(Locale.ROOT).contains("no cap");
            if (noCap) {
                return new RightBadgeInfo(enUi ? pct + " · No cap" : pct + " 真伤 · 无上限", COL_VALUE_GOLD);
            }
            Matcher mc = Pattern.compile("(?:单次上限|capped at|cap)\\s*(\\d+(?:\\.\\d+)?)", Pattern.CASE_INSENSITIVE).matcher(body);
            String capVal = mc.find() ? mc.group(1) : "";
            return new RightBadgeInfo(capVal.isEmpty()
                    ? (enUi ? pct + " true" : pct + " 真伤")
                    : (enUi ? pct + " · Cap " + capVal : pct + " · 上限" + capVal), COL_VALUE_GOLD);
        }
        if (key.endsWith("usurper.skill5")) {
            String r = extractFirst(Pattern.compile("\\d+(?:\\.\\d+)?"), body);
            if (r.isEmpty()) r = "6";
            return new RightBadgeInfo(enUi ? "Radius " + r + "b" : "半径 " + r + " 格", COL_VALUE_CYAN);
        }
        if (key.endsWith("usurper.skill6")) {
            String kb = extractFirst(Pattern.compile("\\[[A-Za-z0-9_+]+\\]"), body);
            Matcher mn = Pattern.compile("(\\d+(?:\\.\\d+)?)").matcher(body.replace(kb, ""));
            String dur = mn.find() ? mn.group(1) : "15";
            if (mn.find()) {
                // 跳过半径
            }
            String cd = mn.find() ? mn.group(1) : "30";
            String prefix = kb.isEmpty() ? "" : kb + " ";
            return new RightBadgeInfo(prefix + dur + "s · CD " + cd + "s", COL_CD_BLUE);
        }
        if (key.endsWith("usurper.skill8")) {
            return new RightBadgeInfo(enUi ? "Full food · Regen" : "满饱食 · 自愈", COL_VALUE_CYAN);
        }
        if (key.endsWith("coronation.skill1")) {
            Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?%)").matcher(body);
            String c1 = m.find() ? m.group(1) : "66%";
            String c2 = m.find() ? m.group(1) : "66%";
            return new RightBadgeInfo("-" + c1 + " / -" + c2, COL_VALUE_GOLD);
        }
        if (key.endsWith("coronation.skill2")) {
            String s = extractFirst(Pattern.compile("\\d+(?:\\.\\d+)?"), body);
            return new RightBadgeInfo(s.isEmpty() ? (enUi ? "No Lethal" : "免致命") : (enUi ? "No Lethal · " + s + "s" : "免致命 · " + s + "s"), COL_VALUE_CYAN);
        }
        if (key.endsWith("coronation.skill3")) {
            return new RightBadgeInfo(enUi ? "Cast Invuln" : "施法无敌", COL_VALUE_CYAN);
        }
        if (key.endsWith("coronation.skill4")) {
            Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?%)").matcher(body);
            String d1 = m.find() ? m.group(1) : "2%";
            String d2 = m.find() ? m.group(1) : "15%";
            return new RightBadgeInfo(d1 + " / " + d2, COL_VALUE_GOLD);
        }
        if (key.endsWith("coronation.skill5")) {
            return new RightBadgeInfo(enUi ? "Auto Intercept" : "自动拦截", COL_VALUE_CYAN);
        }
        if (key.endsWith("coronation.skill6")) {
            return new RightBadgeInfo(enUi ? "Bound · Safe" : "不可剥离", COL_VALUE_GOLD);
        }
        if (key.endsWith("final_edict.skill1") || key.endsWith("edict.all_types") || key.endsWith("edict.skill1")) {
            return new RightBadgeInfo(enUi ? "11 Schools" : "十一派系", COL_VALUE_CYAN);
        }
        if (key.endsWith("final_edict.skill2")) {
            String s = extractFirst(Pattern.compile("\\d+(?:\\.\\d+)?"), body);
            return new RightBadgeInfo(s.isEmpty() ? "CD 11s" : s + "s · CD 11s", COL_VALUE_GOLD);
        }
        if (key.endsWith("final_edict.skill4")) {
            String p = extractFirst(Pattern.compile("\\d+(?:\\.\\d+)?%"), body);
            return new RightBadgeInfo(p.isEmpty() ? (enUi ? "Erase" : "抹杀") : (enUi ? p + " Erase" : p + " 抹杀"), COL_VALUE_CRIM);
        }
        if (key.endsWith("charm.skill1")) {
            Matcher m = Pattern.compile("(\\d+(?:\\.\\d+)?%)").matcher(body);
            String r1 = m.find() ? m.group(1) : "50%";
            String r2 = m.find() ? m.group(1) : "35%";
            return new RightBadgeInfo("-" + r1 + " · 上限" + r2, COL_VALUE_GOLD);
        }
        if (key.endsWith("charm.skill3")) {
            String p = extractFirst(Pattern.compile("\\d+(?:\\.\\d+)?%"), body);
            return new RightBadgeInfo(p.isEmpty() ? "50% HP" : p + " 折半", COL_VALUE_GOLD);
        }
        return new RightBadgeInfo("", COL_VALUE_GOLD);
    }

    private static List<StyledToken> tokenizeRichBody(String body, boolean danger) {
        List<StyledToken> out = new ArrayList<>();
        if (body == null || body.isEmpty()) return out;
        int baseCol = danger ? COL_DESC_DANGER : COL_DESC;
        int len = body.length();
        int[] cols = new int[len];
        boolean[] atomicMask = new boolean[len];
        for (int i = 0; i < len; i++) cols[i] = baseCol;

        // 先按优先级涂色（金色数值 -> 青色机制 -> 绯红例外/代价）
        Matcher mg = PAT_GOLD_ATOMIC.matcher(body);
        while (mg.find()) {
            String g = mg.group(0);
            if (g.trim().isEmpty()) continue;
            // 纯字母/空格误匹配跳过
            boolean hasDigit = false;
            for (int k = 0; k < g.length(); k++) {
                if (Character.isDigit(g.charAt(k))) { hasDigit = true; break; }
            }
            if (!hasDigit && !g.startsWith("[") && !g.startsWith("（") && !g.startsWith("(")) continue;
            for (int i = mg.start(); i < mg.end(); i++) {
                cols[i] = COL_VALUE_GOLD;
                atomicMask[i] = true;
            }
        }
        Matcher mc = PAT_CYAN.matcher(body);
        while (mc.find()) {
            for (int i = mc.start(); i < mc.end(); i++) cols[i] = COL_VALUE_CYAN;
        }
        Matcher mr = PAT_CRIMSON.matcher(body);
        while (mr.find()) {
            for (int i = mr.start(); i < mr.end(); i++) {
                cols[i] = COL_VALUE_CRIM;
                atomicMask[i] = true;
            }
        }

        // 把连续原子段 / 英文单词 / 标点避头避尾切成 token
        int pos = 0;
        while (pos < len) {
            int start = pos;
            boolean isAtomic = atomicMask[pos];
            int color = cols[pos];
            if (isAtomic) {
                while (pos < len && atomicMask[pos] && cols[pos] == color) pos++;
                // 若紧跟避头标点，合并进该原子团防止标点单独掉到行首
                while (pos < len && NO_LINE_START.indexOf(body.charAt(pos)) >= 0) pos++;
                out.add(new StyledToken(body.substring(start, pos), color, true));
            } else {
                char ch = body.charAt(pos);
                if (ch <= 127 && Character.isLetterOrDigit(ch)) {
                    while (pos < len && !atomicMask[pos] && cols[pos] == color
                            && body.charAt(pos) <= 127 && (Character.isLetterOrDigit(body.charAt(pos)) || body.charAt(pos) == '\'' || body.charAt(pos) == '-')) {
                        pos++;
                    }
                    out.add(new StyledToken(body.substring(start, pos), color, true));
                } else {
                    pos++;
                    // 若当前字符是避尾左括号，黏连下一个字符
                    while (pos < len && NO_LINE_END.indexOf(body.charAt(pos - 1)) >= 0) pos++;
                    // 若紧跟避头标点，黏连在一起
                    while (pos < len && NO_LINE_START.indexOf(body.charAt(pos)) >= 0) pos++;
                    out.add(new StyledToken(body.substring(start, pos), color, false));
                }
            }
        }
        return out;
    }

    private static List<FormattedCharSequence> smartWrapRich(Font font, String body, boolean danger, int maxWidth) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        List<StyledToken> tokens = tokenizeRichBody(body, danger);
        if (tokens.isEmpty()) return lines;

        MutableComponent cur = Component.empty();
        int curW = 0;
        for (StyledToken tk : tokens) {
            int tw = font.width(tk.text);
            if (curW > 0 && curW + tw > maxWidth) {
                lines.add(cur.getVisualOrderText());
                cur = Component.empty();
                curW = 0;
                // 换行后丢弃行首多余空格
                String trimmed = tk.text.replaceAll("^\\s+", "");
                if (trimmed.isEmpty()) continue;
                int trw = font.width(trimmed);
                cur.append(Component.literal(trimmed).withStyle(Style.EMPTY.withColor(tk.color)));
                curW += trw;
            } else {
                cur.append(Component.literal(tk.text).withStyle(Style.EMPTY.withColor(tk.color)));
                curW += tw;
            }
        }
        if (curW > 0) lines.add(cur.getVisualOrderText());
        return lines;
    }

    private static List<FormattedCharSequence> wrapBalancedSentence(Font font, String text, int maxWidth) {
        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty()) return List.of();
        if (font.width(clean) <= maxWidth) {
            return List.of(Component.literal(clean).getVisualOrderText());
        }
        // 优先在最靠近中点的逗号/分号/句号后自然断行（避免把「活着」等词拆成两行）
        int totalW = font.width(clean);
        int bestIdx = -1;
        int bestDiff = Integer.MAX_VALUE;
        for (int i = 1; i < clean.length() - 1; i++) {
            char ch = clean.charAt(i);
            if (ch == '，' || ch == '、' || ch == '；' || ch == '。' || ch == ',') {
                int lw = font.width(clean.substring(0, i + 1));
                int rw = font.width(clean.substring(i + 1).trim());
                if (lw <= maxWidth && rw <= maxWidth) {
                    int diff = Math.abs(lw - totalW / 2);
                    if (diff < bestDiff) {
                        bestDiff = diff;
                        bestIdx = i + 1;
                    }
                }
            }
        }
        if (bestIdx > 0) {
            String left = clean.substring(0, bestIdx).trim();
            String right = clean.substring(bestIdx).trim();
            return List.of(
                    Component.literal(left).getVisualOrderText(),
                    Component.literal(right).getVisualOrderText()
            );
        }
        return font.split(Component.literal(clean), maxWidth);
    }

    private static void updateLiveSkillStates(ParsedTooltip parsed, Player player, boolean enUi) {
        CompoundTag tag = (player != null && player.level() != null) ? player.getPersistentData() : null;
        boolean sealActive = tag != null && tag.getBoolean("goetyarcana.usurper_active");
        boolean crownActive = tag != null && tag.getBoolean("goetyarcana.coronation_active");
        boolean robeActive = tag != null && tag.getBoolean("goetyarcana.robe_active");
        long slowUntil = tag != null ? tag.getLong("goetyarcana.time_slow_until") : 0L;
        long now = (player != null && player.level() != null) ? player.level().getGameTime() : 0L;
        long slowRemainTicks = slowUntil - now;

        for (SkillEntry sk : parsed.skills) {
            RightBadgeInfo rb = extractRightBadge(sk, enUi);
            sk.rightBadge = rb.text;
            sk.rightBadgeColor = rb.color;
            if (sk.danger) {
                sk.state = ST_DANGER;
                continue;
            }
            if (sk.key.endsWith("usurper.skill6")) {
                if (player != null && slowRemainTicks > 0L && slowRemainTicks <= 600L) {
                    int sec = Math.max(1, (int) Math.ceil(slowRemainTicks / 20.0D));
                    sk.state = ST_COOLDOWN;
                    sk.rightBadge = (enUi ? "CD " : "冷却 ") + sec + "s";
                    sk.rightBadgeColor = COL_CD_BLUE;
                } else {
                    sk.state = (player == null || sealActive) ? ST_LIT : ST_INACTIVE;
                }
            } else if (sk.key.startsWith("tooltip.goetyarcana.usurper.")) {
                sk.state = sealActive ? ST_LIT : ST_LIT;
            } else if (sk.key.startsWith("tooltip.goetyarcana.coronation.")) {
                sk.state = crownActive ? ST_LIT : ST_LIT;
            } else if (sk.key.startsWith("tooltip.goetyarcana.robe.")) {
                sk.state = robeActive ? ST_LIT : ST_LIT;
            } else {
                sk.state = ST_LIT;
            }
        }
    }

    private static ParsedTooltip parseTooltip(String id, List<Component> lines) {
        ParsedTooltip pt = new ParsedTooltip(id);
        if (lines.isEmpty()) return pt;
        pt.title = lines.get(0);
        boolean afterTrophyWinner = false;

        for (int i = 1; i < lines.size(); i++) {
            Component c = lines.get(i);
            String key = transKey(c);
            String plain = c.getString();
            if (plain.isEmpty() && key.isEmpty()) continue;

            if (afterTrophyWinner) {
                afterTrophyWinner = false;
                if (key.isEmpty() && !plain.isEmpty() && plain.length() <= 24) {
                    pt.trophyMeta.add(c);
                    continue;
                }
            }

            if (key.equals("tooltip.goetyarcana.hold_shift")) {
                pt.shiftHint = c;
            } else if (key.startsWith("tooltip.goetyarcana.trophy.mode")) {
                pt.trophyMeta.add(c);
            } else if (key.equals("tooltip.goetyarcana.trophy.winner")) {
                pt.trophyMeta.add(c);
                afterTrophyWinner = true;
            } else if (key.startsWith("tooltip.goetyarcana.") && key.contains(".lore")) {
                pt.loreLines.add(c);
            } else if (key.equals("tooltip.goetyarcana.usurper.curse")
                    || key.equals("tooltip.goetyarcana.empowered_omniforge_sigil.warning_none")) {
                pt.warnings.add(new WarningEntry(c, true));
            } else if (key.equals("tooltip.goetyarcana.coronation.binding")
                    || key.equals("tooltip.goetyarcana.charm.guide")
                    || key.equals("tooltip.goetyarcana.omniforge_rite_sigil.use")
                    || key.equals("tooltip.goetyarcana.empowered_omniforge_sigil.use")
                    || key.equals("tooltip.goetyarcana.empowered_omniforge_sigil.warning_checkpoints")) {
                pt.warnings.add(new WarningEntry(c, false));
            } else if (key.startsWith("tooltip.goetyarcana.") && (key.contains(".skill") || key.equals("tooltip.goetyarcana.edict.all_types"))) {
                pt.skills.add(splitSkill(id, key, c));
            } else {
                // 原版附魔、Curios 槽位、耐久、F3+H ID、其他模组追加行全部无损保留
                pt.extraLines.add(c);
            }
        }
        return pt;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        String id = itemId(stack);
        if (!OMNIFORGE_IDS.contains(id)) return;
        cachedStack = stack.copy();
        cachedShift = Screen.hasShiftDown();
        cachedParsed = parseTooltip(id, event.getToolTip());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderTooltipPre(RenderTooltipEvent.Pre event) {
        ItemStack stack = event.getItemStack();
        String id = itemId(stack);
        if (!OMNIFORGE_IDS.contains(id)) return;

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        refreshRelicOwnership(player);

        boolean shift = Screen.hasShiftDown();
        ParsedTooltip parsed = null;
        if (cachedParsed != null && id.equals(cachedParsed.id) && shift == cachedShift
                && ItemStack.isSameItemSameTags(cachedStack, stack)) {
            parsed = cachedParsed;
        }
        if (parsed == null) {
            // 兜底：若其他途径绕过 ItemTooltipEvent 直接渲染，退回安全原样外框渲染
            return;
        }

        // 收集外模组追加的非文本 ClientTooltipComponent（如图片/图标组件）
        List<ClientTooltipComponent> extraComps = new ArrayList<>();
        for (ClientTooltipComponent ctc : event.getComponents()) {
            if (!(ctc instanceof ClientTextTooltip)) {
                extraComps.add(ctc);
            }
        }

        boolean enUi = isEnglishUi() || isAsciiText(parsed.title.getString());
        updateLiveSkillStates(parsed, player, enUi);
        int tier = resolveTier(id, stack);
        boolean showCompleteReply = ULTIMATE_IDS.contains(id) && allRelicsOwned() && !shift;

        Font font = event.getFont();
        int screenW = event.getScreenWidth();
        int screenH = event.getScreenHeight();

        // 计算 FULL 与 COMPACT 两种布局，留足上下呼吸边距（14~18px），低分辨率触发等比缩放
        Layout layout = buildLayout(font, parsed, extraComps, tier, enUi, shift, showCompleteReply, false, screenW);
        if (layout.height > screenH - 36) {
            layout = buildLayout(font, parsed, extraComps, tier, enUi, shift, showCompleteReply, true, screenW);
        }
        float scale = 1.0F;
        if (layout.height > screenH - 28) {
            scale = Mth.clamp((screenH - 28.0F) / (float) layout.height, 0.62F, 1.0F);
        }
        int visualW = Math.max(1, Mth.ceil(layout.width * scale));
        int visualH = Math.max(1, Mth.ceil(layout.height * scale));
        Vector2ic pos = event.getTooltipPositioner().positionTooltip(
                screenW, screenH, event.getX(), event.getY(), visualW, visualH);

        event.setCanceled(true);

        GuiGraphics gg = event.getGraphics();
        PoseStack pose = gg.pose();
        long ms = System.currentTimeMillis();

        pose.pushPose();
        pose.translate((float) pos.x(), (float) pos.y(), 400.0F);
        if (scale < 0.999F) {
            pose.scale(scale, scale, 1.0F);
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        renderPanel(gg, font, layout, parsed, extraComps, tier, ms);

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        pose.popPose();
    }

    // ==================== 布局计算 ====================
    private static final class WrappedSkill {
        final SkillEntry entry;
        final List<FormattedCharSequence> bodyLines;
        final int y;

        WrappedSkill(SkillEntry entry, List<FormattedCharSequence> bodyLines, int y) {
            this.entry = entry;
            this.bodyLines = bodyLines;
            this.y = y;
        }
    }

    private static final class WrappedBlock {
        final List<FormattedCharSequence> lines;
        final boolean fatal;
        final int y;
        final int h;

        WrappedBlock(List<FormattedCharSequence> lines, boolean fatal, int y, int h) {
            this.lines = lines;
            this.fatal = fatal;
            this.y = y;
            this.h = h;
        }
    }

    private static final class Layout {
        int width;
        int height;
        boolean compact;
        boolean showSubtitle;
        boolean showBadge;
        boolean showRelicSlots;
        boolean showDividerAfterHeader;
        String subtitle = "";
        String badgeText = "";
        int titleY;
        int subtitleY;
        int badgeY;
        int divider1Y;
        final List<Integer> trophyMetaY = new ArrayList<>();
        final List<FormattedCharSequence> loreFlat = new ArrayList<>();
        int loreStartY;
        int divider2Y;
        final List<FormattedCharSequence> completeReply = new ArrayList<>();
        int completeReplySplit = 1;
        int completeReplyY;
        int shiftHintY;
        final List<WrappedSkill> skills = new ArrayList<>();
        int extraDividerY = -1;
        final List<FormattedCharSequence> extraFlat = new ArrayList<>();
        int extraStartY;
        int extraCompStartY;
        final List<WrappedBlock> warnings = new ArrayList<>();
        int relicSlotsY = -1;
        int haloCenterY = 24;
    }

    private static String badgeFor(String id, int tier, boolean enUi) {
        if ("goetyarcana:star_abyss_trophy".equals(id)) {
            if (tier == TIER_UNLEASHED) return enUi ? "UNLEASHED TROPHY" : "失控见证";
            if (tier == TIER_EMPOWERED) return enUi ? "CRIMSON TROPHY" : "绯红见证";
            return enUi ? "PALE MOON TROPHY" : "苍月见证";
        }
        if (ULTIMATE_IDS.contains(id)) return enUi ? "ULTIMATE RELIC" : "终极圣物";
        if ("goetyarcana:empowered_omniforge_sigil".equals(id)) return enUi ? "EMPOWERED RITE" : "增效逆仪";
        return enUi ? "OMNIFORGE RELIC" : "万法遗物";
    }

    private static Layout buildLayout(Font font, ParsedTooltip parsed, List<ClientTooltipComponent> extraComps,
                                      int tier, boolean enUi, boolean shift, boolean showCompleteReply,
                                      boolean compact, int screenW) {
        Layout lo = new Layout();
        lo.compact = compact;
        // 英文界面自动省略重复英文副标题
        lo.showSubtitle = !compact && !enUi && EN_SUBTITLES.containsKey(parsed.id);
        lo.subtitle = lo.showSubtitle ? EN_SUBTITLES.get(parsed.id) : "";
        lo.showBadge = !compact && !shift;
        lo.badgeText = badgeFor(parsed.id, tier, enUi);
        lo.showRelicSlots = ULTIMATE_IDS.contains(parsed.id);
        lo.showDividerAfterHeader = true;

        int maxAllowedW = Math.max(196, Math.min(screenW - 24, compact ? 356 : 332));
        int minW = shift ? (compact ? 256 : 272) : 194;
        int padX = compact ? 10 : 12;
        int width = minW;

        String titlePlain = "✦ " + parsed.title.getString() + " ✦";
        width = Math.max(width, font.width(titlePlain) + padX * 2 + 8);
        if (lo.showSubtitle) width = Math.max(width, font.width(lo.subtitle) + padX * 2);
        for (Component tm : parsed.trophyMeta) width = Math.max(width, font.width(tm) + padX * 2);
        if (!shift) {
            for (Component lr : parsed.loreLines) {
                width = Math.max(width, Math.min(maxAllowedW, font.width(lr.getString()) + padX * 2));
            }
        }
        if (shift) {
            for (SkillEntry sk : parsed.skills) {
                int headW = 16 + font.width(sk.name) + (sk.rightBadge.isEmpty() ? 0 : font.width(sk.rightBadge) + 14) + padX * 2;
                width = Math.max(width, headW);
                if (!sk.body.isEmpty()) {
                    // 放宽展开宽度减少折行，让整体高度更克制
                    int ideal = 16 + Math.min(font.width(sk.body), compact ? 316 : 292) + padX * 2;
                    width = Math.max(width, ideal);
                }
            }
        }
        for (Component ex : parsed.extraLines) {
            width = Math.max(width, Math.min(maxAllowedW, font.width(ex) + padX * 2));
        }
        for (ClientTooltipComponent ctc : extraComps) {
            width = Math.max(width, Math.min(maxAllowedW, ctc.getWidth(font) + padX * 2));
        }
        width = Mth.clamp(width, minW, maxAllowedW);
        lo.width = width;

        int innerW = width - padX * 2;
        int y = compact ? 7 : 9;

        lo.titleY = y;
        y += compact ? 10 : 12;
        if (lo.showSubtitle) {
            lo.subtitleY = y;
            y += 9;
        }
        if (lo.showBadge) {
            lo.badgeY = y + 1;
            y += 13;
        }
        // 星环中心停在标题主行背景，不穿过英文副标题
        lo.haloCenterY = lo.titleY + 5;

        if (lo.showDividerAfterHeader) {
            lo.divider1Y = y + 1;
            y += compact ? 6 : 8;
        }

        // 奖杯元数据（模式 / 通关者 / 日期）
        for (Component tm : parsed.trophyMeta) {
            lo.trophyMetaY.add(y);
            y += compact ? 10 : 11;
            voidKeep(tm);
        }
        if (!parsed.trophyMeta.isEmpty()) y += compact ? 2 : 3;

        // 默认态剧情诗句：先剥离后端原版 LIGHT_PURPLE + ITALIC Style，确保正体 #B6A6CF 清晰锐利
        if (!shift && !parsed.loreLines.isEmpty()) {
            lo.loreStartY = y;
            for (int i = 0; i < parsed.loreLines.size(); i++) {
                String lorePlain = parsed.loreLines.get(i).getString();
                List<FormattedCharSequence> wrapped = font.split(Component.literal(lorePlain), innerW);
                lo.loreFlat.addAll(wrapped);
                y += wrapped.size() * (compact ? 10 : 11);
                // 保留诗句两联之间的呼吸空行（仅非紧凑态）
                if (!compact && parsed.loreLines.size() >= 4 && i == 1) {
                    lo.loreFlat.add(FormattedCharSequence.EMPTY);
                    y += 5;
                }
            }
            y += compact ? 2 : 4;
            lo.divider2Y = y + 1;
            y += compact ? 6 : 9;
        }

        // 集齐态隐藏回应（纯视觉无属性）
        if (showCompleteReply) {
            String r1 = I18n.exists("tooltip.goetyarcana.relics.complete1")
                    ? I18n.get("tooltip.goetyarcana.relics.complete1")
                    : (enUi ? COMPLETE_REPLY_EN[0] : COMPLETE_REPLY_ZH[0]);
            String r2 = I18n.exists("tooltip.goetyarcana.relics.complete2")
                    ? I18n.get("tooltip.goetyarcana.relics.complete2")
                    : (enUi ? COMPLETE_REPLY_EN[1] : COMPLETE_REPLY_ZH[1]);
            lo.completeReplyY = y;
            lo.completeReply.addAll(font.split(Component.literal(r1), innerW));
            lo.completeReply.addAll(font.split(Component.literal(r2), innerW));
            lo.completeReplySplit = Math.max(1, font.split(Component.literal(r1), innerW).size());
            y += lo.completeReply.size() * (compact ? 10 : 11) + (compact ? 2 : 4);
        }

        // Shift 展开态：富文本着色 + 数值/机制原子不断行 + 凝练垂直行高
        if (shift && !parsed.skills.isEmpty()) {
            int bodyMaxW = Math.max(110, innerW - 16);
            int groupGap = compact ? 2 : 3;
            for (SkillEntry sk : parsed.skills) {
                List<FormattedCharSequence> bl = sk.body.isEmpty()
                        ? List.of()
                        : smartWrapRich(font, sk.body, sk.danger, bodyMaxW);
                lo.skills.add(new WrappedSkill(sk, bl, y));
                y += (compact ? 10 : 11) + (bl.isEmpty() ? 0 : (bl.size() * 9 + 1)) + groupGap;
            }
        }

        // 集齐状态仍保留 [Shift] 操作引导，防止玩家失去展开提示
        if (!shift && parsed.shiftHint != null) {
            lo.shiftHintY = y;
            y += compact ? 10 : 12;
        }

        // 外模组追加文本 / 附魔 / Curios 槽位信息（全部无损保留）
        if (!parsed.extraLines.isEmpty() || !extraComps.isEmpty()) {
            lo.extraDividerY = y + 1;
            y += compact ? 6 : 7;
            lo.extraStartY = y;
            for (Component ex : parsed.extraLines) {
                List<FormattedCharSequence> wrapped = font.split(ex, innerW);
                lo.extraFlat.addAll(wrapped);
                y += wrapped.size() * 9;
            }
            lo.extraCompStartY = y + (extraComps.isEmpty() ? 0 : 2);
            for (ClientTooltipComponent ctc : extraComps) {
                y += ctc.getHeight();
            }
            y += compact ? 2 : 3;
        }

        // 独立底栏警告 / 诅咒：剥离旧 DARK_RED + ITALIC，按语义标点均衡断行不拆词
        for (WarningEntry we : parsed.warnings) {
            String wPlain = we.text.getString();
            List<FormattedCharSequence> wl = wrapBalancedSentence(font, wPlain, innerW - 8);
            int bh = wl.size() * (compact ? 9 : 10) + (compact ? 4 : 6);
            lo.warnings.add(new WrappedBlock(wl, we.fatal, y, bh));
            y += bh + (compact ? 2 : 3);
        }

        // 底部三圣物小印位（仅三件终极圣物显示）
        if (lo.showRelicSlots) {
            lo.relicSlotsY = y;
            y += 16;
        }

        lo.height = y + (compact ? 5 : 6);
        return lo;
    }

    private static void voidKeep(Component ignored) {
    }

    // ==================== 分层绘制 ====================
    private static void renderPanel(GuiGraphics gg, Font font, Layout lo, ParsedTooltip parsed,
                                    List<ClientTooltipComponent> extraComps, int tier, long ms) {
        int w = lo.width;
        int h = lo.height;
        int cx = w / 2;

        // 0. 柔和黑底投影
        gg.fill(2, 2, w + 2, h + 2, 0x70000000);

        // 1. 九宫格底板边框（四档独立 PNG）
        ResourceLocation frameTex = switch (tier) {
            case TIER_NORMAL -> FRAME_NORMAL;
            case TIER_COMPLETE -> FRAME_COMPLETE;
            case TIER_UNLEASHED -> FRAME_UNLEASHED;
            default -> FRAME_EMPOWERED;
        };
        blitNineSlice(gg, frameTex, 0, 0, w, h, BOX_SLICE, BOX_TEX_SZ, BOX_TEX_SZ);

        // 2. 顶部极低透明度反向旋转双星环水印（20%~30% 水印感，不与中英文标题争抢）
        if (tier == TIER_EMPOWERED || tier == TIER_COMPLETE || tier == TIER_UNLEASHED) {
            float sec = (ms % 600000L) / 1000.0F;
            int ringSz = lo.compact ? 36 : 44;
            if (tier == TIER_UNLEASHED) {
                // 失控奖杯：静态错位暗红星轨水印
                blitRotated(gg, HALO_RINGS, 64, 0, 64, 64, cx - 5, lo.haloCenterY + 1, ringSz, ringSz, 0.22F, 0.85F, 0.30F, 0.38F, 0.15F);
                blitRotated(gg, HALO_RINGS, 0, 0, 64, 64, cx + 6, lo.haloCenterY - 1, ringSz, ringSz, -0.18F, 0.72F, 0.44F, 0.30F, 0.10F);
            } else if (tier == TIER_COMPLETE) {
                blitRotated(gg, HALO_RINGS, 0, 0, 64, 64, cx, lo.haloCenterY, ringSz, ringSz, sec * 0.18F, 0.84F, 0.68F, 0.38F, 0.18F);
                blitRotated(gg, HALO_RINGS, 64, 0, 64, 64, cx, lo.haloCenterY, ringSz - 10, ringSz - 10, -sec * 0.27F, 0.82F, 0.34F, 0.42F, 0.14F);
            } else {
                blitRotated(gg, HALO_RINGS, 0, 0, 64, 64, cx, lo.haloCenterY, ringSz, ringSz, sec * 0.18F, 0.76F, 0.62F, 0.34F, 0.14F);
                blitRotated(gg, HALO_RINGS, 64, 0, 64, 64, cx, lo.haloCenterY, ringSz - 10, ringSz - 10, -sec * 0.27F, 0.72F, 0.24F, 0.34F, 0.11F);
            }
        }

        // 3. 四角独立星辰角饰（零拉伸）
        int cOff = tier * 16;
        // 顶部/底部四角星辰角饰（零拉伸）
        gg.blit(ORNAMENTS, 0, 0, cOff, 0, 16, 16, 128, 64);
        gg.blit(ORNAMENTS, w - 16, 0, cOff, 16, 16, 16, 128, 64);
        gg.blit(ORNAMENTS, 0, h - 16, cOff, 32, 16, 16, 128, 64);
        gg.blit(ORNAMENTS, w - 16, h - 16, cOff, 48, 16, 16, 128, 64);

        // 4. 顶/底中段裂隙 / 集齐古金星扣 / 失控裂口（严格居中叠加，对齐主框 y=2 与 y=h-3）
        if (tier == TIER_EMPOWERED) {
            gg.blit(ORNAMENTS, cx - 16, -1, 64, 0, 32, 8, 128, 64);
            gg.blit(ORNAMENTS, cx - 16, h - 6, 64, 0, 32, 8, 128, 64);
        } else if (tier == TIER_COMPLETE) {
            gg.blit(ORNAMENTS, cx - 16, -1, 96, 0, 32, 8, 128, 64);
            gg.blit(ORNAMENTS, cx - 16, h - 6, 96, 0, 32, 8, 128, 64);
            gg.blit(ORNAMENTS, -5, h / 2 - 8, 64, 16, 16, 16, 128, 64);
            gg.blit(ORNAMENTS, w - 11, h / 2 - 8, 64, 16, 16, 16, 128, 64);
        } else if (tier == TIER_UNLEASHED) {
            float flash = 0.55F + 0.45F * Math.max(0.0F, (float) Math.sin((ms % 4500L) / 4500.0D * Math.PI * 2.0D - 2.0D));
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, flash);
            gg.blit(ORNAMENTS, cx - 16, -1, 80, 16, 32, 8, 128, 64);
            gg.blit(ORNAMENTS, cx - 16, h - 6, 80, 16, 32, 8, 128, 64);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        }

        // 5. 普通档 6.5s 克制微光掠边 / 增效档标题周期轻泛光
        if (tier == TIER_NORMAL) {
            float p = (ms % 6500L) / 6500.0F;
            if (p < 0.16F) {
                float u = p / 0.16F;
                int sx = (int) Mth.lerp(u, -40, w);
                RenderSystem.setShaderColor(0.88F, 0.94F, 1.0F, 0.22F);
                gg.blit(ORNAMENTS, sx, 2, 64, 32, 64, 16, 128, 64);
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        // 6. 标题（正体古金 + 轻微泛光）与可选英文副标题/徽标
        int titleCol = tier == TIER_NORMAL ? COL_NORMAL_TITLE : (tier == TIER_UNLEASHED ? COL_CRIM_BRIGHT : COL_GOLD_HI);
        if (tier == TIER_EMPOWERED || tier == TIER_COMPLETE) {
            float pulse = Math.max(0.0F, (float) Math.sin((ms % 5500L) / 5500.0D * Math.PI * 2.0D - 1.8D));
            titleCol = lerpColor(COL_GOLD_MAIN, COL_CRIM_BRIGHT, pulse * 0.35F);
        }
        String titleStr = "✦ " + parsed.title.getString() + " ✦";
        gg.drawString(font, titleStr, cx - font.width(titleStr) / 2, lo.titleY, titleCol, true);

        if (lo.showSubtitle) {
            gg.drawString(font, lo.subtitle, cx - font.width(lo.subtitle) / 2, lo.subtitleY, COL_SUBTITLE, false);
        }
        if (lo.showBadge) {
            int bw = font.width(lo.badgeText) + 12;
            int bx = cx - bw / 2;
            int bBg = tier == TIER_NORMAL ? 0xCC16243E : 0xDE30101C;
            int bEd = tier == TIER_NORMAL ? 0xAA68A2D4 : 0xCCCA304C;
            int bTx = tier == TIER_NORMAL ? COL_BADGE_NORMAL : (tier == TIER_UNLEASHED ? COL_BADGE_UNL : COL_BADGE_EMP);
            gg.fill(bx, lo.badgeY, bx + bw, lo.badgeY + 11, bBg);
            gg.fill(bx, lo.badgeY, bx + bw, lo.badgeY + 1, bEd);
            gg.fill(bx, lo.badgeY + 10, bx + bw, lo.badgeY + 11, bEd);
            gg.drawString(font, lo.badgeText, cx - font.width(lo.badgeText) / 2, lo.badgeY + 2, bTx, false);
        }

        // 7. 分隔线
        int divRow = tier == TIER_NORMAL ? 0 : (tier == TIER_UNLEASHED ? 16 : 8);
        if (lo.showDividerAfterHeader) {
            drawDivider(gg, cx, lo.divider1Y, Math.min(96, w - 24), divRow);
        }

        // 8. 奖杯元数据（保持绝对静止）
        for (int i = 0; i < parsed.trophyMeta.size() && i < lo.trophyMetaY.size(); i++) {
            Component tm = parsed.trophyMeta.get(i);
            gg.drawString(font, tm, cx - font.width(tm) / 2, lo.trophyMetaY.get(i), 0xFFFFFFFF, true);
        }

        // 9. 默认剧情诗句（取消斜体，正体灰紫 #B6A6CF 清晰阅读）
        if (!lo.loreFlat.isEmpty()) {
            int ly = lo.loreStartY;
            for (FormattedCharSequence seq : lo.loreFlat) {
                if (seq == FormattedCharSequence.EMPTY) {
                    ly += 5;
                    continue;
                }
                gg.drawString(font, seq, cx - font.width(seq) / 2, ly, COL_LORE, true);
                ly += lo.compact ? 10 : 11;
            }
            drawDivider(gg, cx, lo.divider2Y, Math.min(96, w - 24), divRow);
        }

        // 10. 集齐态隐藏回应（正体清晰显示）
        if (!lo.completeReply.isEmpty()) {
            int ry = lo.completeReplyY;
            for (int i = 0; i < lo.completeReply.size(); i++) {
                FormattedCharSequence seq = lo.completeReply.get(i);
                int col = (i >= lo.completeReplySplit) ? COL_CRIM_BRIGHT : COL_VALUE_GOLD;
                gg.drawString(font, seq, cx - font.width(seq) / 2, ry, col, true);
                ry += lo.compact ? 10 : 11;
            }
        }

        // 11. Shift 技能档案（完整 12x12 像素图标 + 名称左对齐 + 金/青/绯红速览标签右对齐 + 富文本正文）
        int padX = lo.compact ? 10 : 12;
        int rightX = w - padX;
        for (WrappedSkill ws : lo.skills) {
            SkillEntry sk = ws.entry;
            int iconU = sk.iconIdx * 16 + 2;
            int iconV = sk.state * 16 + 2;
            gg.blit(SKILL_ICONS, padX, ws.y, iconU, iconV, 12, 12, 192, 64);

            int nameCol = sk.danger ? COL_CRIM_BRIGHT : (sk.state == ST_COOLDOWN ? COL_CD_BLUE : COL_GOLD_HI);
            gg.drawString(font, sk.name, padX + 16, ws.y + 1, nameCol, true);

            if (!sk.rightBadge.isEmpty()) {
                int bw = font.width(sk.rightBadge);
                gg.drawString(font, sk.rightBadge, rightX - bw, ws.y + 1, sk.rightBadgeColor, true);
            }
            int by = ws.y + (lo.compact ? 10 : 11);
            for (FormattedCharSequence line : ws.bodyLines) {
                gg.drawString(font, line, padX + 16, by, 0xFFFFFFFF, false);
                by += 9;
            }
        }

        // 12. [Shift] 操作引导（集齐态同样保留）
        if (lo.shiftHintY > 0 && parsed.shiftHint != null) {
            String hs = parsed.shiftHint.getString();
            gg.drawString(font, hs, cx - font.width(hs) / 2, lo.shiftHintY, COL_HINT, true);
        }

        // 13. 外模组追加行 / 附魔 / Curios 槽位（全部无损保留）
        if (lo.extraDividerY > 0) {
            drawDivider(gg, cx, lo.extraDividerY, Math.min(96, w - 24), 24);
            int ey = lo.extraStartY;
            for (FormattedCharSequence seq : lo.extraFlat) {
                gg.drawString(font, seq, padX, ey, COL_EXTRA, true);
                ey += 9;
            }
            int cy = lo.extraCompStartY;
            for (ClientTooltipComponent ctc : extraComps) {
                ctc.renderText(font, padX, cy, gg.pose().last().pose(), gg.bufferSource());
                ctc.renderImage(font, padX, cy, gg);
                cy += ctc.getHeight();
            }
            gg.flush();
        }

        // 14. 独立警告底栏（深暗红底栏 + 偏亮绯红正体轻呼吸 vs 古金无害常亮）
        float breath = 0.50F + 0.50F * (float) Math.sin((ms % 3600L) / 3600.0D * Math.PI * 2.0D);
        for (WrappedBlock wb : lo.warnings) {
            int bx = padX - 2;
            int bw = w - (padX - 2) * 2;
            int bg = wb.fatal ? 0xEB1C070E : 0xEB22180C;
            int edgeTop = wb.fatal ? 0xDC9E2A42 : 0xDCCA9B3E;
            int edgeBot = wb.fatal ? 0x8C9E2A42 : 0x8CCA9B3E;
            gg.fill(bx, wb.y, bx + bw, wb.y + wb.h, bg);
            gg.fill(bx, wb.y, bx + bw, wb.y + 1, edgeTop);
            gg.fill(bx, wb.y + wb.h - 1, bx + bw, wb.y + wb.h, edgeBot);
            gg.fill(bx, wb.y, bx + 1, wb.y + wb.h, edgeBot);
            gg.fill(bx + bw - 1, wb.y, bx + bw, wb.y + wb.h, edgeBot);

            int textCol = wb.fatal
                    ? lerpColor(COL_CURSE_LO, COL_CURSE_HI, breath)
                    : COL_VALUE_GOLD;
            int wy = wb.y + (lo.compact ? 2 : 3);
            for (FormattedCharSequence line : wb.lines) {
                gg.drawString(font, line, cx - font.width(line) / 2, wy, textCol, true);
                wy += lo.compact ? 9 : 10;
            }
        }

        // 15. 底部三圣物小印位
        if (lo.relicSlotsY > 0) {
            int gap = 20;
            int sx0 = cx - gap;
            boolean complete = allRelicsOwned();
            int lineU = complete ? 48 : 32;
            gg.blit(RELIC_SLOTS, sx0 + 6, lo.relicSlotsY, lineU, 0, 16, 16, 64, 64);
            gg.blit(RELIC_SLOTS, cx + 2, lo.relicSlotsY, lineU, 0, 16, 16, 64, 64);
            for (int i = 0; i < 3; i++) {
                boolean lit = relicOwned[i];
                int bx = sx0 + i * gap - 8;
                gg.blit(RELIC_SLOTS, bx, lo.relicSlotsY, lit ? 16 : 0, 0, 16, 16, 64, 64);
                gg.blit(RELIC_SLOTS, bx + 2, lo.relicSlotsY + 2, i * 16 + 2, lit ? 18 : 34, 12, 12, 64, 64);
            }
        }
    }

    private static void drawDivider(GuiGraphics gg, int cx, int y, int targetW, int srcRowY) {
        int drawW = Math.min(96, Math.max(32, targetW));
        int srcX = (96 - drawW) / 2;
        gg.blit(DIVIDERS, cx - drawW / 2, y, srcX, srcRowY, drawW, 8, 128, 32);
    }

    private static void blitNineSlice(GuiGraphics gg, ResourceLocation tex, int x, int y, int w, int h, int s, int tw, int th) {
        int cw = Math.max(0, w - s * 2);
        int ch = Math.max(0, h - s * 2);
        int scw = tw - s * 2;
        int sch = th - s * 2;
        // 四角
        gg.blit(tex, x, y, s, s, 0, 0, s, s, tw, th);
        gg.blit(tex, x + w - s, y, s, s, tw - s, 0, s, s, tw, th);
        gg.blit(tex, x, y + h - s, s, s, 0, th - s, s, s, tw, th);
        gg.blit(tex, x + w - s, y + h - s, s, s, tw - s, th - s, s, s, tw, th);
        // 四边
        if (cw > 0) {
            gg.blit(tex, x + s, y, cw, s, s, 0, scw, s, tw, th);
            gg.blit(tex, x + s, y + h - s, cw, s, s, th - s, scw, s, tw, th);
        }
        if (ch > 0) {
            gg.blit(tex, x, y + s, s, ch, 0, s, s, sch, tw, th);
            gg.blit(tex, x + w - s, y + s, s, ch, tw - s, s, s, sch, tw, th);
        }
        // 中心
        if (cw > 0 && ch > 0) {
            gg.blit(tex, x + s, y + s, cw, ch, s, s, scw, sch, tw, th);
        }
    }

    private static void blitRotated(GuiGraphics gg, ResourceLocation tex, int u, int v, int su, int sv,
                                    int cx, int cy, int dw, int dh, float rad,
                                    float r, float g, float b, float a) {
        PoseStack ps = gg.pose();
        ps.pushPose();
        ps.translate(cx, cy, 0.0F);
        ps.mulPose(Axis.ZP.rotation(rad));
        RenderSystem.setShaderColor(r, g, b, a);
        gg.blit(tex, -dw / 2, -dh / 2, dw, dh, u, v, su, sv, 128, 64);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        ps.popPose();
    }

    private static int lerpColor(int c0, int c1, float t) {
        float k = Mth.clamp(t, 0.0F, 1.0F);
        int a = (int) Mth.lerp(k, (c0 >>> 24) & 255, (c1 >>> 24) & 255);
        int r = (int) Mth.lerp(k, (c0 >>> 16) & 255, (c1 >>> 16) & 255);
        int g = (int) Mth.lerp(k, (c0 >>> 8) & 255, (c1 >>> 8) & 255);
        int b = (int) Mth.lerp(k, c0 & 255, c1 & 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
