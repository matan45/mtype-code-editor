package org.mtype.editor.ui.editor;

import org.eclipse.lsp4j.SignatureHelp;

/**
 * Overload cycling for the signature-help popup (MYT-431): Up / Down move the active signature,
 * wrapping at both ends. Pure, so it is unit-tested; {@link SignatureHelpController} re-renders the
 * popup with the result and sends it back to the server as the retrigger's active signature help.
 */
final class SignatureHelpCycle {
    private SignatureHelpCycle() {}

    /** The number of signatures in {@code help} (0 for null / empty). */
    static int count(SignatureHelp help) {
        return help == null || help.getSignatures() == null ? 0 : help.getSignatures().size();
    }

    /** The active signature index, clamped the way the popup renders it (out of range means 0). */
    static int activeIndex(SignatureHelp help) {
        int n = count(help);
        if (n == 0) return 0;
        Integer active = help.getActiveSignature();
        return active == null || active < 0 || active >= n ? 0 : active;
    }

    /** {@code current} moved by {@code delta}, wrapping within {@code [0, count)}; 0 when empty. */
    static int next(int current, int count, int delta) {
        if (count <= 0) return 0;
        return Math.floorMod(current + delta, count);
    }

    /** A copy of {@code help} whose active signature is {@code index}; the server's object is untouched. */
    static SignatureHelp withActive(SignatureHelp help, int index) {
        return new SignatureHelp(help.getSignatures(), index, help.getActiveParameter());
    }
}
