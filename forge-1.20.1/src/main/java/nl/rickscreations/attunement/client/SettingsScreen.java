package nl.rickscreations.attunement.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import nl.rickscreations.attunement.config.Settings;

/** The settings each player has for themselves. This loader does not make a screen for them, so here is a small one. */
public final class SettingsScreen extends Screen {
    private static final int ROW = 24, FIELD = 110;

    private final Screen back;

    public SettingsScreen(Screen back) {
        super(Component.translatable("attunement.configuration.title"));
        this.back = back;
    }

    @Override
    protected void init() {
        Rows rows = new Rows(minecraft, width, height);
        for (String name : Settings.CLIENT.names()) rows.add(new Row(name));
        addRenderableWidget(rows);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 - 100, height - 27, 200, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float time) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, time);
        g.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        ClientCharges.refresh();
        minecraft.setScreen(back);
    }

    private static final class Rows extends ContainerObjectSelectionList<Row> {
        Rows(Minecraft mc, int width, int height) {
            super(mc, width, height, 32, height - 36, ROW);
        }

        void add(Row row) {
            addEntry(row);
        }

        @Override
        public int getRowWidth() {
            return 310;
        }

        @Override
        protected int getScrollbarPosition() {
            return width / 2 + 165;
        }
    }

    /** One setting: its name, and a button or a box for its value. A value that does not fit turns red and is not used. */
    private final class Row extends ContainerObjectSelectionList.Entry<Row> {
        private final Component label;
        private final AbstractWidget field;

        Row(String name) {
            label = Component.translatableWithFallback("attunement.configuration." + name, name);
            Settings all = Settings.CLIENT;
            Tooltip about = Tooltip.create(Component.literal(all.about(name)));
            // "default" comes first. Then every choice there is, or the value as it is now.
            List<String> values =
                    all.suggestions(name).subList(1, all.suggestions(name).size());
            if (values.size() == 1) {
                EditBox box = new EditBox(font, 0, 0, FIELD, 18, label);
                box.setValue(values.get(0));
                box.setResponder(text -> box.setTextColor(all.set(name, text) ? 0xE0E0E0 : 0xFF5555));
                field = box;
            } else
                field = CycleButton.<String>builder(Component::literal)
                        .withValues(values)
                        .withInitialValue(all.show(name))
                        .displayOnlyValue()
                        .create(0, 0, FIELD, 20, label, (b, value) -> all.set(name, value));
            field.setTooltip(about);
        }

        @Override
        public void render(
                GuiGraphics g, int index, int top, int left, int w, int h, int mx, int my, boolean over, float time) {
            g.drawString(font, label, left, top + 6, 0xFFFFFF);
            field.setX(left + w - FIELD - 4);
            field.setY(top);
            field.render(g, mx, my, time);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(field);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(field);
        }
    }
}
