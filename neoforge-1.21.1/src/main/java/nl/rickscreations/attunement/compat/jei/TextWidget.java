package nl.rickscreations.attunement.compat.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/** Lines of text that never run out of their box. What does not fit is in the tooltip, and so is the explanation of a line. */
record TextWidget(Supplier<List<Component>> text, int x, int y, int width, int height) implements IRecipeWidget {
    private static final int LINE = 10, COLOR = 0xFF404040;

    @Override
    public ScreenPosition getPosition() {
        return new ScreenPosition(x, y);
    }

    private List<FormattedCharSequence> lines() {
        List<FormattedCharSequence> all = new ArrayList<>();
        for (Component c : text.get()) all.addAll(Minecraft.getInstance().font.split(c, width));
        return all;
    }

    @Override
    public void drawWidget(GuiGraphics g, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        List<FormattedCharSequence> lines = lines();
        int room = height / LINE, shown = lines.size() > room ? room - 1 : lines.size();
        for (int i = 0; i < shown; i++) g.drawString(font, lines.get(i), 0, i * LINE, COLOR, false);
        if (shown < lines.size()) g.drawString(font, "...", 0, shown * LINE, COLOR, false);
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, double mouseX, double mouseY) {
        if (mouseX >= 0 && mouseY >= 0 && mouseX < width && mouseY < height && lines().size() * LINE > height)
            tooltip.addAll(text.get());
        int line = (int) (mouseY / LINE);
        List<FormattedCharSequence> lines = lines();
        if (mouseX < 0 || mouseY < 0 || mouseY >= height || line >= lines.size()) return;
        Style style = Minecraft.getInstance().font.getSplitter().componentStyleAtWidth(lines.get(line), (int) mouseX);
        if (style != null && style.getHoverEvent() != null) {
            Component more = style.getHoverEvent().getValue(HoverEvent.Action.SHOW_TEXT);
            if (more != null) tooltip.add(more);
        }
    }
}
