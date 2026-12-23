package nl.rickscreations.attunement.client.scene;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import nl.rickscreations.attunement.Attunement;
import org.joml.Quaternionf;

/**
 * Draws blocks of a scene on a screen: models, fluids and block entities. What fails or has nothing to draw becomes its
 * item, and is written to the log once.
 */
public final class BlockPainter {
    private static final int LIGHT = LightTexture.FULL_BRIGHT;
    /** Far below any world, so nothing that looks around itself finds the real one. */
    private static final int FAR_DOWN = -10_000;

    private static final Set<BlockState> AS_ITEM = new HashSet<>();
    private static final Map<BlockState, Optional<BlockEntity>> ENTITIES = new HashMap<>();
    private static MultiBufferSource.BufferSource buffers = fresh();

    private BlockPainter() {}

    private static MultiBufferSource.BufferSource fresh() {
        return MultiBufferSource.immediate(new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE));
    }

    public static void clear() {
        AS_ITEM.clear();
        ENTITIES.clear();
    }

    /** Blocks that are shown as an item. */
    static Set<BlockState> asItem() {
        return AS_ITEM;
    }

    static MultiBufferSource.BufferSource buffers() {
        return buffers;
    }

    /** After an error a buffer can hold half a corner, which would make the next one fail as well. */
    static void restart() {
        buffers = fresh();
    }

    /** The block and its fluid. The pose is that of the block's corner. */
    static void draw(
            SceneLevel level, BlockPos pos, BlockState state, PoseStack pose, float alpha, Quaternionf toCamera) {
        if (state.isAir() || alpha <= 0) return;
        if (!AS_ITEM.contains(state)) {
            try {
                if (model(level, pos, state, pose, alpha)
                                + fluid(level, pos, state, pose, alpha)
                                + entity(level, state, pose)
                        > 0) return;
                fallback(state, null);
            } catch (RuntimeException | LinkageError e) {
                restart();
                fallback(state, e);
            }
        }
        item(state, pose, toCamera);
    }

    private static void fallback(BlockState state, Throwable why) {
        AS_ITEM.add(state);
        String text = "Cannot show {} in a recipe scene{}, using its item instead";
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if (why == null) Attunement.LOG.info(text, id, ": it draws nothing by itself");
        else Attunement.LOG.warn(text, id, "", why);
    }

    private static int model(SceneLevel level, BlockPos pos, BlockState state, PoseStack pose, float alpha) {
        if (state.getRenderShape() != RenderShape.MODEL) return 0;
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        BakedModel model = blocks.getBlockModel(state);
        ModelData data = model.getModelData(level, pos, state, ModelData.EMPTY);
        long seed = state.getSeed(pos);
        int count = 0;
        for (RenderType layer : model.getRenderTypes(state, RandomSource.create(seed), data)) {
            Placed out = new Placed(buffers.getBuffer(onScreen(layer, alpha)), null, alpha);
            blocks.getModelRenderer()
                    .tesselateBlock(
                            level,
                            model,
                            state,
                            pos,
                            pose,
                            out,
                            // A see-through block in front would otherwise show holes behind it.
                            false,
                            RandomSource.create(seed),
                            seed,
                            OverlayTexture.NO_OVERLAY,
                            data,
                            layer);
            count += out.count;
        }
        return count;
    }

    private static RenderType onScreen(RenderType layer, float alpha) {
        return alpha < 1 || layer == RenderType.translucent() || layer == RenderType.tripwire()
                ? SceneType.GLASS
                : layer == RenderType.solid() ? RenderType.solid() : RenderType.cutout();
    }

    private static int fluid(SceneLevel level, BlockPos pos, BlockState state, PoseStack pose, float alpha) {
        if (state.getFluidState().isEmpty()) return 0;
        pose.pushPose();
        // The game counts fluids within a chunk section of 16 blocks.
        pose.translate(-(pos.getX() & 15), -(pos.getY() & 15), -(pos.getZ() & 15));
        VertexConsumer to = buffers.getBuffer(SceneType.GLASS);
        Placed out = new Placed(to, pose.last(), alpha);
        Minecraft.getInstance().getBlockRenderer().renderLiquid(pos, level, out, state, state.getFluidState());
        pose.popPose();
        return out.count;
    }

    private static int entity(SceneLevel level, BlockState state, PoseStack pose) {
        if (!(state.getBlock() instanceof EntityBlock block)) return 0;
        Minecraft mc = Minecraft.getInstance();
        BlockEntity entity = ENTITIES.computeIfAbsent(
                        state, s -> Optional.ofNullable(block.newBlockEntity(new BlockPos(0, FAR_DOWN, 0), s)))
                .orElse(null);
        if (entity == null) return 0;
        var renderer = mc.getBlockEntityRenderDispatcher().getRenderer(entity);
        if (renderer == null) return 0;
        if (entity.getLevel() != mc.level) entity.setLevel(mc.level);
        int[] count = {0};
        MultiBufferSource counting = type -> {
            count[0]++;
            return buffers.getBuffer(type);
        };
        PoseStack own = new PoseStack();
        // Also works out which way is up, for the light on it.
        own.mulPose(pose.last().pose());
        renderer.render(entity, 0, own, counting, LIGHT, OverlayTexture.NO_OVERLAY);
        return count[0];
    }

    private static void item(BlockState state, PoseStack pose, Quaternionf toCamera) {
        ItemStack stack = new ItemStack(state.getBlock());
        if (stack.isEmpty()) return;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(toCamera);
        try {
            Minecraft mc = Minecraft.getInstance();
            mc.getItemRenderer()
                    .renderStatic(
                            stack,
                            ItemDisplayContext.GUI,
                            LIGHT,
                            OverlayTexture.NO_OVERLAY,
                            pose,
                            buffers,
                            mc.level,
                            0);
        } catch (RuntimeException | LinkageError e) {
            restart();
        }
        pose.popPose();
    }
}
