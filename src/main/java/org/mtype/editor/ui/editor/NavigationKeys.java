package org.mtype.editor.ui.editor;

import javafx.scene.input.KeyCode;

/**
 * Maps a key press to the navigation command it asks for (MYT-446). Pure, so it is unit-tested
 * without a toolkit; {@link EditorTab#handleKey} dispatches on the result.
 *
 * <p>Each binding needs its exact modifiers, as the menu accelerators do: bare F12 is Go to
 * Definition, Shift+F12 Find All References, Ctrl+F12 Go to Implementation, Ctrl+H Type Hierarchy.
 * Any other combination (Ctrl+Shift+F12, Alt+F12, Ctrl+Alt+H for Call Hierarchy, ...) is
 * {@link Action#NONE}, so the key is not consumed here.
 */
final class NavigationKeys {
    enum Action { NONE, DEFINITION, REFERENCES, IMPLEMENTATION, TYPE_HIERARCHY }

    private NavigationKeys() {}

    static Action classify(KeyCode code, boolean shift, boolean ctrl, boolean alt, boolean meta) {
        if (code == null || alt || meta) return Action.NONE;
        if (code == KeyCode.F12) {
            if (!shift && !ctrl) return Action.DEFINITION;
            if (shift && !ctrl) return Action.REFERENCES;
            if (ctrl && !shift) return Action.IMPLEMENTATION;
            return Action.NONE;
        }
        if (code == KeyCode.H && ctrl && !shift) return Action.TYPE_HIERARCHY;
        return Action.NONE;
    }
}
