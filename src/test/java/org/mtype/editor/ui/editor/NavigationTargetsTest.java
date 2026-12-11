package org.mtype.editor.ui.editor;

import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class NavigationTargetsTest {

    private static final String SHAPES = String.join("\n",
            "// class Fake { not a class: a comment }",
            "interface Shape {",
            "    function area(): float;",
            "}",
            "class Circle implements Shape {",
            "    public function area(): float {",
            "        let s = \"} class Nope {\";",
            "        return 3.14;",
            "    }",
            "}",
            "class Square<T> extends Base<T> implements Shape {",
            "    public function area(): float { return 1.0; }",
            "}");

    private static Location at(int line, int character) {
        Position p = new Position(line, character);
        return new Location("file:///w/shapes/Shapes.mt", new Range(p, p));
    }

    @Test
    void methodIsOwnerDotMember() {
        Path root = Path.of("/w").toAbsolutePath();
        Path file = root.resolve("shapes/Shapes.mt");
        NavigationTargets.Target t = NavigationTargets.describe(at(5, 20), file, SHAPES, root);

        assertEquals("Circle.area", t.label());
        assertEquals("shapes/Shapes.mt:6", t.description());
    }

    @Test
    void ownerSkipsStringsAndComments() {
        Path root = Path.of("/w").toAbsolutePath();
        Path file = root.resolve("shapes/Shapes.mt");
        assertEquals("Square.area", NavigationTargets.describe(at(11, 20), file, SHAPES, root).label());
        assertEquals("Shape.area", NavigationTargets.describe(at(2, 13), file, SHAPES, root).label());
    }

    @Test
    void typeNameItselfIsJustTheName() {
        Path root = Path.of("/w").toAbsolutePath();
        Path file = root.resolve("shapes/Shapes.mt");
        assertEquals("Circle", NavigationTargets.describe(at(4, 6), file, SHAPES, root).label());
    }

    @Test
    void unreadableFileFallsBackToTheFileName() {
        Path root = Path.of("/w").toAbsolutePath();
        Path file = root.resolve("shapes/Shapes.mt");
        NavigationTargets.Target t = NavigationTargets.describe(at(4, 6), file, null, root);

        assertEquals("Shapes.mt", t.label());
        assertEquals("shapes/Shapes.mt:5", t.description());
    }

    @Test
    void pathOutsideTheRootStaysAbsolute() {
        Path root = Path.of("/w/project").toAbsolutePath();
        Path file = Path.of("/elsewhere/Lib.mt").toAbsolutePath();
        assertEquals(file.toString().replace('\\', '/'), NavigationTargets.displayPath(file, root));
    }

    @Test
    void ownerAtTopLevelIsNull() {
        assertNull(NavigationTargets.ownerAt("function f() { }\n", 10));
    }

    @Test
    void wordAtFindsTheIdentifierAroundTheOffset() {
        assertEquals("area", NavigationTargets.wordAt("x.area()", 4));
        assertEquals("area", NavigationTargets.wordAt("x.area()", 2));
        assertEquals("", NavigationTargets.wordAt("( )", 1));
    }
}
