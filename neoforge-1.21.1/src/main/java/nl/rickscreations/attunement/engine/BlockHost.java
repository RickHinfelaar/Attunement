package nl.rickscreations.attunement.engine;

import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import nl.rickscreations.attunement.Attunement;
import nl.rickscreations.attunement.api.AttunementEvent;
import nl.rickscreations.attunement.config.CommonConfig;
import nl.rickscreations.attunement.core.charge.Charge;
import nl.rickscreations.attunement.core.charge.ChargeHost;
import nl.rickscreations.attunement.core.charge.ChargeMachine;
import nl.rickscreations.attunement.core.charge.Placement;
import nl.rickscreations.attunement.core.condition.WorldView;
import nl.rickscreations.attunement.core.data.BlockRef;
import nl.rickscreations.attunement.core.data.Dir;
import nl.rickscreations.attunement.core.data.IdCheck;
import nl.rickscreations.attunement.core.data.IdSpec;
import nl.rickscreations.attunement.core.look.Effects;
import nl.rickscreations.attunement.core.rule.Rule;
import nl.rickscreations.attunement.core.rule.RuleBook;
import nl.rickscreations.attunement.event.Permission;
import nl.rickscreations.attunement.rules.RuleStore;
import nl.rickscreations.attunement.world.BlockView;
import nl.rickscreations.attunement.world.Items;
import nl.rickscreations.attunement.world.States;

/** One charging block. Everything the state machine does to the world goes through here. */
public final class BlockHost extends BlockView implements ChargeHost {
    final LevelCharges charges;
    /** Null when only used to look around. */
    final Charge charge;

    public BlockHost(LevelCharges charges, BlockPos pos, Placement placement, Charge charge) {
        super(charges.level, pos, placement);
        this.charges = charges;
        this.charge = charge;
    }

    @Override
    public WorldView view() {
        return this;
    }

    @Override
    public RuleBook rules() {
        return RuleStore.book();
    }

    @Override
    public IdCheck blocks() {
        return States.IDS;
    }

    @Override
    public double random() {
        return level.random.nextDouble();
    }

    @Override
    public BlockRef current() {
        return block(0, 0, 0);
    }

    @Override
    public boolean setBlock(BlockRef to) {
        BlockState s = States.state(to);
        if (s == null || !level.isInWorldBounds(pos)) return false;
        return charges.quietly(() -> {
            if (!level.getBlockState(pos).is(s.getBlock())) keepContents(pos);
            level.setBlock(pos, s, Block.UPDATE_ALL);
            return level.getBlockState(pos).is(s.getBlock());
        });
    }

    /** Most blocks drop what is in them when they are replaced. A shulker box would take it along. */
    private void keepContents(BlockPos at) {
        if (level.getBlockEntity(at) instanceof ShulkerBoxBlockEntity box) Containers.dropContents(level, at, box);
    }

    @Override
    public int takeDropped(IdSpec item, int max) {
        int taken = 0;
        for (ItemEntity e : level.getEntitiesOfClass(
                ItemEntity.class, new AABB(pos).inflate(0.3), x -> x.isAlive() && Items.matches(x.getItem(), item))) {
            if (taken >= max) break;
            int n = Math.min(max - taken, e.getItem().getCount());
            ItemStack left = e.getItem().copy(), rest = left.getCraftingRemainingItem();
            left.shrink(n);
            if (left.isEmpty()) e.discard();
            else e.setItem(left);
            if (!rest.isEmpty()) Block.popResource(level, pos.above(), rest.copyWithCount(n));
            taken += n;
        }
        if (taken > 0) charges.unsaved(pos);
        return taken;
    }

    @Override
    public void changed(Charge c) {
        charges.sync(pos);
    }

    @Override
    public void finished(Charge c, Rule r) {
        charges.syncFinished(pos);
        NeoForge.EVENT_BUS.post(new AttunementEvent.Finish(level, pos, r.id, uuid(), level.getBlockState(pos)));
        Attunement.debug("{} finished at {} in {}", r.id, pos.toShortString(), dimension());
    }

    /** Counting is done once per tick at most, however many blocks want to start. */
    @Override
    public boolean mayStart(Charge c, Rule r) {
        ChunkCharges chunk = charges.chunkOf(pos);
        Tally here = chunk == null ? new Tally() : charges.tally(chunk);
        if (here.all >= CommonConfig.MAX_PER_CHUNK.get()
                || r.limits.perChunk() > 0 && here.get(r.id) >= r.limits.perChunk()) return false;
        int cap = CommonConfig.MAX_PER_PLAYER.get();
        String player = placement.player();
        boolean counted = player != null && (cap > 0 || r.limits.perPlayer() > 0);
        Tally all = counted ? charges.tally() : null;
        if (counted
                && (cap > 0 && all.ofPlayer(player) >= cap
                        || r.limits.perPlayer() > 0 && all.get(r.id + "|" + player) >= r.limits.perPlayer()))
            return false;
        if (r.limits.countsUses()) {
            UseCounts u = charges.uses();
            String key = useKey(r, placement);
            // Blocks that are already charging count too, or a whole row could start before the first one is done.
            int running = u.running(key);
            if (r.limits.maxUses() > 0 && u.uses(key) + running >= r.limits.maxUses()
                    || r.limits.cooldown() > 0 && running > 0) return false;
            if (r.limits.cooldown() > 0
                    && level.getServer().overworld().getGameTime() - u.last(key) < r.limits.cooldown()) return false;
        }
        if (NeoForge.EVENT_BUS
                .post(new AttunementEvent.Start(level, pos, r.id, uuid()))
                .isCanceled()) return false;
        here.add(r.id, player);
        if (all != null) all.add(r.id, player);
        if (r.limits.countsUses()) charges.uses().hold(dimension(), pos.asLong(), useKey(r, placement));
        Attunement.debug("{} started at {} in {}", r.id, pos.toShortString(), dimension());
        return true;
    }

