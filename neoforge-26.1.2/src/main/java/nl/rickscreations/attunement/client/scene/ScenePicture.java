package nl.rickscreations.attunement.client.scene;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.util.Mth;
import org.joml.Vector2f;

/** A scene in a screen. The game draws it in a picture of its own and puts that in the screen. */
public record ScenePicture(SceneView view, long time, int x0, int y0, int x1, int y1, float scale)
        implements PictureInPictureRenderState {
    static void add(GuiGraphicsExtractor g, SceneView view, long time) {
        Vector2f from = g.pose().transformPosition(0, 0, new Vector2f()),
                to = g.pose().transformPosition(view.width(), view.height(), new Vector2f());
        int x = Mth.floor(from.x), y = Mth.floor(from.y);
        g.guiRenderState.addPicturesInPictureState(
                new ScenePicture(view, time, x, y, Mth.ceil(to.x), Mth.ceil(to.y), (to.x - from.x) / view.width()));
    }

    @Override
    public ScreenRectangle scissorArea() {
        return null;
    }

    @Override
    public ScreenRectangle bounds() {
        return new ScreenRectangle(x0, y0, x1 - x0, y1 - y0);
    }

    public static final class Painter extends PictureInPictureRenderer<ScenePicture> {
        public Painter(MultiBufferSource.BufferSource buffers) {
            super(buffers);
        }

        @Override
        public Class<ScenePicture> getRenderStateClass() {
            return ScenePicture.class;
        }

        @Override
        protected float getTranslateY(int height, int guiScale) {
            return height / 2f;
        }

        @Override
        protected void renderToTexture(ScenePicture s, PoseStack pose) {
            Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.ITEMS_3D);
            // Closer to the viewer is up here, as in the rest of a screen.
            pose.scale(1, 1, -1);
            s.view.paint(pose, s.time);
        }

        @Override
        protected String getTextureLabel() {
            return "attunement scene";
        }
    }
}
