package com.goetyarcana.compat.jei;

import com.goetyarcana.GoetyArcanaMod;
import com.goetyarcana.registry.ModItems;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * JEI 配方页：「尖啸祭坛 · 月下缝合」。
 */
public class ShriekAltarForgeCategory implements IRecipeCategory<ShriekAltarForgeRecipe> {

    public static final ResourceLocation UID =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "shriek_altar_forge");
    public static final RecipeType<ShriekAltarForgeRecipe> RECIPE_TYPE =
            RecipeType.create(GoetyArcanaMod.MOD_ID, "shriek_altar_forge", ShriekAltarForgeRecipe.class);

    private static final ResourceLocation TEXTURE =
            new ResourceLocation(GoetyArcanaMod.MOD_ID, "textures/gui/jei_shriek_altar_forge.png");

    private static final int WIDTH = 156;
    private static final int HEIGHT = 132;
    private static final int[][] ORGAN_SLOTS = {{9, 13}, {9, 34}, {9, 55}};

    private final IDrawable background;
    private final IDrawable icon;
    private final Component title;

    public ShriekAltarForgeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.drawableBuilder(TEXTURE, 0, 0, WIDTH, HEIGHT)
                .setTextureSize(WIDTH, HEIGHT)
                .build();
        this.icon = guiHelper.createDrawableIngredient(
                VanillaTypes.ITEM_STACK, new ItemStack(ModItems.SHRIEK_ALTAR.get()));
        this.title = Component.translatable("jei.goetyarcana.shriek_altar_forge.title");
    }

    @Override
    public RecipeType<ShriekAltarForgeRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return title;
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ShriekAltarForgeRecipe recipe, IFocusGroup focuses) {
        List<ItemStack> organs = recipe.organs();
        for (int i = 0; i < ORGAN_SLOTS.length && i < organs.size(); i++) {
            builder.addSlot(RecipeIngredientRole.INPUT, ORGAN_SLOTS[i][0], ORGAN_SLOTS[i][1])
                    .addItemStack(organs.get(i));
        }
        builder.addSlot(RecipeIngredientRole.INPUT, 41, 34)
                .addItemStack(recipe.catalyst());
        builder.addSlot(RecipeIngredientRole.OUTPUT, 123, 34)
                .addItemStack(recipe.output());
    }

    @Override
    public void draw(ShriekAltarForgeRecipe recipe, IRecipeSlotsView recipeSlotsView,
                     GuiGraphics guiGraphics, double mouseX, double mouseY) {
        Component hint = recipe.conditionHint();
        if (hint != null) {
            var font = Minecraft.getInstance().font;
            // Keep the condition hint inside the recipe panel: wrap at the panel width, draw
            // centered in the extra lower band added to the background texture.
            var lines = font.getSplitter().splitLines(hint, WIDTH - 12, net.minecraft.network.chat.Style.EMPTY);
            int lineHeight = 10;
            int maxLines = (HEIGHT - 82) / lineHeight;
            for (int i = 0; i < lines.size() && i < maxLines; i++) {
                guiGraphics.drawCenteredString(font, lines.get(i).getString(),
                        WIDTH / 2, 82 + i * lineHeight, 0x76ECFF);
            }
        }
    }
}
