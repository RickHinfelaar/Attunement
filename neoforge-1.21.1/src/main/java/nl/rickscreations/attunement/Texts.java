package nl.rickscreations.attunement;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import nl.rickscreations.attunement.core.action.Action;
import nl.rickscreations.attunement.core.condition.Condition;
import nl.rickscreations.attunement.core.condition.Conditions;
import nl.rickscreations.attunement.core.data.Names;
import nl.rickscreations.attunement.core.data.Text;
import nl.rickscreations.attunement.core.rule.Booster;
import nl.rickscreations.attunement.core.rule.Rule;

/** Turns rules into readable text for commands and JEI. */
public final class Texts {
    private Texts() {}

    public static MutableComponent of(Text t) {
        Object[] args = new Object[t.args().length];
        for (int i = 0; i < args.length; i++) args[i] = argument(t.args()[i]);
        return Component.translatable(t.key(), args);
    }

    private static Object argument(Object o) {
        return switch (o) {
            case Text text -> of(text);
            case Names names -> IdNames.of(names);
            case Number n -> n;
            default -> String.valueOf(o);
        };
    }

    /** 45 seconds, 1 second, 3 min 20 s. */
    public static MutableComponent time(int ticks) {
        if (ticks >= 2400)
            return ticks / 20 % 60 == 0
                    ? Component.translatable("attunement.time.minutes", ticks / 1200)
                    : Component.translatable("attunement.time.long", ticks / 1200, ticks / 20 % 60);
        return ticks == 20
                ? Component.translatable("attunement.time.second")
                : Component.translatable("attunement.time.seconds", number(ticks / 20.0));
    }

    private static MutableComponent line(String key, Object... a) {
        return Component.translatable("attunement.rule." + key, a);
    }

    /** Everything a player needs to know, one line each. */
    public static List<Component> details(Rule r) {
        return details(
                r,
                r.when instanceof Conditions.All a
                        ? a.parts().stream().map(Condition::describe).toList()
                        : List.of(r.when.describe()));
    }

    /** @param needs what to say about where it has to stand */
    public static List<Component> details(Rule r, List<Text> needs) {
        List<Component> l = new ArrayList<>();
        l.add(r.randomTick ? line("random", r.randomSteps) : line("duration", time(r.duration)));
        needs.forEach(t -> l.add(of(t)));
        for (Rule.Feed f : r.feed) {
            Component item = IdNames.of(f.item().names("item"));
            l.add(
                    f.required()
                            ? line("feed", f.count(), item)
                            : line("boost", f.count(), item, number(f.speed()), time(f.ticks())));
        }
        r.multipliers.forEach(
                m -> l.add(line("speed", number(m.multiply()), of(m.when().describe()))));
        if (!r.when.equals(Conditions.ALWAYS) && !r.interrupted.equals("pause")) l.add(line(r.interrupted));
        for (Booster b : r.ownBoosters) l.add(line("booster", IdNames.of(b.block.names()), number(b.speed)));
        if (r.fail != null) l.add(line("fail", Math.round(r.fail.chance() * 100)));
        if (r.after.mode().equals("revert")) l.add(line("revert", time(r.after.delay())));
        if (r.after.mode().equals("chain")) l.add(line("chain"));
        if (r.limits.maxUses() > 0) l.add(line("max_uses." + r.limits.scope(), r.limits.maxUses()));
        if (r.limits.cooldown() > 0) l.add(line("cooldown", time(r.limits.cooldown())));
        if (r.limits.perChunk() > 0) l.add(line("per_chunk", r.limits.perChunk()));
        if (r.limits.perPlayer() > 0) l.add(line("per_player", r.limits.perPlayer()));
        if (!r.playerPlacedOnly) l.add(line("natural"));
        else if (r.machines)
            l.add(line("machines")
                    .withStyle(
                            s -> s.withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, line("machines.more")))));
        else if (!r.fakePlayers) l.add(line("players_only"));
        if (r.protect.equals("all")) l.add(line("protected"));
        for (Action a : r.onFinish) l.add(of(a.describe()));
        return l;
    }

    public static List<Component> details(Booster b) {
        List<Component> l = new ArrayList<>();
        l.add(line("booster.speed", number(b.speed)));
        l.add(line("booster." + b.stacking, b.max, number(b.total(b.max))));
        l.add(
                b.distance > 1
                        ? line("booster.distance", b.distance)
                        : b.sideNames.equals(List.of("any"))
                                ? line("booster.touching")
                                : line("booster.touching.side", IdNames.of(new Names("side", b.sideNames))));
        if (b.when instanceof Conditions.All a) a.parts().forEach(c -> l.add(of(c.describe())));
        return l;
    }

    /** Without a useless ".0". */
    public static String number(double n) {
        return n == Math.rint(n) ? String.valueOf((long) n) : String.valueOf(Math.round(n * 100) / 100.0);
    }
}
