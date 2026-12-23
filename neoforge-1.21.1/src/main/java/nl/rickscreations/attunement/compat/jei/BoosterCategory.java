package nl.rickscreations.attunement.compat.jei;

import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.scene.SceneView;

/** Which blocks speed up what. */
final class BoosterCategory extends Page<BoosterPage> {
    static final RecipeType<BoosterPage> TYPE = RecipeType.create(Attunement.ID, "boosters", BoosterPage.class);
    private static final int HEIGHT = 100, INPUTS = 7;

    BoosterCategory(IGuiHelper gui) {
        super(gui, TYPE, new ItemStack(Items.BEACON), "attunement.jei.boosters");
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder b, BoosterPage page, IFocusGroup focus) {
        SceneView view = new SceneView(SCENE, HEIGHT - TOP, List.of(page.scene()), page.centre(), List.of());
        scene(b, view, HEIGHT - TOP, page::text);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder b, BoosterPage page, IFocusGroup focus) {
        slot(b, RecipeIngredientRole.CATALYST, 5, 5).addItemStacks(page.block());
        List<ItemStack> inputs = page.inputs();
        for (int i = 0; i < Math.min(INPUTS, inputs.size()); i++) {
            boolean rest = i == INPUTS - 1 && inputs.size() > INPUTS;
            slot(b, RecipeIngredientRole.INPUT, 57 + i * SLOT, 5)
                    .addItemStacks(rest ? inputs.subList(i, inputs.size()) : List.of(inputs.get(i)));
        }
    }

    @Override
    public void draw(BoosterPage page, IRecipeSlotsView view, GuiGraphics g, double mouseX, double mouseY) {
        arrow.draw(g, 27, 5);
    }
}
