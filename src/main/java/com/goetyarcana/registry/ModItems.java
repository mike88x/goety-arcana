package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.item.SoulBurstFocus;
import com.goetyarcana.item.SoulRiftKeyItem;
import com.goetyarcana.item.SoulWayfinderItem;
import com.goetyarcana.item.OmniforgeRiteSigilItem;
import net.minecraft.world.item.BlockItem;
import com.goetyarcana.item.VoidBoltItem;
import com.goetyarcana.item.VoidCrossbowItem;
import com.goetyarcana.item.VoidScytheItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModItems {

    /** 供 dev 构建（src/dev）把物品挂到同一个 DeferredRegister；正式版没有调用方。 */
    public static RegistryObject<Item> registerExtra(String name,
                                                     java.util.function.Supplier<? extends Item> supplier) {
        return ITEMS.register(name, supplier);
    }

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, GoetyArcanaMod.MOD_ID);

    public static final RegistryObject<Item> DREAM_GAZER_SPAWN_EGG =
            ITEMS.register("dream_gazer_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.DREAM_GAZER, 0x201D40, 0xF0C2F8, new Item.Properties()));

    public static final RegistryObject<Item> SOUL_TRICKSTER_SPAWN_EGG =
            ITEMS.register("soul_trickster_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.SOUL_TRICKSTER, 0xE8EAF6, 0x92E8FA, new Item.Properties()));

    public static final RegistryObject<Item> MOSS_FAWN_SPAWN_EGG =
            ITEMS.register("moss_fawn_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.MOSS_FAWN, 0x5E747A, 0xF0C2F8, new Item.Properties()));

    public static final RegistryObject<Item> LUNAR_HARE_SPAWN_EGG =
            ITEMS.register("lunar_hare_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.LUNAR_HARE, 0xE8EAF6, 0xCA86D6, new Item.Properties()));

    public static final RegistryObject<Item> LUNAR_SNAIL_SPAWN_EGG =
            ITEMS.register("lunar_snail_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.LUNAR_SNAIL, 0x766AA8, 0x92E8FA, new Item.Properties()));

    public static final RegistryObject<Item> DREAM_JELLY_SPAWN_EGG =
            ITEMS.register("dream_jelly_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.DREAM_JELLY, 0xCCC2EC, 0x92E8FA, new Item.Properties()));

    public static final RegistryObject<Item> DREAM_MANTA_SPAWN_EGG =
            ITEMS.register("dream_manta_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.DREAM_MANTA, 0x766AA8, 0x92E8FA, new Item.Properties()));

    public static final RegistryObject<Item> DREAM_ATLAS = ITEMS.register("dream_atlas",
            () -> new com.goetyarcana.item.DreamAtlasItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)));
    public static final RegistryObject<Item> SANCTUM_BARRIER_ITEM = ITEMS.register("sanctum_barrier",
            () -> new BlockItem(ModBlocks.SANCTUM_BARRIER.get(), new Item.Properties()));
    public static final RegistryObject<Item> SANCTUM_SEAL_NODE_ITEM = ITEMS.register("sanctum_seal_node",
            () -> new BlockItem(ModBlocks.SANCTUM_SEAL_NODE.get(), new Item.Properties()));

    public static final RegistryObject<Item> DREAM_STONE = ITEMS.register("dream_stone",
            () -> new BlockItem(ModBlocks.DREAM_STONE.get(), new Item.Properties()));
    public static final RegistryObject<Item> DREAM_TURF = ITEMS.register("dream_turf",
            () -> new BlockItem(ModBlocks.DREAM_TURF.get(), new Item.Properties()));
    public static final RegistryObject<Item> DREAM_LOG = ITEMS.register("dream_log",
            () -> new BlockItem(ModBlocks.DREAM_LOG.get(), new Item.Properties()));
    public static final RegistryObject<Item> DREAM_LEAVES = ITEMS.register("dream_leaves",
            () -> new BlockItem(ModBlocks.DREAM_LEAVES.get(), new Item.Properties()));
    public static final RegistryObject<Item> DREAM_TILE = ITEMS.register("dream_tile",
            () -> new BlockItem(ModBlocks.DREAM_TILE.get(), new Item.Properties()));
    public static final RegistryObject<Item> DREAM_BLOOM = ITEMS.register("dream_bloom",
            () -> new BlockItem(ModBlocks.DREAM_BLOOM.get(), new Item.Properties()));

    public static final RegistryObject<Item> SOUL_RIFT_STONE = ITEMS.register("soul_rift_stone",
            () -> new BlockItem(ModBlocks.SOUL_RIFT_STONE.get(), new Item.Properties()));
    public static final RegistryObject<Item> SOUL_RIFT_KEYSTONE = ITEMS.register("soul_rift_keystone",
            () -> new BlockItem(ModBlocks.SOUL_RIFT_KEYSTONE.get(), new Item.Properties()));
    public static final RegistryObject<Item> SOUL_RIFT_KEY = ITEMS.register("soul_rift_key", SoulRiftKeyItem::new);
    public static final RegistryObject<Item> SOUL_WAYFINDER = ITEMS.register("soul_wayfinder", SoulWayfinderItem::new);
    public static final RegistryObject<Item> UNWOVEN_STAFF = ITEMS.register("unwoven_staff",
            () -> new com.goetyarcana.staff.OmniforgeStaff(0));
    public static final RegistryObject<Item> OMNIFORGE_STAFF = ITEMS.register("omniforge_staff",
            () -> new com.goetyarcana.staff.OmniforgeStaff(1));
    public static final RegistryObject<Item> USURPER_STAFF = ITEMS.register("usurper_staff",
            () -> new com.goetyarcana.staff.OmniforgeStaff(2));
    public static final RegistryObject<Item> OMNIFORGE_LAW_BLOCK = ITEMS.register("omniforge_law_block",
            () -> new BlockItem(ModBlocks.OMNIFORGE_LAW_BLOCK.get(), new Item.Properties()));
    public static final RegistryObject<Item> OMNIFORGE_HALO_PILLAR = ITEMS.register("omniforge_halo_pillar",
            () -> new BlockItem(ModBlocks.OMNIFORGE_HALO_PILLAR.get(), new Item.Properties()));
    public static final RegistryObject<Item> OMNIFORGE_STAR_BRAZIER = ITEMS.register("omniforge_star_brazier",
            () -> new BlockItem(ModBlocks.OMNIFORGE_STAR_BRAZIER.get(), new Item.Properties()));

    public static final RegistryObject<Item> OMNIFORGE_EDICT_FOCUS =
            ITEMS.register("omniforge_edict_focus", com.goetyarcana.item.OmniforgeEdictFocus::new);
    public static final RegistryObject<Item> OMNIFORGE_ROBE = ITEMS.register("omniforge_robe",
            () -> net.minecraftforge.fml.ModList.get().isLoaded("curios") ? new com.goetyarcana.item.OmniforgeRobeItem()
                    : new Item(new Item.Properties().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryObject<Item> CORONATION_ROBE = ITEMS.register("coronation_robe",
            () -> net.minecraftforge.fml.ModList.get().isLoaded("curios") ? new com.goetyarcana.item.CoronationRobeItem()
                    : new Item(new Item.Properties().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC)));
    public static final RegistryObject<Item> FINAL_EDICT_FOCUS = ITEMS.register("final_edict_focus", com.goetyarcana.item.FinalEdictFocus::new);
    public static final RegistryObject<Item> STAR_ABYSS_TROPHY = ITEMS.register("star_abyss_trophy", com.goetyarcana.item.StarAbyssTrophyItem::new);

    public static final RegistryObject<Item> USURPER_SEAL = ITEMS.register("usurper_seal",
            () -> net.minecraftforge.fml.ModList.get().isLoaded("curios") ? new com.goetyarcana.item.UsurperSealItem()
                    : new Item(new Item.Properties().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC)));

    public static final RegistryObject<Item> OMNIFORGE_RESONANCE_CHARM = ITEMS.register("omniforge_resonance_charm",
            () -> net.minecraftforge.fml.ModList.get().isLoaded("curios") ? new com.goetyarcana.item.OmniforgeResonanceCharmItem()
                    : new Item(new Item.Properties().stacksTo(1).fireResistant().rarity(net.minecraft.world.item.Rarity.EPIC)));

    public static final RegistryObject<Item> OMNIFORGE_RITE_SIGIL = ITEMS.register("omniforge_rite_sigil", OmniforgeRiteSigilItem::new);
    public static final RegistryObject<Item> EMPOWERED_OMNIFORGE_SIGIL = ITEMS.register("empowered_omniforge_sigil",
            com.goetyarcana.item.EmpoweredOmniforgeSigilItem::new);

    /** 虚空合金：虚空套的合成材料。 */
    public static final RegistryObject<Item> VOID_ALLOY_INGOT =
            ITEMS.register("void_alloy_ingot", () -> new Item(new Item.Properties()));

    /** 灵魂铁：灵魂套的合成材料。 */
    public static final RegistryObject<Item> SOUL_IRON_INGOT =
            ITEMS.register("soul_iron_ingot", () -> new Item(new Item.Properties()));

    /** 灵魂套的护甲材质（护甲/韧性/耐久按需求定制）。 */
    public static final com.goetyarcana.item.SoulArmorMaterial SOUL_MATERIAL =
            new com.goetyarcana.item.SoulArmorMaterial();

    /** 虚空套的护甲材质（护甲 10/20/15/10、韧性 8/14/10/8）。 */
    public static final com.goetyarcana.item.VoidArmorMaterial VOID_MATERIAL =
            new com.goetyarcana.item.VoidArmorMaterial();

    /** 裂魂聚晶 */
    public static final RegistryObject<Item> SOUL_BURST_FOCUS =
            ITEMS.register("soul_burst_focus", SoulBurstFocus::new);

    public static final RegistryObject<Item> RIMECASTER_CORE =
            ITEMS.register("rimecaster_core", com.goetyarcana.item.RimecasterCoreItem::new);

    public static final RegistryObject<Item> RIMEFALL_FOCUS =
            ITEMS.register("rimefall_focus", com.goetyarcana.item.RimefallFocus::new);

    public static final RegistryObject<Item> RIMECASTER_STAFF =
            ITEMS.register("rimecaster_staff", com.goetyarcana.item.RimecasterStaffItem::new);

    public static final RegistryObject<Item> EVERWINTER_PENDANT =
            ITEMS.register("everwinter_pendant", com.goetyarcana.item.EverwinterPendantItem::new);

    /** 凛冬唤雪晶 */
    public static final RegistryObject<Item> RIME_CALLER =
            ITEMS.register("rime_caller", com.goetyarcana.item.RimeCallerItem::new);

    /** 静谧镇夜瓶 */
    public static final RegistryObject<Item> NIGHTQUELL_WARD =
            ITEMS.register("nightquell_ward", com.goetyarcana.item.NightquellWardItem::new);

    /** 蚀鸣共振聚晶 */
    public static final RegistryObject<Item> RESONANT_SHRIEK_FOCUS =
            ITEMS.register("resonant_shriek_focus", com.goetyarcana.item.ResonantShriekFocus::new);

    /** 虚空镰刀 */
    public static final RegistryObject<Item> VOID_SCYTHE =
            ITEMS.register("void_scythe", VoidScytheItem::new);

    /** 硫火暴雨聚晶（下界系）：吟唱 5 秒后抛射 10–20 枚带重力的狱火陨弹。 */
    public static final RegistryObject<Item> BRIMSTONE_RAIN_FOCUS =
            ITEMS.register("brimstone_rain_focus",
                    com.goetyarcana.item.BrimstoneRainFocus::new);

    /** 占位：灵魂弓（玩法未定，先占坑，避免后续改注册名）。 */
    public static final RegistryObject<Item> SOUL_BOW = ITEMS.register("soul_bow",
            () -> new com.goetyarcana.item.SoulBowItem(new Item.Properties().stacksTo(1)
                    .durability(768)
                    .rarity(net.minecraft.world.item.Rarity.EPIC)));

    /** 虚空之眼弩 */
    public static final RegistryObject<Item> VOID_CROSSBOW =
            ITEMS.register("void_crossbow", VoidCrossbowItem::new);

    /** 虚空弩矢 */
    public static final RegistryObject<Item> VOID_CROSSBOW_BOLT =
            ITEMS.register("void_crossbow_bolt", VoidBoltItem::new);

    /** 荆棘藤缚（荒野系） */
    public static final RegistryObject<Item> BRAMBLE_BIND_FOCUS =
            ITEMS.register("bramble_bind_focus", com.goetyarcana.item.BrambleBindFocus::new);

    /** 虚空崩爆聚晶（虚空系，召唤虚空苦力怕仆从） */
    public static final RegistryObject<Item> VOID_RUPTURE_FOCUS =
            ITEMS.register("void_rupture_focus", com.goetyarcana.item.VoidRuptureFocus::new);

    /** 虚空碎片：虚空物品的合成材料 */
    public static final RegistryObject<Item> WRAITH_VOCAL_SAC =
            ITEMS.register("wraith_vocal_sac", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));

    public static final RegistryObject<Item> LANTERN_SOUL_RIBS =
            ITEMS.register("lantern_soul_ribs", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));

    public static final RegistryObject<Item> STALKER_VOID_MAW =
            ITEMS.register("stalker_void_maw", () -> new Item(new Item.Properties().rarity(Rarity.RARE)));

    public static final RegistryObject<Item> AMALGAM_HEART =
            ITEMS.register("amalgam_heart", () -> new Item(new Item.Properties().rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> SHRIEKMAW =
            ITEMS.register("shriekmaw", () -> new com.goetyarcana.item.ShriekmawItem());

    public static final RegistryObject<Item> SHRIEK_WRAITH_SPAWN_EGG =
            ITEMS.register("shriek_wraith_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.SHRIEK_WRAITH, 0x162230, 0x4EE8FF, new Item.Properties()));

    public static final RegistryObject<Item> SHRIEK_LANTERNBEARER_SPAWN_EGG =
            ITEMS.register("shriek_lanternbearer_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.SHRIEK_LANTERNBEARER, 0x141D28, 0x72F4FF, new Item.Properties()));

    public static final RegistryObject<Item> RIFT_STALKER_SPAWN_EGG =
            ITEMS.register("rift_stalker_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.RIFT_STALKER, 0x120E20, 0xB86CFF, new Item.Properties()));

    public static final RegistryObject<Item> SHRIEK_ALTAR =
            ITEMS.register("shriek_altar", () -> new net.minecraft.world.item.BlockItem(
                    ModBlocks.SHRIEK_ALTAR.get(), new Item.Properties()));

    public static final RegistryObject<Item> SHRIEK_PILLAR =
            ITEMS.register("shriek_pillar", () -> new net.minecraft.world.item.BlockItem(
                    ModBlocks.SHRIEK_PILLAR.get(), new Item.Properties()));

    public static final RegistryObject<Item> SHRIEK_BRAZIER =
            ITEMS.register("shriek_brazier", () -> new net.minecraft.world.item.BlockItem(
                    ModBlocks.SHRIEK_BRAZIER.get(), new Item.Properties()));

    public static final RegistryObject<Item> BLIGHTED_HEART =
            ITEMS.register("blighted_heart", () -> new Item(
                    new Item.Properties().rarity(Rarity.RARE)));

    public static final RegistryObject<Item> SANCTIFIED_HEART =
            ITEMS.register("sanctified_heart", () -> new Item(
                    new Item.Properties().rarity(Rarity.EPIC)));

    public static final RegistryObject<Item> VOID_SHARD =
            ITEMS.register("void_shard", () -> new Item(new Item.Properties()));

    /** 虚空苦力怕刷怪蛋 */
    public static final RegistryObject<Item> VOID_CREEPER_SPAWN_EGG =
            ITEMS.register("void_creeper_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                    ModEntities.VOID_CREEPER, 0x2A1040, 0xA87CE0, new Item.Properties()));

    /** 虚空苦力怕仆从刷怪蛋 */
    public static final RegistryObject<Item> VOID_CREEPER_SERVANT_SPAWN_EGG =
            ITEMS.register("void_creeper_servant_spawn_egg",
                    () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                            ModEntities.VOID_CREEPER_SERVANT, 0x3A1858, 0x9B7AD8, new Item.Properties()));

    /** 附魔虚空苦力怕仆从刷怪蛋 */
    public static final RegistryObject<Item> ENCHANTED_VOID_CREEPER_SERVANT_SPAWN_EGG =
            ITEMS.register("enchanted_void_creeper_servant_spawn_egg",
                    () -> new net.minecraftforge.common.ForgeSpawnEggItem(
                            ModEntities.ENCHANTED_VOID_CREEPER_SERVANT, 0x2A1040, 0x6EF0E0,
                            new Item.Properties()));

    /** 虚空苦力怕头颅（可摆放的 3D 头） */
    public static final RegistryObject<Item> VOID_CREEPER_HEAD =
            ITEMS.register("void_creeper_head", () -> new net.minecraft.world.item.BlockItem(
                    ModBlocks.VOID_CREEPER_HEAD.get(), new Item.Properties()));

    /** 虚空护身符（基础版：随身携带生效）。 */
    public static final RegistryObject<Item> VOID_AMULET =
            ITEMS.register("void_amulet", () -> new com.goetyarcana.item.VoidAmuletItem(
                    new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> VOID_HELMET =
            ITEMS.register("void_helmet", () -> new com.goetyarcana.item.ArcanaArmorItem(
                    VOID_MATERIAL,
                    net.minecraft.world.item.ArmorItem.Type.HELMET,
                    new Item.Properties().fireResistant(), "void"));

    public static final RegistryObject<Item> VOID_CHESTPLATE =
            ITEMS.register("void_chestplate", () -> new com.goetyarcana.item.ArcanaArmorItem(
                    VOID_MATERIAL,
                    net.minecraft.world.item.ArmorItem.Type.CHESTPLATE,
                    new Item.Properties().fireResistant(), "void"));

    public static final RegistryObject<Item> VOID_LEGGINGS =
            ITEMS.register("void_leggings", () -> new com.goetyarcana.item.ArcanaArmorItem(
                    VOID_MATERIAL,
                    net.minecraft.world.item.ArmorItem.Type.LEGGINGS,
                    new Item.Properties().fireResistant(), "void"));

    public static final RegistryObject<Item> VOID_BOOTS =
            ITEMS.register("void_boots", () -> new com.goetyarcana.item.ArcanaArmorItem(
                    VOID_MATERIAL,
                    net.minecraft.world.item.ArmorItem.Type.BOOTS,
                    new Item.Properties().fireResistant(), "void"));

    public static final RegistryObject<Item> SOUL_HELMET =
            ITEMS.register("soul_helmet", () -> new com.goetyarcana.item.ArcanaArmorItem(
                    SOUL_MATERIAL,
                    net.minecraft.world.item.ArmorItem.Type.HELMET,
                    new Item.Properties().fireResistant(), "soul"));

    public static final RegistryObject<Item> SOUL_CHESTPLATE =
            ITEMS.register("soul_chestplate", () -> new com.goetyarcana.item.ArcanaArmorItem(
                    SOUL_MATERIAL,
                    net.minecraft.world.item.ArmorItem.Type.CHESTPLATE,
                    new Item.Properties().fireResistant(), "soul"));

    public static final RegistryObject<Item> SOUL_LEGGINGS =
            ITEMS.register("soul_leggings", () -> new com.goetyarcana.item.ArcanaArmorItem(
                    SOUL_MATERIAL,
                    net.minecraft.world.item.ArmorItem.Type.LEGGINGS,
                    new Item.Properties().fireResistant(), "soul"));

    public static final RegistryObject<Item> SOUL_BOOTS =
            ITEMS.register("soul_boots", () -> new com.goetyarcana.item.ArcanaArmorItem(
                    SOUL_MATERIAL,
                    net.minecraft.world.item.ArmorItem.Type.BOOTS,
                    new Item.Properties().fireResistant(), "soul"));

    private ModItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}


