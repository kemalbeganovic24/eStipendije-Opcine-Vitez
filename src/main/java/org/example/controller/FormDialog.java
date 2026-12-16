package org.example.controller;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.example.util.ThemeManager;

import java.util.function.Supplier;

/**
 * Dijalog s formom koji sprema u pozadini i ostaje otvoren ako servis vrati grešku,
 * pa korisnik ne mora ponovo upisivati podatke.
 */
final class FormDialog {

    @FunctionalInterface
    interface Saver<I> {
        void save(I input) throws Exception;
    }

    private FormDialog() {
    }

    /** @param scrollHeight visina prikaza za duge forme (0 = bez klizanja) */
    static <I> void show(Window owner, String title, Node form, double scrollHeight, Supplier<I> reader,
                         Saver<I> saver, Runnable onSaved) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(title);
        dialog.setHeaderText(null);

        ButtonType saveType = new ButtonType("Spremi", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Odustani");
        dialog.getDialogPane().lookupButton(saveType).getStyleClass().add("primary");

        Label error = new Label();
        error.setWrapText(true);
        error.setMaxWidth(420);
        error.getStyleClass().add("status-message");
        error.setVisible(false);
        error.setManaged(false);

        Node body = form;
        if (scrollHeight > 0) {
            ScrollPane scroll = new ScrollPane(form);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            scroll.setPrefViewportHeight(scrollHeight);
            body = scroll;
        }
        VBox content = new VBox(12, body, error);
        content.setPrefWidth(440);
        dialog.getDialogPane().setContent(content);
        ThemeManager.apply(dialog.getDialogPane());

        Button save = (Button) dialog.getDialogPane().lookupButton(saveType);
        save.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            event.consume();
            I input;
            try {
                input = reader.get();
            } catch (IllegalArgumentException exception) {
                AccountTask.message(error, exception.getMessage(), true);
                return;
            }
            AccountTask.run(dialog.getDialogPane(), error, () -> {
                saver.save(input);
                return null;
            }, ignored -> {
                dialog.close();
                onSaved.run();
            });
        });
        dialog.showAndWait();
    }
}
