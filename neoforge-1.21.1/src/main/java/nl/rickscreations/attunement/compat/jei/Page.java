package nl.rickscreations.attunement.compat.jei;

import java.util.List;
import java.util.function.Supplier;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import nl.rickscreations.attunement.client.scene.SceneView;

/** What both kinds of pages share: slots with a background, a scene, and text next to it. */
abstract class Page<T> implements IRecipeCategory<T> {
    static final int WIDTH = 194, SLOT = 18, TOP = 26, SCENE = 88;
    protected final IDrawable arrow, slot;
    private final RecipeType<T> type;
    private final IDrawable icon;
    private final Component title;

    Page(IGuiHelper gui, RecipeType<T> type, ItemStack icon, String title) {
        this.type = type;
        this.icon = gui.createDrawableItemStack(icon);
        this.title = Component.translatable(title);
        arrow = gui.getRecipeArrow();
        slot = gui.getSlotDrawable();
    }

    @Override
    public RecipeType<T> getRecipeType() {
        return type;
    }

    @Override
    public Component getTitle() {
        return title;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public ResourceLocation getRegistryName(T page) {
        return null;
    }

    protected IRecipeSlotBuilder slot(IRecipeLayoutBuilder b, RecipeIngredientRole role, int x, int y) {
        return b.addSlot(role, x, y).setBackground(slot, -1, -1);
    }

    protected static void tip(IRecipeSlotBuilder slot, Component line) {
        slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(line));
    }

    /** The scene on the left with its text on the right. */
    protected static void scene(IRecipeExtrasBuilder b, SceneView view, int height, Supplier<List<Component>> text) {
        b.addWidget(new SceneWidget(view, 3, TOP));
        b.addInputHandler(new SceneWidget.Input(view, 3, TOP));
        b.addWidget(new TextWidget(text, SCENE + 8, TOP, WIDTH - SCENE - 10, height));
    }
}
