package com.goetyarcana.registry;

import com.goetyarcana.GoetyArcanaMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 本模组自己的创造模式标签页。
 *
 * <p>以后每新增一个物品，记得同时加进 {@code displayItems}，
 * 这样新标签页始终收纳全部模组物品。</p>
 */
public final class ModCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, GoetyArcanaMod.MOD_ID);

    public static final RegistryObject<CreativeModeTab> MAIN =
            CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.goetyarcana"))
                    .icon(() -> new ItemStack(ModItems.VOID_SCYTHE.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.VOID_SCYTHE.get());
                        output.accept(ModItems.VOID_CROSSBOW.get());
                        output.accept(ModItems.SOUL_BOW.get());
                        output.accept(ModItems.VOID_CROSSBOW_BOLT.get());
                        output.accept(ModItems.SOUL_BURST_FOCUS.get());
                        output.accept(ModItems.BRIMSTONE_RAIN_FOCUS.get());
                        output.accept(ModItems.BRAMBLE_BIND_FOCUS.get());
                        output.accept(ModItems.VOID_RUPTURE_FOCUS.get());
                        output.accept(ModItems.VOID_SHARD.get());
        output.accept(ModItems.SHRIEKMAW.get());
        output.accept(ModItems.RESONANT_SHRIEK_FOCUS.get());
        output.accept(ModItems.NIGHTQUELL_WARD.get());
        output.accept(ModItems.RIME_CALLER.get());
        output.accept(ModItems.RIMECASTER_CORE.get());
        output.accept(ModItems.RIMEFALL_FOCUS.get());
        output.accept(ModItems.RIMECASTER_STAFF.get());
        output.accept(ModItems.EVERWINTER_PENDANT.get());
        output.accept(ModItems.AMALGAM_HEART.get());
        output.accept(ModItems.WRAITH_VOCAL_SAC.get());
        output.accept(ModItems.LANTERN_SOUL_RIBS.get());
        output.accept(ModItems.STALKER_VOID_MAW.get());
        output.accept(ModItems.SHRIEK_WRAITH_SPAWN_EGG.get());
        output.accept(ModItems.SHRIEK_LANTERNBEARER_SPAWN_EGG.get());
        output.accept(ModItems.RIFT_STALKER_SPAWN_EGG.get());
        output.accept(ModItems.SOUL_RIFT_STONE.get());
        output.accept(ModItems.SOUL_RIFT_KEYSTONE.get());
        output.accept(ModItems.DREAM_ATLAS.get());

        output.accept(ModItems.DREAM_STONE.get());
        output.accept(ModItems.DREAM_TURF.get());
        output.accept(ModItems.DREAM_LOG.get());
        output.accept(ModItems.DREAM_LEAVES.get());
        output.accept(ModItems.DREAM_TILE.get());
        output.accept(ModItems.DREAM_BLOOM.get());
        output.accept(ModItems.DREAM_GAZER_SPAWN_EGG.get());
        output.accept(ModItems.SOUL_TRICKSTER_SPAWN_EGG.get());
        output.accept(ModItems.MOSS_FAWN_SPAWN_EGG.get());
        output.accept(ModItems.LUNAR_HARE_SPAWN_EGG.get());
        output.accept(ModItems.LUNAR_SNAIL_SPAWN_EGG.get());
        output.accept(ModItems.DREAM_JELLY_SPAWN_EGG.get());
        output.accept(ModItems.DREAM_MANTA_SPAWN_EGG.get());
        output.accept(ModItems.SOUL_RIFT_KEY.get());
        output.accept(ModItems.SOUL_WAYFINDER.get());
        output.accept(ModItems.OMNIFORGE_RITE_SIGIL.get());
        output.accept(ModItems.UNWOVEN_STAFF.get());
        output.accept(ModItems.OMNIFORGE_STAFF.get());
        output.accept(ModItems.USURPER_STAFF.get());
        output.accept(ModItems.OMNIFORGE_LAW_BLOCK.get());
        output.accept(ModItems.OMNIFORGE_HALO_PILLAR.get());
        output.accept(ModItems.OMNIFORGE_STAR_BRAZIER.get());
        output.accept(ModItems.OMNIFORGE_EDICT_FOCUS.get());
        output.accept(ModItems.OMNIFORGE_ROBE.get());
        output.accept(ModItems.CORONATION_ROBE.get());
        output.accept(ModItems.FINAL_EDICT_FOCUS.get());
        output.accept(ModItems.STAR_ABYSS_TROPHY.get());
        output.accept(ModItems.OMNIFORGE_RESONANCE_CHARM.get());
        output.accept(ModItems.USURPER_SEAL.get());
        output.accept(ModItems.EMPOWERED_OMNIFORGE_SIGIL.get());
        output.accept(ModItems.SHRIEK_ALTAR.get());
        output.accept(ModItems.SHRIEK_PILLAR.get());
        output.accept(ModItems.SHRIEK_BRAZIER.get());
        output.accept(ModItems.BLIGHTED_HEART.get());
        output.accept(ModItems.SANCTIFIED_HEART.get());
                        output.accept(ModItems.VOID_CREEPER_HEAD.get());

                        output.accept(ModItems.VOID_HELMET.get());

                        output.accept(ModItems.VOID_CHESTPLATE.get());

                        output.accept(ModItems.VOID_LEGGINGS.get());

                        output.accept(ModItems.VOID_BOOTS.get());

                        output.accept(ModItems.SOUL_HELMET.get());

                        output.accept(ModItems.SOUL_CHESTPLATE.get());

                        output.accept(ModItems.SOUL_LEGGINGS.get());

                        output.accept(ModItems.SOUL_BOOTS.get());
                        output.accept(ModItems.VOID_ALLOY_INGOT.get());
                        output.accept(ModItems.SOUL_IRON_INGOT.get());
                        output.accept(ModItems.VOID_AMULET.get());
                        output.accept(ModItems.VOID_HELMET.get());
                        output.accept(ModItems.VOID_CHESTPLATE.get());
                        output.accept(ModItems.VOID_LEGGINGS.get());
                        output.accept(ModItems.VOID_BOOTS.get());
                        output.accept(ModItems.SOUL_HELMET.get());
                        output.accept(ModItems.SOUL_CHESTPLATE.get());
                        output.accept(ModItems.SOUL_LEGGINGS.get());
                        output.accept(ModItems.SOUL_BOOTS.get());
                        output.accept(ModItems.VOID_ALLOY_INGOT.get());
                        output.accept(ModItems.SOUL_IRON_INGOT.get());
                        output.accept(ModItems.VOID_CREEPER_SPAWN_EGG.get());
                        output.accept(ModItems.VOID_CREEPER_SERVANT_SPAWN_EGG.get());
                        output.accept(ModItems.ENCHANTED_VOID_CREEPER_SERVANT_SPAWN_EGG.get());
                    })
                    .build());

    private ModCreativeTabs() {
    }

    public static void register(IEventBus modBus) {
        CREATIVE_TABS.register(modBus);
    }
}


