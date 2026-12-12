package org.mtype.editor.ui.editor;

import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import org.mtype.editor.ui.editor.NavigationKeys.Action;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NavigationKeysTest {

    private static Action classify(KeyCode code, boolean shift, boolean ctrl, boolean alt) {
        return NavigationKeys.classify(code, shift, ctrl, alt, false);
    }

    @Test
    void bareF12IsGoToDefinition() {
        assertEquals(Action.DEFINITION, classify(KeyCode.F12, false, false, false));
    }

    @Test
    void shiftF12IsFindAllReferences() {
        assertEquals(Action.REFERENCES, classify(KeyCode.F12, true, false, false));
    }

    @Test
    void ctrlF12IsGoToImplementation() {
        assertEquals(Action.IMPLEMENTATION, classify(KeyCode.F12, false, true, false));
    }

    @Test
    void ctrlHIsTypeHierarchy() {
        assertEquals(Action.TYPE_HIERARCHY, classify(KeyCode.H, false, true, false));
    }

    @Test
    void otherF12CombinationsAreNotNavigation() {
        assertEquals(Action.NONE, classify(KeyCode.F12, true, true, false));
        assertEquals(Action.NONE, classify(KeyCode.F12, false, false, true));
        assertEquals(Action.NONE, NavigationKeys.classify(KeyCode.F12, false, false, false, true));
    }

    @Test
    void ctrlAltHStaysCallHierarchy() {
        // Ctrl+Alt+H is Show Call Hierarchy, handled separately by EditorTab.
        assertEquals(Action.NONE, classify(KeyCode.H, false, true, true));
    }

    @Test
    void plainAndShiftedHAreTyping() {
        assertEquals(Action.NONE, classify(KeyCode.H, false, false, false));
        assertEquals(Action.NONE, classify(KeyCode.H, true, false, false));
        assertEquals(Action.NONE, classify(KeyCode.H, true, true, false));
    }

    @Test
    void nullCodeIsNone() {
        assertEquals(Action.NONE, classify(null, false, false, false));
    }
}