    private UUID uuid() {
        return placement.player() == null ? null : UUID.fromString(placement.player());
    }

    static String useKey(Rule r, Placement placement) {
        return r.limits.scope().equals("player") ? r.id + "|" + placement.player() : r.id;
    }

    @Override
    public void used(Charge c, Rule r) {
        if (r.limits.countsUses())
            charges.uses()
                    .use(useKey(r, placement), level.getServer().overworld().getGameTime());
    }

    @Override
    public double globalSpeed() {
        return charges.speed();
    }

    @Override
    public double maxBoost() {
        return CommonConfig.MAX_BOOST.get();
    }

    @Override
    public int checkInterval() {
        return CommonConfig.CHECK_INTERVAL.getAsInt();
    }

    @Override
    public int longStep(Rule r) {
        // Blocks that give light need an update now and then.
        if (r.effects.light() > 0) return checkInterval();
        for (Rule.Stage s : r.stages) if (s.effects().light() > 0) return checkInterval();
        return ChargeMachine.SLEEP;
    }

    @Override
    public double randomTickChance() {
        return level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING) / 4096.0;
    }

    @Override
    public void ruleFailed(Rule r, Throwable t) {
        Attunement.LOG.error(
                "Rule {} failed at {} in {} and is switched off until the next /reload",
                r.id,
                pos.toShortString(),
                dimension(),
                t);
        RuleStore.loaded()
                .problems
                .add(new RuleStore.Problem("while running at " + pos.toShortString(), r.id, String.valueOf(t), true));
    }

    // ---- actions ----

    @Override
    public void drop(String item, int count) {
        Items.drop(level, pos, item, count);
    }

    @Override
    public void xp(int amount) {
        ExperienceOrb.award(level, Vec3.atCenterOf(pos).add(0, 0.6, 0), amount);
    }

    private CommandSourceStack source() {
        return new CommandSourceStack(
                        CommandSource.NULL,
                        Vec3.atCenterOf(pos),
                        Vec2.ZERO,
                        level,
                        2,
                        Attunement.ID,
                        Component.literal("Attunement"),
                        level.getServer(),
                        null)
                .withSuppressedOutput();
    }

    @Override
    public void function(String id) {
        var f = level.getServer().getFunctions().get(ResourceLocation.parse(id));
        if (f.isPresent()) level.getServer().getFunctions().execute(f.get(), source());
        else
            Attunement.LOG.warn(
                    "Rule {} wants to run the function {}, which does not exist",
                    charge == null ? "?" : charge.rule,
                    id);
    }

    @Override
    public void command(String c) {
        level.getServer().getCommands().performPrefixedCommand(source(), c);
    }

    @Override
    public void play(Effects.Sound s) {
        float volume = (float) (s.volume() * CommonConfig.SOUND_VOLUME.get());
        if (volume <= 0 || !charges.maySound()) return;
        ResourceLocation id = ResourceLocation.parse(s.id());
        BuiltInRegistries.SOUND_EVENT
                .getHolder(id)
                .ifPresent(h -> level.playSound(null, pos, h.value(), SoundSource.BLOCKS, volume, (float) s.pitch()));
    }

    @Override
    public void effect(String id, int ticks, int lvl, double radius) {
        Holder<net.minecraft.world.effect.MobEffect> e = BuiltInRegistries.MOB_EFFECT
                .getHolder(ResourceLocation.parse(id))
                .orElse(null);
        if (e != null)
            for (ServerPlayer p : level.players())
                if (p.distanceToSqr(Vec3.atCenterOf(pos)) <= radius * radius)
                    p.addEffect(new MobEffectInstance(e, ticks, lvl - 1));
    }

    @Override
    public void setNeighbor(Dir side, BlockRef to) {
        BlockState s = States.state(to);
        BlockPos p = pos.offset(side.dx, side.dy, side.dz);
        if (s == null || !level.isInWorldBounds(p) || !level.isLoaded(p) || !Permission.mayChange(level, p, placement))
            return;
        keepContents(p);
        level.setBlock(p, s, Block.UPDATE_ALL);
    }

    @Override
    public void spread(int radius, int max, int generations) {
        Spread.from(this, radius, max, generations);
    }
}
