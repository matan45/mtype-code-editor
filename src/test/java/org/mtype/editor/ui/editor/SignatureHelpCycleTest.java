package org.mtype.editor.ui.editor;

import org.eclipse.lsp4j.SignatureHelp;
import org.eclipse.lsp4j.SignatureInformation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

class SignatureHelpCycleTest {

    private static SignatureHelp help(Integer active, String... labels) {
        List<SignatureInformation> sigs = java.util.Arrays.stream(labels).map(SignatureInformation::new).toList();
        return new SignatureHelp(sigs, active, 1);
    }

    @Test
    void downMovesToTheNextOverloadAndWraps() {
        assertEquals(1, SignatureHelpCycle.next(0, 3, 1));
        assertEquals(2, SignatureHelpCycle.next(1, 3, 1));
        assertEquals(0, SignatureHelpCycle.next(2, 3, 1));
    }

    @Test
    void upMovesToThePreviousOverloadAndWraps() {
        assertEquals(2, SignatureHelpCycle.next(0, 3, -1));
        assertEquals(0, SignatureHelpCycle.next(1, 3, -1));
    }

    @Test
    void emptyCountStaysAtZero() {
        assertEquals(0, SignatureHelpCycle.next(0, 0, 1));
    }

    @Test
    void activeIndexIsClampedLikeThePopup() {
        assertEquals(1, SignatureHelpCycle.activeIndex(help(1, "f(a)", "f(a, b)")));
        assertEquals(0, SignatureHelpCycle.activeIndex(help(null, "f(a)", "f(a, b)")));
        assertEquals(0, SignatureHelpCycle.activeIndex(help(5, "f(a)", "f(a, b)")));
        assertEquals(0, SignatureHelpCycle.activeIndex(null));
    }

    @Test
    void withActiveCopiesAndKeepsTheRest() {
        SignatureHelp original = help(0, "f(a)", "f(a, b)");
        SignatureHelp moved = SignatureHelpCycle.withActive(original, 1);

        assertNotSame(original, moved);
        assertEquals(1, moved.getActiveSignature());
        assertEquals(0, original.getActiveSignature(), "the server's help is not mutated");
        assertEquals(original.getSignatures(), moved.getSignatures());
        assertEquals(1, moved.getActiveParameter());
    }

    @Test
    void countHandlesNull() {
        assertEquals(0, SignatureHelpCycle.count(null));
        assertEquals(2, SignatureHelpCycle.count(help(0, "a", "b")));
    }
}
