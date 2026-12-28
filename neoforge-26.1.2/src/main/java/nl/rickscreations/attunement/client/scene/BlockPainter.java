package nl.rickscreations.attunement.client.scene;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import nl.rickscreations.attunement.Attunement;
import org.joml.Quaternionf;

/**
 * Draws blocks of a scene on a screen: models, fluids and block entities. What fails or has nothing to draw becomes its
 * item, and is written to the log once.
 */
public final class BlockPainter {
    private static final int LIGHT = LightCoordsUtil.FULL_BRIGHT;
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
        Minecraft mc = Minecraft.getInstance();
        int[] count = {0};
        // A see-through block in front would otherwise show holes behind it.
        new ModelBlockRenderer(mc.options.ambientOcclusion().get(), false, mc.getBlockColors())
                .tesselateBlock(
                        (x, y, z, quad, look) -> {
                            count[0]++;
                            if (alpha < 1) look.multiplyColor(ARGB.white(alpha));
                            pose.pushPose();
                            pose.translate(x, y, z);
                            buffers.getBuffer(onScreen(quad.materialInfo().layer(), alpha))
                                    .putBakedQuad(pose.last(), quad, look);
                            pose.popPose();
                        },
                        0,
                        0,
                        0,
                        level,
                        pos,
                        state,
                        mc.getModelManager().getBlockStateModelSet().get(state),
                        state.getSeed(pos));
        return count[0];
    }

    private static RenderType onScreen(ChunkSectionLayer layer, float alpha) {
        return alpha < 1 || layer == ChunkSectionLayer.TRANSLUCENT
                ? RenderTypes.translucentMovingBlock()
                : layer == ChunkSectionLayer.SOLID ? RenderTypes.solidMovingBlock() : RenderTypes.cutoutMovingBlock();
    }

    private static int fluid(SceneLevel level, BlockPos pos, BlockState state, PoseStack pose, float alpha) {
        if (state.getFluidState().isEmpty()) return 0;
        pose.pushPose();
        // The game counts fluids within a chunk section of 16 blocks.
        pose.translate(-(pos.getX() & 15), -(pos.getY() & 15), -(pos.getZ() & 15));
        Placed out = new Placed(buffers.getBuffer(RenderTypes.translucentMovingBlock()), pose.last(), alpha);
        new FluidRenderer(Minecraft.getInstance().getModelManager().getFluidStateModelSet())
                .tesselate(level, pos, layer -> out, state, state.getFluidState());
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
        BlockEntityRenderer<BlockEntity, BlockEntityRenderState> renderer =
                mc.getBlockEntityRenderDispatcher().getRenderer(entity);
        if (renderer == null) return 0;
        if (entity.getLevel() != mc.level) entity.setLevel(mc.level);
        BlockEntityRenderState look = renderer.createRenderState();
        renderer.extractRenderState(entity, look, 0, Vec3.ZERO, null);
        look.lightCoords = LIGHT;
        int[] count = {0};
        renderer.submit(look, pose, counting(SubmitNodeCollector.class, collector(), count), new CameraRenderState());
        paintCollected();
        return count[0];
    }

    /** Counts everything that is handed in, to know if a block draws something by itself. */
    @SuppressWarnings("unchecked")
    private static <T extends OrderedSubmitNodeCollector> T counting(Class<T> type, T to, int[] count) {
        return (T) Proxy.newProxyInstance(BlockPainter.class.getClassLoader(), new Class<?>[] {type}, (p, m, args) -> {
            try {
                if (m.getName().startsWith("submit")) count[0]++;
                Object result = m.invoke(to, args);
                return result instanceof OrderedSubmitNodeCollector c
                                && m.getName().equals("order")
                        ? counting(OrderedSubmitNodeCollector.class, c, count)
                        : result;
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }

    private static SubmitNodeCollector collector() {
        return Minecraft.getInstance().gameRenderer.getFeatureRenderDispatcher().getSubmitNodeStorage();
    }

    private static void paintCollected() {
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.getFeatureRenderDispatcher().renderAllFeatures();
        mc.renderBuffers().bufferSource().endBatch();
    }

    /** @param upright towards the viewer, for what always faces them */
    static void mob(EntityRenderDispatcher renderer, Entity mob, PoseStack pose, Quaternionf upright) {
        EntityRenderState look = renderer.extractEntity(mob, 1);
        look.lightCoords = LIGHT;
        look.shadowPieces.clear();
        CameraRenderState camera = new CameraRenderState();
        camera.orientation = new Quaternionf(upright);
        renderer.submit(look, camera, 0, 0, 0, pose, collector());
        paintCollected();
    }

    private static void item(BlockState state, PoseStack pose, Quaternionf toCamera) {
        ItemStack stack = new ItemStack(state.getBlock());
        if (stack.isEmpty()) return;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(toCamera);
        try {
            Minecraft mc = Minecraft.getInstance();
            ItemStackRenderState look = new ItemStackRenderState();
            mc.getItemModelResolver().updateForTopItem(look, stack, ItemDisplayContext.GUI, mc.level, null, 0);
            look.submit(pose, collector(), LIGHT, OverlayTexture.NO_OVERLAY, 0);
            paintCollected();
        } catch (RuntimeException | LinkageError e) {
            restart();
        }
        pose.popPose();
    }
}
