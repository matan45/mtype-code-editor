package org.mtype.editor.lsp;

import org.eclipse.lsp4j.*;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The requests and capabilities added for signature help (MYT-431), Go to Implementation and multi-result
 * definition (MYT-434), Type Hierarchy (MYT-435) and Organize Imports (MYT-442), against the fake server.
 */
class LspBridgeNavigationTest {
    private final FakeLanguageServer server = new FakeLanguageServer();
    private final ManualExecutor out = new ManualExecutor();
    private final List<String> bridgeLog = Collections.synchronizedList(new ArrayList<>());
    private final LspBridge bridge = new LspBridge(server, out, bridgeLog::add);
    private final Path file = Path.of("Main.mt").toAbsolutePath();

    private static Location loc(String uri, int line) {
        Position p = new Position(line, 2);
        return new Location(uri, new Range(p, p));
    }

    /* ----- capabilities ----- */

    @Test
    void signatureHelpCapabilitiesAdvertiseContextOffsetsAndActiveParameter() {
        SignatureHelpCapabilities caps = LspBridge.signatureHelpCapabilities();

        assertTrue(caps.getContextSupport());
        assertTrue(caps.getSignatureInformation().getParameterInformation().getLabelOffsetSupport());
        assertTrue(caps.getSignatureInformation().getActiveParameterSupport());
    }

    @Test
    void codeActionCapabilitiesAdvertiseLiteralKindsIncludingOrganizeImports() {
        CodeActionCapabilities caps = LspBridge.codeActionCapabilities();
        List<String> kinds = caps.getCodeActionLiteralSupport().getCodeActionKind().getValueSet();

        assertTrue(kinds.contains(CodeActionKind.SourceOrganizeImports));
        assertTrue(kinds.contains(CodeActionKind.QuickFix));
        assertTrue(kinds.contains(CodeActionKind.Source));
    }

    /* ----- signature help context ----- */

    @Test
    void triggerCharacterContext() {
        SignatureHelpContext ctx = LspBridge.signatureHelpContext("(", false, null);

        assertEquals(SignatureHelpTriggerKind.TriggerCharacter, ctx.getTriggerKind());
        assertEquals("(", ctx.getTriggerCharacter());
        assertFalse(ctx.isRetrigger());
        assertNull(ctx.getActiveSignatureHelp());
    }

    @Test
    void backspaceIsAContentChange() {
        assertEquals(SignatureHelpTriggerKind.ContentChange,
                LspBridge.signatureHelpContext(null, true, null).getTriggerKind());
        assertEquals(SignatureHelpTriggerKind.Invoked,
                LspBridge.signatureHelpContext(null, false, null).getTriggerKind());
    }

    @Test
    void requestWhileShowingIsARetriggerCarryingThePickedOverload() {
        SignatureHelp shown = new SignatureHelp(
                List.of(new SignatureInformation("f(int a)"), new SignatureInformation("f(int a, int b)")), 1, 0);
        SignatureHelpContext ctx = LspBridge.signatureHelpContext(",", false, shown);

        assertTrue(ctx.isRetrigger());
        assertSame(shown, ctx.getActiveSignatureHelp());
        assertEquals(1, ctx.getActiveSignatureHelp().getActiveSignature());
    }

    @Test
    void signatureHelpSendsTheContext() {
        SignatureHelp shown = new SignatureHelp(List.of(new SignatureInformation("f()")), 0, 0);
        bridge.signatureHelp(file, 3, 4, ",", false, shown);
        out.runAll();

        SignatureHelpParams params = (SignatureHelpParams) server.requestParams.getFirst();
        assertEquals(3, params.getPosition().getLine());
        assertTrue(params.getContext().isRetrigger());
        assertEquals(",", params.getContext().getTriggerCharacter());
    }

    /* ----- definition / implementation ----- */

    @Test
    void toLocationsKeepsEveryLocation() {
        List<Location> locs = LspBridge.toLocations(Either.forLeft(List.of(loc("file:///a.mt", 1), loc("file:///b.mt", 2))));
        assertEquals(2, locs.size());
        assertEquals("file:///b.mt", locs.get(1).getUri());
    }

