package com.goetyarcana.compat.jei;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.arena.OmniforgeConfig;
import com.goetyarcana.registry.ModCreativeTabs;
import com.goetyarcana.registry.ModItems;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Goety Arcana 可选 JEI 软依赖插件（未安装 JEI 时 Forge 不会加载本类，零运行时强依赖）。
 */
@JeiPlugin
public class GoetyArcanaJeiPlugin implements IModPlugin {
    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        if (OmniforgeConfig.HIDE_EMPOWERED_RELICS.get()) {
            jeiRuntime.getIngredientManager().removeIngredientsAtRuntime(
                    VanillaTypes.ITEM_STACK, ModCreativeTabs.empoweredRelics());
        }
    }


    private static final ResourceLocation PLUGIN_UID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(
                new ShriekAltarForgeCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        ShriekAltarForgeRecipe shriekmawForge = new ShriekAltarForgeRecipe(
                List.of(
                        new ItemStack(ModItems.WRAITH_VOCAL_SAC.get()),
                        new ItemStack(ModItems.LANTERN_SOUL_RIBS.get()),
                        new ItemStack(ModItems.STALKER_VOID_MAW.get())
                ),
                new ItemStack(ModItems.AMALGAM_HEART.get()),
                new ItemStack(ModItems.SHRIEKMAW.get()),
                Component.translatable("jei.goetyarcana.shriek_altar_forge.hint")
        );
        registration.addRecipes(ShriekAltarForgeCategory.RECIPE_TYPE, List.of(shriekmawForge));

        registration.addIngredientInfo(
                new ItemStack(ModItems.SHRIEKMAW.get()),
                VanillaTypes.ITEM_STACK,
                Component.translatable("jei.goetyarcana.shriekmaw.info")
        );
        registration.addIngredientInfo(
                List.of(
                        new ItemStack(ModItems.WRAITH_VOCAL_SAC.get()),
                        new ItemStack(ModItems.LANTERN_SOUL_RIBS.get()),
                        new ItemStack(ModItems.STALKER_VOID_MAW.get()),
                        new ItemStack(ModItems.AMALGAM_HEART.get())
                ),
                VanillaTypes.ITEM_STACK,
                Component.translatable("jei.goetyarcana.shriek_organs.info")
        );
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(
                new ItemStack(ModItems.SHRIEK_ALTAR.get()),
                ShriekAltarForgeCategory.RECIPE_TYPE);
        registration.addRecipeCatalyst(
                new ItemStack(ModItems.SHRIEK_PILLAR.get()),
                ShriekAltarForgeCategory.RECIPE_TYPE);
        registration.addRecipeCatalyst(
                new ItemStack(ModItems.SHRIEK_BRAZIER.get()),
                ShriekAltarForgeCategory.RECIPE_TYPE);
    }
}
