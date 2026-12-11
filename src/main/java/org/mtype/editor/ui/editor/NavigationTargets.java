package org.mtype.editor.ui.editor;

import org.eclipse.lsp4j.Location;
import org.mtype.editor.lsp.Positions;

import java.nio.file.Path;

/**
 * Labels for the Go to Definition / Go to Implementation picker (MYT-434): {@code Circle.area} with
 * {@code shapes/Circle.mt:12} as the description. Pure (text in, no JavaFX), so it is unit-tested.
 *
 * <p>The member is the identifier at the location's start; the owner is the innermost class or
 * interface whose body encloses it, found by a brace scan that skips comments and string literals.
 * An interpolated string's holes are skipped as part of the string, so a hole that itself holds a
 * {@code "} can throw the owner off; the label is cosmetic, the location is what navigation uses.
 */
final class NavigationTargets {

    /** One picker row: where it goes, and what it shows. */
    record Target(Location location, String label, String description) {}

    private NavigationTargets() {}

    /**
     * Describes {@code loc}. {@code text} is the target file's source (null when it could not be
     * read: the label is then the file name); {@code root} is the workspace root used to shorten
     * the path (null keeps it absolute).
     */
    static Target describe(Location loc, Path file, String text, Path root) {
        int line = loc.getRange() != null && loc.getRange().getStart() != null
                ? loc.getRange().getStart().getLine() : 0;
        String where = displayPath(file, root) + ":" + (line + 1);
        if (text == null) return new Target(loc, file == null ? where : String.valueOf(file.getFileName()), where);
        int offset = Positions.offset(text, loc.getRange().getStart());
        String member = wordAt(text, offset);
        String owner = ownerAt(text, offset);
        String label;
        if (owner == null || owner.equals(member)) label = member.isEmpty() ? where : member;
        else label = member.isEmpty() ? owner : owner + "." + member;
        return new Target(loc, label, where);
    }

    static String displayPath(Path file, Path root) {
        if (file == null) return "?";
        if (root != null) {
            try {
                Path rel = root.toAbsolutePath().normalize().relativize(file.toAbsolutePath().normalize());
                if (!rel.toString().startsWith("..")) return rel.toString().replace('\\', '/');
            } catch (IllegalArgumentException ignored) {
                // different roots (another drive): keep the absolute path
            }
        }
        return file.toString().replace('\\', '/');
    }

    /** The identifier that starts at (or spans) {@code offset}, or "". */
    static String wordAt(String text, int offset) {
        int start = Math.max(0, Math.min(offset, text.length()));
        while (start > 0 && Words.isWordChar(text.charAt(start - 1))) start--;
        int end = start;
        while (end < text.length() && Words.isWordChar(text.charAt(end))) end++;
        return text.substring(start, end);
    }

    /** The innermost class / interface whose body contains {@code offset}, or null. */
    static String ownerAt(String text, int offset) {
        BraceScan scan = new BraceScan(text, Math.max(0, Math.min(offset, text.length())));
        scan.run();
        return scan.innermostType();
    }

    /** Tracks the open {@code {} bodies up to an offset, remembering which belong to a type. */
    private static final class BraceScan {
        private final String text;
        private final int end;
        private final java.util.ArrayDeque<String> bodies = new java.util.ArrayDeque<>();
        /** The name after the last {@code class}/{@code interface} keyword whose body hasn't opened yet. */
        private String pendingType;
        private boolean expectTypeName;

        BraceScan(String text, int end) {
            this.text = text;
            this.end = end;
        }

        void run() {
            int i = 0;
            while (i < end) i = step(i);
        }

        String innermostType() {
            for (String body : bodies) {      // ArrayDeque iterates from the top (innermost) down
                if (!body.isEmpty()) return body;
            }
            return null;
        }

        private int step(int i) {
            char c = text.charAt(i);
            if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '/') return skipLine(i);
            if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '*') return skipBlock(i + 2);
            if (c == '"') return skipString(i + 1);
            if (Words.isWordChar(c)) return word(i);
            if (c == '{') {
                bodies.push(pendingType == null ? "" : pendingType);
                pendingType = null;
                expectTypeName = false;
            } else if (c == '}') {
                if (!bodies.isEmpty()) bodies.pop();
            } else if (c == ';') {
                pendingType = null;
                expectTypeName = false;
            }
            return i + 1;
        }

        private int word(int i) {
            int j = i;
            while (j < text.length() && Words.isWordChar(text.charAt(j))) j++;
            String w = text.substring(i, j);
            if (expectTypeName) {
                pendingType = w;
                expectTypeName = false;
            } else if (w.equals("class") || w.equals("interface")) {
                expectTypeName = true;
            }
            return j;
        }

        private int skipLine(int i) {
            int nl = text.indexOf('\n', i);
            return nl < 0 ? text.length() : nl + 1;
        }

        private int skipBlock(int i) {
            int close = text.indexOf("*/", i);
            return close < 0 ? text.length() : close + 2;
        }

        private int skipString(int i) {
            while (i < text.length()) {
                char c = text.charAt(i);
                if (c == '\\') i += 2;
                else if (c == '"') return i + 1;
                else i++;
            }
            return text.length();
        }
    }
}