    @Test
    void toLocationsMapsLinksToTheirSelectionRange() {
        Range full = new Range(new Position(1, 0), new Position(5, 1));
        Range name = new Range(new Position(1, 6), new Position(1, 12));
        LocationLink link = new LocationLink("file:///c.mt", full, name);

        List<Location> locs = LspBridge.toLocations(Either.forRight(List.of(link)));
        assertEquals(1, locs.size());
        assertEquals(name, locs.getFirst().getRange());
    }

    @Test
    void toLocationsOfNothingIsEmpty() {
        assertTrue(LspBridge.toLocations(null).isEmpty());
        assertTrue(LspBridge.toLocations(Either.forLeft(null)).isEmpty());
    }

    @Test
    void definitionsReturnsAllResults() {
        server.locationsReply = Either.forLeft(List.of(loc("file:///a.mt", 1), loc("file:///b.mt", 2)));
        var future = bridge.definitions(file, 0, 0);
        out.runAll();

        assertEquals(2, future.join().size());
        assertEquals(List.of("definition"), server.log);
    }

    @Test
    void implementationSendsThePositionAndReturnsAllResults() {
        server.locationsReply = Either.forLeft(List.of(loc("file:///Circle.mt", 4), loc("file:///Square.mt", 7)));
        var future = bridge.implementation(file, 9, 5);
        out.runAll();

        assertEquals(List.of("implementation"), server.log);
        ImplementationParams params = (ImplementationParams) server.requestParams.getFirst();
        assertEquals(9, params.getPosition().getLine());
        assertEquals(5, params.getPosition().getCharacter());
        assertEquals(2, future.join().size());
    }

    /* ----- type hierarchy ----- */

    @Test
    void typeHierarchyRequestsPassTheItemBack() {
        Range r = new Range(new Position(0, 0), new Position(0, 5));
        TypeHierarchyItem item = new TypeHierarchyItem("Circle", SymbolKind.Class, "file:///Circle.mt", r, r);
        item.setData(Map.of("name", "Circle"));
        server.typeHierarchyReply = List.of(item);

        var prepared = bridge.prepareTypeHierarchy(file, 1, 2);
        var supers = bridge.typeHierarchySupertypes(item);
        var subs = bridge.typeHierarchySubtypes(item);
        out.runAll();

        assertEquals(List.of("prepareTypeHierarchy", "typeHierarchySupertypes", "typeHierarchySubtypes"), server.log);
        assertSame(item, ((TypeHierarchySupertypesParams) server.requestParams.get(1)).getItem());
        assertSame(item, ((TypeHierarchySubtypesParams) server.requestParams.get(2)).getItem());
        assertEquals("Circle", prepared.join().getFirst().getName());
        assertEquals(1, supers.join().size());
        assertEquals(1, subs.join().size());
    }

    /* ----- organize imports ----- */

    @Test
    void organizeImportsAsksForThatKindOnly() {
        bridge.organizeImports(file);
        out.runAll();

        CodeActionParams params = (CodeActionParams) server.requestParams.getFirst();
        assertEquals(List.of(CodeActionKind.SourceOrganizeImports), params.getContext().getOnly());
        assertEquals(file.toUri().toString(), params.getTextDocument().getUri());
    }

    @Test
    void organizeImportsReturnsTheEditsOfTheOrganizeAction() {
        TextEdit edit = new TextEdit(new Range(new Position(0, 0), new Position(2, 0)), "import * from \"a.mt\";\n");
        CodeAction quickFix = new CodeAction("Add import");
        quickFix.setKind(CodeActionKind.QuickFix);
        CodeAction organize = new CodeAction("Organize Imports");
        organize.setKind(CodeActionKind.SourceOrganizeImports);
        organize.setEdit(new WorkspaceEdit(Map.of(file.toUri().toString(), List.of(edit))));
        server.codeActionReply = List.of(Either.forRight(quickFix), Either.forRight(organize));

        var future = bridge.organizeImports(file);
        out.runAll();

        assertEquals(List.of(edit), future.join());
    }

    @Test
    void organizeImportsWithoutAnActionIsEmpty() {
        assertTrue(LspBridge.organizeImportsEdits(null).isEmpty());
        assertTrue(LspBridge.organizeImportsEdits(List.of()).isEmpty());
    }
}
