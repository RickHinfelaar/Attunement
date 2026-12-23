package nl.rickscreations.attunement.compat.jei;

import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusFactory;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.client.ClientRules;
import nl.rickscreations.attunement.core.rule.RuleBook;

/** The JEI plugin. Only loaded when JEI is installed. */
@JeiPlugin
public final class JeiPages implements IModPlugin {
    private static IJeiRuntime runtime;
    private static List<RulePage> rules = List.of();
    private static List<BoosterPage> boosters = List.of();

    @Override
    public ResourceLocation getPluginUid() {
        return Attunement.id("jei");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration r) {
        IGuiHelper gui = r.getJeiHelpers().getGuiHelper();
        r.addRecipeCategories(new RuleCategory(gui), new BoosterCategory(gui));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r) {
        r.addRecipeCatalyst(Attunement.ATTUNED_STONE_ITEM.get(), RuleCategory.TYPE);
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
        rules = List.of();
        boosters = List.of();
        ClientRules.onChange = () -> {};
    }

    /** The rules come from the server, before or after JEI starts, so pages are added here and not at registration. */
    @Override
    public void onRuntimeAvailable(IJeiRuntime r) {
        runtime = r;
        ClientRules.onChange = JeiPages::refresh;
        refresh();
    }

    private static void refresh() {
        if (runtime == null) return;
        RuleBook book = ClientRules.book();
        rules = replace(RuleCategory.TYPE, rules, RulePage.all(book));
        boosters = replace(BoosterCategory.TYPE, boosters, BoosterPage.all(book));
    }

    private static <T> List<T> replace(RecipeType<T> type, List<T> old, List<T> now) {
        if (!old.isEmpty()) runtime.getRecipeManager().hideRecipes(type, old);
        if (!now.isEmpty()) runtime.getRecipeManager().addRecipes(type, now);
        return now;
    }

    /** Opens the overview of all rules. */
    public static void showRules() {
        if (runtime != null) runtime.getGuiRuntime().getRecipesGui().showTypes(List.of(RuleCategory.TYPE));
    }

    /** Opens the pages of one rule. */
    public static void showRule(String id) {
        if (runtime == null) return;
        List<RulePage> pages =
                rules.stream().filter(p -> p.rule().id.equals(id)).toList();
        var category = runtime.getRecipeManager().getRecipeCategory(RuleCategory.TYPE);
        if (!pages.isEmpty()) runtime.getRecipesGui().showRecipes(category, pages, List.of());
    }

    /** Opens the overview of all boosters. */
    public static void showBoosters() {
        if (runtime != null) runtime.getGuiRuntime().getRecipesGui().showTypes(List.of(BoosterCategory.TYPE));
    }

    /** Opens everything that makes an item. */
    public static void showRecipesFor(ItemStack stack) {
        if (runtime == null) return;
        IFocusFactory focus = runtime.getJeiHelpers().getFocusFactory();
        runtime.getGuiRuntime()
                .getRecipesGui()
                .show(focus.createFocus(
                        RecipeIngredientRole.OUTPUT, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, stack));
    }
}
