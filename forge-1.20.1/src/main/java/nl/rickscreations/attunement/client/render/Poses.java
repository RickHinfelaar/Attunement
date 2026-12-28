package nl.rickscreations.attunement.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Moves a pose on a screen by a whole matrix, and keeps track of which way is up. This version of the game only does the first. */
public final class Poses {
    private Poses() {}

    public static void mul(PoseStack pose, Matrix4f by) {
        pose.mulPoseMatrix(by);
        Matrix3f normal = new Matrix3f(by).invert().transpose();
        // A normal has a length of one, whatever the size of the block.
        normal.scale((float) (1 / Math.cbrt(Math.abs(normal.determinant()))));
        // On a screen up is down, but the light on a screen does not know that here.
        normal.scaleLocal(1, -1, 1);
        pose.last().normal().mul(normal);
    }
}
