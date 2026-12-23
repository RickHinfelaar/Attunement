package nl.rickscreations.attunement.compat.jei;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.Texts;
import nl.rickscreations.attunement.client.scene.Looks;
import nl.rickscreations.attunement.client.scene.SceneView;
import nl.rickscreations.attunement.core.data.BlockSpec;
import nl.rickscreations.attunement.core.rule.Booster;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.core.scene.Need;
import nl.rickscreations.attunement.core.scene.Thing;

/** What a block turns into, and what it needs for that. */
final class RuleCategory extends Page<RulePage> {
    static final RecipeType<RulePage> TYPE = RecipeType.create(Attunement.ID, "attuning", RulePage.class);
    private static final int HEIGHT = 134, OUT = 57, MAX_OUT = 6, EXTRAS = 10, EXTRA_Y = HEIGHT - 17;

    RuleCategory(IGuiHelper gui) {
        super(gui, TYPE, new ItemStack(Attunement.ATTUNED_STONE_ITEM.get()), "attunement.jei.title");
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder b, RulePage page, IFocusGroup focus) {
        int height = (extras(page).isEmpty() ? HEIGHT : EXTRA_Y - 2) - TOP;
        SceneView view = new SceneView(SCENE, height, page.scenes(), Looks.of(page.rule().input), page.after());
        scene(b, view, height, () -> page.text(view.scene()));
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder b, RulePage page, IFocusGroup focus) {
        slot(b, RecipeIngredientRole.INPUT, 5, 5).addItemStacks(page.in());
        List<RulePage.Result> out = page.out();
        for (int i = 0; i < Math.min(MAX_OUT, out.size()); i++) {
            RulePage.Result result = out.get(i);
            // The last slot cycles through everything that did not get its own.
            boolean rest = i == MAX_OUT - 1 && out.size() > MAX_OUT;
            IRecipeSlotBuilder slot = slot(b, RecipeIngredientRole.OUTPUT, OUT + i * SLOT, 5);
            if (rest) out.subList(i, out.size()).forEach(r -> slot.addItemStack(r.stack()));
            else slot.addItemStack(result.stack());
            if (!rest && result.chance() >= 0 && result.chance() < 100)
                tip(slot, Component.translatable("attunement.jei.chance", result.chance()));
        }
        List<Extra> extras = extras(page);
        for (int i = 0; i < Math.min(EXTRAS, extras.size()); i++) {
            Extra extra = extras.get(i);
            IRecipeSlotBuilder slot = slot(b, extra.role, 5 + i * SLOT, EXTRA_Y);
            extra.fill.accept(slot);
            tip(slot, extra.tip);
        }
    }

    @Override
    public void draw(RulePage page, IRecipeSlotsView view, GuiGraphics g, double mouseX, double mouseY) {
        arrow.draw(g, 27, 5);
    }

    private record Extra(RecipeIngredientRole role, String name, Consumer<IRecipeSlotBuilder> fill, Component tip) {
        static Extra items(RecipeIngredientRole role, List<ItemStack> items, Component tip) {
            String name = items.stream().map(i -> i.getItem().toString()).collect(Collectors.joining(","));
            return new Extra(role, name, s -> s.addItemStacks(items), tip);
        }
    }

    /** Everything besides the block itself: items to feed, blocks and fluids around it, and boosters. */
    private static List<Extra> extras(RulePage page) {
        List<Extra> all = new ArrayList<>();
        for (Rule.Feed feed : page.rule().feed) {
            String key = feed.required() ? "attunement.jei.feed" : "attunement.jei.feed_boost";
            all.add(Extra.items(
                    RecipeIngredientRole.INPUT,
                    Stacks.items(feed.item(), feed.count()),
                    Component.translatable(key, Texts.number(feed.speed()))));
        }
        Component around = Component.translatable("attunement.jei.around");
        for (Need need : new LinkedHashSet<>(page.rule().when.needs())) {
            if (need instanceof Need.Against a) blocks(all, a.spec(), around);
            else if (need instanceof Need.Around a && a.thing() instanceof Thing.Blocks b)
                blocks(all, b.spec(), around);
            else if (need instanceof Need.Around a && a.thing() instanceof Thing.Fluid f) {
                List<Fluid> fluids = Looks.fluids(f.spec());
                if (!fluids.isEmpty())
                    all.add(new Extra(
                            RecipeIngredientRole.CATALYST,
                            f.spec().toString(),
                            s -> fluids.forEach(x -> s.addFluidStack(x, 1000)),
                            around));
            }
        }
        for (Booster booster : page.boosters()) {
            Component tip = Component.translatable("attunement.jei.booster", Texts.number(booster.speed));
            blocks(all, booster.block, tip);
        }
        return all;
    }

    /** One slot for each different set of blocks. A pattern asks for the same ones again and again. */
    private static void blocks(List<Extra> all, BlockSpec spec, Component tip) {
        List<ItemStack> items = Stacks.of(spec);
        if (items.isEmpty()) return;
        Extra extra = Extra.items(RecipeIngredientRole.CATALYST, items, tip);
        if (all.stream().noneMatch(e -> e.name.equals(extra.name) && e.tip.equals(tip))) all.add(extra);
    }
}
