package nl.rickscreations.attunement.compat.jei;

import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.inputs.IJeiInputHandler;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import nl.rickscreations.attunement.client.scene.SceneView;

/** A scene in a JEI page. With more than one way to do it, a small button at the bottom goes to the next. */
record SceneWidget(SceneView view, int x, int y) implements IRecipeWidget {
    private static final int BUTTON = 11;

    @Override
    public ScreenPosition getPosition() {
        return new ScreenPosition(x, y);
    }

    private static boolean onButton(SceneView view, double mouseX, double mouseY) {
        return view.count() > 1
                && mouseX >= 0
                && mouseX < view.width()
                && mouseY >= view.height() - BUTTON
                && mouseY < view.height();
    }

    @Override
    public void drawWidget(GuiGraphics g, double mouseX, double mouseY) {
        view.draw(g);
        if (view.count() < 2) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        int top = view.height() - BUTTON;
        g.fill(0, top, view.width(), view.height(), onButton(view, mouseX, mouseY) ? 0xE05A5A5A : 0xC03A3A3A);
        Component text = Component.translatable("attunement.scene.way", view.index() + 1, view.count());
        g.drawCenteredString(Minecraft.getInstance().font, text, view.width() / 2, top + 2, 0xFFFFFF);
        g.pose().popPose();
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
        if (mouseX < 0 || mouseY < 0 || mouseX >= view.width() || mouseY >= view.height()) return;
        if (onButton(view, mouseX, mouseY)) tooltip.add(Component.translatable("attunement.scene.next"));
        else tooltip.addAll(view.tooltip(mouseX, mouseY));
    }

    /** Drag to turn, click the button for the next way. */
    record Input(SceneView view, int x, int y) implements IJeiInputHandler {
        @Override
        public ScreenRectangle getArea() {
            return new ScreenRectangle(x, y, view.width(), view.height());
        }

        @Override
        public boolean handleInput(double mouseX, double mouseY, IJeiUserInput input) {
            if (input.getKey().getValue() != InputConstants.MOUSE_BUTTON_LEFT || !onButton(view, mouseX, mouseY))
                return false;
            if (!input.isSimulate()) view.show(view.index() + 1);
            return true;
        }

        @Override
        public boolean handleMouseDragged(
                double mouseX, double mouseY, InputConstants.Key button, double dragX, double dragY) {
            view.turn(dragX, dragY);
            return true;
        }
    }
}
