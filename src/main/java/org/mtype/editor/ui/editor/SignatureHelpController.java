package org.mtype.editor.ui.editor;

import javafx.application.Platform;
import org.eclipse.lsp4j.SignatureHelp;
import org.mtype.editor.app.AppContext;
import org.mtype.editor.lsp.LspBridge;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Signature-help popup. Auto-triggers on {@code (} / {@code ,} (and refreshes on backspace while
 * showing), hides on {@code )}, and can be invoked explicitly with Ctrl+Shift+Space or by accepting a
 * call completion. Only the latest request's response is shown; a newer request, {@code )} or
 * closing the tab cancels the older one.
 *
 * <p>MYT-431: Up / Down cycle the overloads while the popup shows ({@link #cycleOverload}). A request
 * made while the popup shows is a retrigger: it carries the help on screen, with the overload the
 * user picked as its active signature, so the server keeps that overload while it still fits.
 *
 * <p>Moving the caret while the popup shows re-asks the server (as VS Code does), which hides it once
 * the caret has left the call. Until that answer arrives the popup is stale and Up / Down move the
 * caret again: a popup left behind (a snippet's {@code )} is never typed) must not keep them.
 */
final class SignatureHelpController {
    private final MTypeCodeArea codeArea;
    private final Path path;
    private final AppContext ctx;
    private final boolean lspManaged;
    /** Sends the tab's pending didChange, so the server sees the {@code (} that triggered the request. */
    private final Runnable flushDidChange;
    private final SignatureHelpPopup popup = new SignatureHelpPopup();
    private final LatestRequest<SignatureHelp> inFlight = new LatestRequest<>();

    private ScheduledFuture<?> pending;
    private boolean disposed;
    /** The help on screen (its active signature is the one shown); meaningful while the popup shows. */
    private SignatureHelp shown;
    private double shownX;
    private double shownY;
    /** The caret moved since {@link #shown} arrived: it may no longer be in that call. */
    private boolean stale;

    SignatureHelpController(MTypeCodeArea codeArea, Path path, AppContext ctx, boolean lspManaged,
                            Runnable flushDidChange) {
        this.codeArea = codeArea;
        this.path = path;
        this.ctx = ctx;
        this.lspManaged = lspManaged;
        this.flushDidChange = flushDidChange;
        codeArea.caretPositionProperty().addListener((_, _, _) -> onCaretMoved());
    }

    private void onCaretMoved() {
        if (!popup.isShowing()) return;
        stale = true;
        scheduleSignatureHelp(null, true);
    }

    void maybeSignatureHelp(String oldText, String newText) {
        int caret = codeArea.getCaretPosition();
        int delta = newText.length() - oldText.length();
        if (delta == 1 && caret > 0) {
            char c = newText.charAt(caret - 1);
            if (c == '(' || c == ',') {
                scheduleSignatureHelp(String.valueOf(c), false);
                return;
            }
            if (c == ')') {
                // The call is closed: a request scheduled or in flight for it must not show the popup.
                if (pending != null) pending.cancel(false);
                inFlight.cancel();
                popup.hide();
                return;
            }
        }
        if (delta == -1 && popup.isShowing()) {
            scheduleSignatureHelp(null, true);
        }
    }

    private void scheduleSignatureHelp(String triggerChar, boolean contentChange) {
        if (!lspManaged) return;
        if (pending != null) pending.cancel(false);
        pending = EditorTab.BG_EXEC.schedule(
                () -> Platform.runLater(() -> requestSignatureHelpNow(triggerChar, contentChange)),
                150, TimeUnit.MILLISECONDS);
    }

    /** Ctrl+Shift+Space, or a call completion just accepted (MYT-431). */
    void requestSignatureHelpAtCaret() {
        requestSignatureHelpNow(null, false);
    }

    boolean isShowing() {
        return popup.isShowing();
    }

    /**
     * Shows the overload {@code delta} away from the current one (Up = -1, Down = +1), wrapping.
     * Returns false, and changes nothing, unless the popup shows more than one signature: the key
     * then keeps its usual meaning (moving the caret).
     */
    boolean cycleOverload(int delta) {
        if (!popup.isShowing() || stale || SignatureHelpCycle.count(shown) <= 1) return false;
        // An answer still in flight was asked with the old overload: it must not undo this pick.
        inFlight.cancel();
        int next = SignatureHelpCycle.next(SignatureHelpCycle.activeIndex(shown),
                SignatureHelpCycle.count(shown), delta);
        shown = SignatureHelpCycle.withActive(shown, next);
        popup.show(codeArea, shown, shownX, shownY);
        return true;
    }

    private void requestSignatureHelpNow(String triggerChar, boolean contentChange) {
        if (!lspManaged || disposed) return;
        LspBridge lsp = ctx.getLspBridge();
        if (lsp == null || !lsp.isReady()) return;
        // Put the text the user sees on the wire first: the server answers requests in order (MYT-422).
        flushDidChange.run();
        int[] lc = codeArea.displayToSourceLineChar(codeArea.getCaretPosition());
        SignatureHelp active = popup.isShowing() ? shown : null;
        CompletableFuture<SignatureHelp> request =
                lsp.signatureHelp(path, lc[0], lc[1], triggerChar, contentChange, active);
        long token = inFlight.begin(request);
        request.thenAcceptAsync(help -> {
            if (!inFlight.isCurrent(token)) return;
            if (help == null || help.getSignatures() == null || help.getSignatures().isEmpty()) {
                popup.hide();
                return;
            }
            Optional<javafx.geometry.Bounds> caretBounds = codeArea.getCaretBounds();
            if (caretBounds.isEmpty()) return;
            javafx.geometry.Bounds b = caretBounds.get();
            stale = false;
            shown = help;
            shownX = b.getMinX();
            shownY = b.getMinY() - 6;
            popup.show(codeArea, help, shownX, shownY);
        }, Platform::runLater);
    }

    void dispose() {
        disposed = true;
        if (pending != null) pending.cancel(false);
        inFlight.cancel();
        popup.hide();
    }
}
