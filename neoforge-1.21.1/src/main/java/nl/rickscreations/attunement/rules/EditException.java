package nl.rickscreations.attunement.rules;

import net.minecraft.network.chat.Component;

/** Why a change to a rule was refused, in words for whoever asked for it. Nothing was changed. */
public final class EditException extends Exception {
    private final Component text;

    public EditException(String key, Object... values) {
        this(Component.translatable(key, values));
    }

    public EditException(Component text) {
        super(text.getString());
        this.text = text;
    }

    public Component text() {
        return text;
    }
}
