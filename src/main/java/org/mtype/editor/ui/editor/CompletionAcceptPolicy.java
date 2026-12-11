package org.mtype.editor.ui.editor;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;

/**
 * Whether accepting a completion item should open signature help (MYT-431): a function, method or
 * constructor whose inserted text opens a call, such as the {@code print(${1:value})$0} snippet.
 * Without a {@code (} (the server drops it when the caret is already before one) the caret is not
 * inside an argument list, so there is nothing to show. Pure, so it is unit-tested.
 */
final class CompletionAcceptPolicy {
    private CompletionAcceptPolicy() {}

    static boolean opensSignatureHelp(CompletionItem item) {
        if (item == null || item.getKind() == null) return false;
        CompletionItemKind kind = item.getKind();
        if (kind != CompletionItemKind.Function && kind != CompletionItemKind.Method
                && kind != CompletionItemKind.Constructor) {
            return false;
        }
        String text = insertedText(item);
        return text != null && text.indexOf('(') >= 0;
    }

    /** The text an accept inserts: the text edit's, else insertText, else the label. */
    private static String insertedText(CompletionItem item) {
        var edit = item.getTextEdit();
        if (edit != null) {
            if (edit.isLeft() && edit.getLeft() != null) return edit.getLeft().getNewText();
            if (edit.isRight() && edit.getRight() != null) return edit.getRight().getNewText();
        }
        if (item.getInsertText() != null) return item.getInsertText();
        return item.getLabel();
    }
}
