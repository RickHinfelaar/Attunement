package nl.rickscreations.attunement.rules;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.core.data.Ids;
import nl.rickscreations.attunement.core.json.JsonView;
import nl.rickscreations.attunement.core.rule.Rule;

/** Messages for operators about the state of the rules. */
public final class RuleReport {
    private RuleReport() {}

    public static Component summary() {
        RuleStore.Loaded l = RuleStore.loaded();
        MutableComponent m = Component.translatable(
                        "attunement.summary", l.rules.size(), l.badFiles(), l.skipped.size(), l.warnings())
                .withStyle(l.errors() > 0 ? ChatFormatting.RED : ChatFormatting.GRAY);
        if (l.problems.isEmpty()) return m;
        return m.append(" ")
                .append(Component.translatable("attunement.summary.show")
                        .withStyle(s -> s.withColor(ChatFormatting.AQUA)
                                .withUnderlined(true)
                                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/attunement errors"))));
    }

    /** Dimensions are only known once the server runs. A wrong one is a warning: it may come from a mod that is not here. */
    public static void checkDimensions(net.minecraft.server.MinecraftServer server) {
        List<String> dims =
                server.levelKeys().stream().map(k -> k.location().toString()).toList();
        for (Rule r : RuleStore.book().all())
            if (r.source.has("when")
                    && r.source.get("when").isJsonObject()
                    && r.source.getAsJsonObject("when").has("dimension"))
                for (var x : JsonView.list(r.source.getAsJsonObject("when").get("dimension"))) {
                    String d = Ids.full(x.getAsString());
                    if (d.startsWith("#") || x.getAsString().startsWith("#") || dims.contains(d)) continue;
                    String m = "field 'when.dimension': there is no dimension '" + d + "' in this world"
                            + JsonView.hint(d, dims);
                    RuleStore.loaded().problems.add(new RuleStore.Problem(r.id, r.id, m, false));
                    Attunement.LOG.warn("Rule {}: {}", r.id, m);
                }
    }
}
