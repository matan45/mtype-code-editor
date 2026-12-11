package org.mtype.editor.ui.editor;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompletionAcceptPolicyTest {

    private static CompletionItem item(String label, CompletionItemKind kind, String insertText) {
        CompletionItem item = new CompletionItem(label);
        item.setKind(kind);
        item.setInsertText(insertText);
        return item;
    }

    @Test
    void functionSnippetOpensSignatureHelp() {
        assertTrue(CompletionAcceptPolicy.opensSignatureHelp(
                item("print", CompletionItemKind.Function, "print(${1:value})$0")));
    }

    @Test
    void methodAndConstructorSnippetsOpenSignatureHelp() {
        assertTrue(CompletionAcceptPolicy.opensSignatureHelp(
                item("add", CompletionItemKind.Method, "add(${1:x})$0")));
        assertTrue(CompletionAcceptPolicy.opensSignatureHelp(
                item("Dog", CompletionItemKind.Constructor, "Dog(${1:name})$0")));
    }

    @Test
    void textEditTakesPrecedenceOverInsertText() {
        CompletionItem withParen = item("print", CompletionItemKind.Function, "print");
        withParen.setTextEdit(Either.forLeft(new TextEdit(new Range(new Position(0, 0), new Position(0, 2)),
                "print($0)")));
        assertTrue(CompletionAcceptPolicy.opensSignatureHelp(withParen));

        CompletionItem withoutParen = item("print", CompletionItemKind.Function, "print($0)");
        withoutParen.setTextEdit(Either.forLeft(new TextEdit(new Range(new Position(0, 0), new Position(0, 2)),
                "print")));
        assertFalse(CompletionAcceptPolicy.opensSignatureHelp(withoutParen));
    }

    @Test
    void callWithoutParenDoesNot() {
        // The server strips "(" when the caret already sits before one.
        assertFalse(CompletionAcceptPolicy.opensSignatureHelp(item("print", CompletionItemKind.Function, "print")));
        assertFalse(CompletionAcceptPolicy.opensSignatureHelp(item("print", CompletionItemKind.Function, null)));
    }

    @Test
    void nonCallableKindsDoNot() {
        assertFalse(CompletionAcceptPolicy.opensSignatureHelp(item("x", CompletionItemKind.Variable, "x(")));
        assertFalse(CompletionAcceptPolicy.opensSignatureHelp(item("Dog", CompletionItemKind.Class, "Dog()")));
        assertFalse(CompletionAcceptPolicy.opensSignatureHelp(item("if", CompletionItemKind.Snippet, "if ($1) {}")));
        assertFalse(CompletionAcceptPolicy.opensSignatureHelp(item("f", null, "f()")));
        assertFalse(CompletionAcceptPolicy.opensSignatureHelp(null));
    }
}
