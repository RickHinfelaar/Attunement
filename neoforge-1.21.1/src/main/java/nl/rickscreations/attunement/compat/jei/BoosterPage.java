package nl.rickscreations.attunement.compat.jei;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import nl.rickscreations.attunement.Texts;
import nl.rickscreations.attunement.client.scene.Looks;
import nl.rickscreations.attunement.core.condition.Conditions;
import nl.rickscreations.attunement.core.rule.Booster;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.core.rule.RuleBook;
import nl.rickscreations.attunement.core.scene.Scene;
import nl.rickscreations.attunement.core.scene.SceneBuilder;

/** A booster and the blocks it speeds up. */
record BoosterPage(
        Booster booster,
        List<ItemStack> block,
        List<ItemStack> inputs,
        List<BlockState> centre,
        Scene scene,
        List<Component> text) {
    static List<BoosterPage> all(RuleBook book) {
        List<BoosterPage> pages = new ArrayList<>();
        for (Booster booster : book.boosters())
            add(
                    pages,
                    booster,
                    book.all().stream()
                            .filter(r -> book.boosters(r).contains(booster))
                            .toList());
        for (Rule rule : book.all()) for (Booster own : rule.ownBoosters) add(pages, own, List.of(rule));
        return pages;
    }

    private static void add(List<BoosterPage> pages, Booster booster, List<Rule> rules) {
        List<ItemStack> block = Stacks.of(booster.block), inputs = new ArrayList<>();
        for (Rule rule : rules)
            for (ItemStack in : Stacks.of(rule.input))
                if (inputs.stream().noneMatch(x -> ItemStack.isSameItem(x, in))) inputs.add(in);
        if (!block.isEmpty() && !inputs.isEmpty())
            pages.add(new BoosterPage(
                    booster,
                    block,
                    inputs,
                    rules.stream()
                            .flatMap(r -> Looks.of(r.input).stream())
                            .distinct()
                            .toList(),
                    SceneBuilder.of(Conditions.ALWAYS, List.of(new SceneBuilder.Wish(booster.need(), null)))
                            .get(0),
                    Texts.details(booster)));
    }
}
