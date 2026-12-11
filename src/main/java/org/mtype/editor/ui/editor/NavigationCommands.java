package org.mtype.editor.ui.editor;

import javafx.application.Platform;
import org.eclipse.lsp4j.Location;
import org.mtype.editor.app.AppContext;
import org.mtype.editor.lsp.LspBridge;
import org.mtype.editor.ui.dialogs.QuickPickDialog;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Go to Definition, Go to Implementation (MYT-434) and Show Type Hierarchy (MYT-435) at the caret.
 *
 * <p>Definition and implementation share one rule for their results: none reports it in the status
 * bar, one jumps straight there, several open a {@link QuickPickDialog} listing {@code Owner.member}
 * and {@code file:line} for each ({@link NavigationTargets}).
 */
final class NavigationCommands {
    private final MTypeCodeArea codeArea;
    private final Path path;
    private final AppContext ctx;
    private final boolean lspManaged;
    private final Runnable flushDidChange;

    NavigationCommands(MTypeCodeArea codeArea, Path path, AppContext ctx, boolean lspManaged,
                       Runnable flushDidChange) {
        this.codeArea = codeArea;
        this.path = path;
        this.ctx = ctx;
        this.lspManaged = lspManaged;
        this.flushDidChange = flushDidChange;
    }

    void goToDefinitionAtCaret() {
        LspBridge lsp = readyBridge(false);
        if (lsp == null) return;
        int[] lc = caretSource();
        navigate(lsp.definitions(path, lc[0], lc[1]), "definition", "Definitions");
    }

    void goToImplementationAtCaret() {
        LspBridge lsp = readyBridge(true);
        if (lsp == null) return;
        int[] lc = caretSource();
        navigate(lsp.implementation(path, lc[0], lc[1]), "implementation", "Implementations");
    }

    void showTypeHierarchyAtCaret() {
        LspBridge lsp = readyBridge(true);
        if (lsp == null) return;
        int[] lc = caretSource();
        lsp.prepareTypeHierarchy(path, lc[0], lc[1]).thenAcceptAsync(items -> {
            if (items == null || items.isEmpty()) {
                ctx.getStatusBar().setMessage("No class or interface here");
                return;
            }
            ctx.getOutputPane().showTypeHierarchy(items.getFirst());
        }, Platform::runLater);
    }

    /** The bridge when this tab is LSP-managed and the LSP is ready (after flushing the pending edit), else null. */
    private LspBridge readyBridge(boolean reportNotReady) {
        if (!lspManaged) return null;
        LspBridge lsp = ctx.getLspBridge();
        if (lsp == null || !lsp.isReady()) {
            if (reportNotReady) ctx.getStatusBar().setMessage("LSP not ready");
            return null;
        }
        flushDidChange.run();
        return lsp;
    }

    private int[] caretSource() {
        return codeArea.displayToSourceLineChar(codeArea.getCaretPosition());
    }

    private void navigate(CompletableFuture<List<Location>> request, String what, String title) {
        request.thenAcceptAsync(locations -> {
            if (locations == null || locations.isEmpty()) {
                ctx.getStatusBar().setMessage("No " + what);
                return;
            }
            if (locations.size() == 1) {
                Locations.openLocation(ctx, locations.getFirst(), what);
                return;
            }
            pick(locations, what, title);
        }, Platform::runLater);
    }

    private void pick(List<Location> locations, String what, String title) {
        Path root = ctx.getWorkspace() != null ? ctx.getWorkspace().root() : null;
        List<NavigationTargets.Target> targets = new ArrayList<>(locations.size());
        for (Location loc : locations) {
            Path file = Locations.uriToPath(loc.getUri());
            targets.add(NavigationTargets.describe(loc, file, sourceOf(file), root));
        }
        QuickPickDialog<NavigationTargets.Target> dlg = new QuickPickDialog<>(
                codeArea.getScene() != null ? codeArea.getScene().getWindow() : null,
                title + " (" + targets.size() + ")",
                targets,
                NavigationTargets.Target::label,
                NavigationTargets.Target::description);
        Optional<NavigationTargets.Target> chosen = dlg.showAndWait();
        chosen.ifPresent(t -> Locations.openLocation(ctx, t.location(), what));
    }

    /** The text of {@code file}: an open tab's current source, else the file on disk, else null. */
    private String sourceOf(Path file) {
        if (file == null) return null;
        if (ctx.getTabPane() != null) {
            EditorTab tab = ctx.getTabPane().findByPath(file);
            if (tab != null) return tab.getCodeArea().getSourceText();
        }
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
