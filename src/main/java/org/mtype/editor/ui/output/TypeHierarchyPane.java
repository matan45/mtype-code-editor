package org.mtype.editor.ui.output;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import org.eclipse.lsp4j.TypeHierarchyItem;
import org.mtype.editor.app.AppContext;
import org.mtype.editor.lsp.LspBridge;

import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * The supertypes or subtypes of a class or interface (MYT-435), modeled on {@link CallHierarchyPane}:
 * the root is the item the server prepared, each level is fetched only when its node is expanded,
 * the Supertypes / Subtypes toggle re-roots the tree, and a double-click opens the type.
 */
public class TypeHierarchyPane extends BorderPane {
    private final AppContext ctx;
    private final TreeView<TypeNode> tree = new TreeView<>();
    private final ToggleButton supertypesBtn = new ToggleButton("Supertypes");
    private final ToggleButton subtypesBtn = new ToggleButton("Subtypes");
    private final Label rootLabel = new Label("Right-click a class or interface and pick \"Show Type Hierarchy\", or press Ctrl+H");
    private TypeHierarchyItem rootItem;

    public TypeHierarchyPane(AppContext ctx) {
        this.ctx = ctx;
        getStyleClass().add("mt-call-hierarchy");

        ToggleGroup tg = new ToggleGroup();
        supertypesBtn.setToggleGroup(tg);
        subtypesBtn.setToggleGroup(tg);
        subtypesBtn.setSelected(true);
        supertypesBtn.setOnAction(_ -> reselect(supertypesBtn));
        subtypesBtn.setOnAction(_ -> reselect(subtypesBtn));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox toolbar = new HBox(8, supertypesBtn, subtypesBtn, spacer, rootLabel);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.getStyleClass().add("mt-call-hierarchy-toolbar");
        toolbar.setStyle("-fx-padding: 4 6 4 6;");

        tree.setShowRoot(true);
        tree.setCellFactory(_ -> new TypeCell());
        tree.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                TreeItem<TypeNode> sel = tree.getSelectionModel().getSelectedItem();
                if (sel != null && sel.getValue() != null) navigateTo(sel.getValue().item());
            }
        });

        setTop(toolbar);
        setCenter(tree);
    }

    public void show(TypeHierarchyItem item) {
        rootItem = item;
        rootLabel.setText(item.getName());
        loadRoot(item);
    }

    /** A toggle in a group can be clicked off; keep one selected, and re-root when it changes. */
    private void reselect(ToggleButton button) {
        if (!button.isSelected()) button.setSelected(true);
        else if (rootItem != null) loadRoot(rootItem);
    }

    private void loadRoot(TypeHierarchyItem item) {
        TreeItem<TypeNode> root = new LazyTypeItem(new TypeNode(item), supertypesBtn.isSelected());
        root.setExpanded(true);
        tree.setRoot(root);
    }

    private void navigateTo(TypeHierarchyItem item) {
        if (item == null) return;
        try {
            Path target = Paths.get(URI.create(item.getUri()));
            int line = item.getSelectionRange() != null ? item.getSelectionRange().getStart().getLine() : 0;
            int col = item.getSelectionRange() != null ? item.getSelectionRange().getStart().getCharacter() : 0;
            ctx.getTabPane().openAt(target, line, col);
        } catch (Exception ex) {
            ctx.getStatusBar().setMessage("Bad URI: " + item.getUri());
        }
    }

    /* ------------------------------ tree items ------------------------------ */

    private final class LazyTypeItem extends TreeItem<TypeNode> {
        private boolean loaded;
        private final boolean supertypes;

        LazyTypeItem(TypeNode value, boolean supertypes) {
            super(value);
            this.supertypes = supertypes;
            // A placeholder child shows the disclosure triangle before the real children are known.
            super.getChildren().add(new TreeItem<>(TypeNode.PLACEHOLDER));
            expandedProperty().addListener((_, _, isNow) -> {
                if (isNow && !loaded) loadChildren();
            });
        }

        private void loadChildren() {
            loaded = true;
            LspBridge lsp = ctx.getLspBridge();
            if (lsp == null || !lsp.isReady() || getValue() == null || getValue().item() == null) {
                super.getChildren().clear();
                return;
            }
            TypeHierarchyItem parent = getValue().item();
            (supertypes ? lsp.typeHierarchySupertypes(parent) : lsp.typeHierarchySubtypes(parent))
                    .thenAcceptAsync(this::setChildren, Platform::runLater);
        }

        private void setChildren(List<TypeHierarchyItem> items) {
            super.getChildren().clear();
            if (items == null) return;
            for (TypeHierarchyItem item : items) {
                super.getChildren().add(new LazyTypeItem(new TypeNode(item), supertypes));
            }
        }
    }

    private record TypeNode(TypeHierarchyItem item) {
        static final TypeNode PLACEHOLDER = new TypeNode(null);

        @Override
        public String toString() {
            if (item == null) return "loading…";
            String name = item.getName() == null ? "?" : item.getName();
            String detail = item.getDetail();
            String file = "";
            try {
                Path p = Paths.get(URI.create(item.getUri()));
                file = "  —  " + (p.getFileName() == null ? p.toString() : p.getFileName().toString());
            } catch (Exception ignored) {
            }
            return (detail == null || detail.isBlank()) ? name + file : (name + "   " + detail + file);
        }
    }

    private static final class TypeCell extends TreeCell<TypeNode> {
        @Override
        protected void updateItem(TypeNode item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : item.toString());
            setGraphic(null);
        }
    }
}
