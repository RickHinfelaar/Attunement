package nl.rickscreations.attunement.compat.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import nl.rickscreations.attunement.IdNames;
import nl.rickscreations.attunement.Texts;
import nl.rickscreations.attunement.client.scene.Looks;
import nl.rickscreations.attunement.core.condition.Conditions;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.Text;
import nl.rickscreations.attunement.core.rule.Booster;
import nl.rickscreations.attunement.core.rule.OutputSpec;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.core.rule.RuleBook;
import nl.rickscreations.attunement.core.scene.Scene;
import nl.rickscreations.attunement.core.scene.SceneBuilder;
import nl.rickscreations.attunement.world.States;

/** One rule in one kind of place. A rule with different outputs per dimension or biome gets several pages. */
record RulePage(
        Rule rule,
        List<ItemStack> in,
        List<Result> out,
        List<BlockState> after,
        List<Booster> boosters,
        List<Scene> scenes,
        List<Component> about) {
    /** @param chance in percent, or -1 when it depends on a condition */
    record Result(ItemStack stack, int chance) {}

    static List<RulePage> all(RuleBook book) {
        List<RulePage> pages = new ArrayList<>();
        for (Rule rule : book.all()) {
            List<ItemStack> in = Stacks.of(rule.input);
            if (in.isEmpty()) continue;
            for (Map.Entry<String, List<OutputSpec.Option>> place :
                    rule.output.table().entrySet()) {
                RulePage page = of(rule, in, book.boosters(rule), place.getKey(), place.getValue());
                if (!page.out.isEmpty()) pages.add(page);
            }
        }
        return pages;
    }

    private static RulePage of(
            Rule rule, List<ItemStack> in, List<Booster> boosters, String place, List<OutputSpec.Option> options) {
        double sum = options.stream().mapToDouble(OutputSpec.Option::weight).sum();
        List<Result> out = new ArrayList<>();
        List<Component> text = new ArrayList<>();
        for (OutputSpec.Option o : options) {
            Block block = Stacks.block(o.block());
            boolean always = o.when() == Conditions.ALWAYS;
            if (block.asItem() != Items.AIR)
                out.add(new Result(new ItemStack(block), always ? (int) Math.round(o.weight() / sum * 100) : -1));
            if (!always)
                text.add(Component.translatable(
                        "attunement.rule.output_when",
                        block.getName(),
                        Texts.of(o.when().describe())));
        }
        if (rule.output.by() != null) {
            String key =
                    place.equals("default") ? "attunement.rule.elsewhere" : "attunement.condition." + rule.output.by();
            text.add(Component.translatable(key, IdNames.of(rule.output.by(), place)));
        }
        BlockRef input = States.ref(Looks.of(rule.input).get(0));
        List<BlockState> after = options.stream()
                .map(o -> States.state(o.resolve(input, States.IDS)))
                .filter(s -> s != null)
                .toList();
        return new RulePage(rule, in, out, after, boosters, scenes(rule, boosters), text);
    }

    /** Every way to do it, and at the end the first way once more with everything that makes it faster. */
    private static List<Scene> scenes(Rule rule, List<Booster> boosters) {
        List<Scene> all = new ArrayList<>(SceneBuilder.of(rule.when));
        if (boosters.isEmpty()) return all;
        List<SceneBuilder.Wish> faster = boosters.stream()
                .map(b -> new SceneBuilder.Wish(
                        b.need(), Text.of("attunement.scene.faster", b.block.names(), Texts.number(b.speed))))
                .toList();
        Scene first = SceneBuilder.of(rule.when, faster).get(0);
        List<Text> notes = new ArrayList<>(first.notes());
        notes.add(0, Text.of("attunement.scene.boosters"));
        all.add(new Scene(first.cells(), first.mobs(), notes));
        return all;
    }

    /** Only what the scene does not show already. */
    List<Component> text(Scene scene) {
        List<Component> all = new ArrayList<>(about);
        all.addAll(Texts.details(rule, scene.notes()));
        return all;
    }
}
