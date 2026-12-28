package org.example.controller;

import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.effect.DropShadow;
import javafx.scene.paint.Color;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.example.model.DocumentPreviewEntry;
import org.example.model.SessionUser;
import org.example.service.DocumentPreview;
import org.example.service.DocumentPreviewService;
import org.example.service.PdfValidation;
import org.example.util.InactivityMonitor;
import org.example.util.Session;
import org.example.util.ThemeManager;

import java.io.IOException;
import java.nio.file.Files;
import java.sql.SQLException;
import java.util.Locale;

/** Zajednički JavaFX preglednik; ne otvara niti izvršava aktivni sadržaj PDF-a. */
final class DocumentPreviewWindow {
    private final Stage stage = new Stage();
    private final VBox root = new VBox(12);
    private final Label status = new Label();
    private final Label pages = new Label();
    private final Label zoomLabel = new Label();
    private final Button previous = new Button("‹ Prethodna");
    private final Button next = new Button("Sljedeća ›");
    private final ImageView image = new ImageView();
    private final ScrollPane scroll = new ScrollPane();
    private final SessionUser actor;
    private DocumentPreview document;
    private int page;
    private static final double INITIAL_ZOOM = 0.5;
    private double zoom = INITIAL_ZOOM;
    private enum FitMode { NONE, WIDTH, PAGE }
    private FitMode fit = FitMode.NONE;
    @FunctionalInterface
    interface AccessCheck {
        void verify() throws SQLException;
    }
    private final AccessCheck access;

    static void show(Window owner, SessionUser actor, DocumentPreviewEntry entry,
                     DocumentPreview document, DocumentPreview.Raster firstPage,
                     DocumentPreviewService service, long applicationId) {
        if (!Session.isCurrent(actor)) return;
        String metadata = entry.type() + "  •  " + PdfValidation.sizeLabel(entry.sizeBytes())
                + "  •  Verzija " + entry.version();
        new DocumentPreviewWindow(owner, actor, entry.name(), metadata, document, firstPage,
                () -> service.checkAccess(actor, applicationId, entry.id()), null).stage.show();
    }

    private record Download(String filename, byte[] pdf) {}

    static void showReport(Window owner, SessionUser actor, long id, String candidate, byte[] pdf,
                           DocumentPreview document, DocumentPreview.Raster firstPage, AccessCheck access) {
        if (!Session.isCurrent(actor)) return;
        String metadata = "Prijava br. " + id + "  •  PDF  •  " + PdfValidation.sizeLabel(pdf.length);
        new DocumentPreviewWindow(owner, actor, candidate, metadata, document, firstPage, access,
                new Download("Prijava-" + id + ".pdf", pdf)).stage.show();
    }

    private DocumentPreviewWindow(Window owner, SessionUser actor, String name, String metadata,
                                  DocumentPreview document, DocumentPreview.Raster firstPage,
                                  AccessCheck access, Download download) {
        this.actor = actor;
        this.document = document;
        this.access = access;
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setTitle(download == null ? "Pregled dokumenta" : "PDF izvještaj o prijavi");
        stage.setMinWidth(660);
        stage.setMinHeight(480);

        root.setPadding(new Insets(18));
        Label title = new Label(name);
        title.getStyleClass().add("title");
        title.setWrapText(true);
        Label meta = new Label(metadata);
        meta.getStyleClass().add("secondary");
        meta.setWrapText(true);
        VBox heading = new VBox(5, title, meta);
        HBox.setHgrow(heading, Priority.ALWAYS);
        Button close = new Button("Zatvori");
        close.setOnAction(e -> stage.close());
        var header = new HBox(12, heading);
        if (download == null) {
            Label verified = new Label("✓  SHA-256 integritet potvrđen");
            verified.getStyleClass().addAll("status-message", "success");
            heading.getChildren().add(verified);
        } else {
            fit = FitMode.WIDTH;
            Button save = new Button("Preuzmi PDF");
            save.getStyleClass().add("primary");
            save.setMinWidth(Button.USE_PREF_SIZE);
            save.setOnAction(e -> saveReport(download));
            header.getChildren().add(save);
        }
        header.getChildren().add(close);
        header.setAlignment(Pos.CENTER_LEFT);

        previous.setOnAction(e -> loadPage(page - 1));
        next.setOnAction(e -> loadPage(page + 1));
        Button minus = new Button("−");
        minus.setOnAction(e -> changeZoom(-0.10));
        Button plus = new Button("+");
        plus.setOnAction(e -> changeZoom(0.10));
        Button reset = new Button("50%");
        reset.setOnAction(e -> { fit = FitMode.NONE; zoom = INITIAL_ZOOM; updateZoom(); });
        Button fitButton = new Button("Prilagodi širini");
        fitButton.setOnAction(e -> { fit = FitMode.WIDTH; updateZoom(); });
        Button pageButton = new Button("Prilagodi stranici");
        pageButton.setOnAction(e -> { fit = FitMode.PAGE; updateZoom(); });
        HBox navigation = new HBox(8, previous, pages, next);
        navigation.setAlignment(Pos.CENTER_LEFT);
        HBox zoomControls = new HBox(8, minus, zoomLabel, plus, reset, fitButton, pageButton);
        zoomControls.setAlignment(Pos.CENTER_LEFT);
        FlowPane toolbar = new FlowPane(16, 8, navigation, zoomControls);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        image.setPreserveRatio(true);
        image.setSmooth(true);
        StackPane canvas = new StackPane(image);
        canvas.setPadding(new Insets(16));
        canvas.setStyle("-fx-background-color: -c-subtle; -fx-background-radius: 6;");
        image.setEffect(new DropShadow(9, 0, 2, Color.rgb(0, 0, 0, 0.30)));
        scroll.setContent(canvas);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setPannable(true);
        scroll.viewportBoundsProperty().addListener((obs, old, bounds) -> { if (fit != FitMode.NONE) updateZoom(); });
        VBox.setVgrow(scroll, Priority.ALWAYS);
        status.getStyleClass().add("status-message");
        status.setWrapText(true);
        status.setVisible(false);
        status.setManaged(false);
        root.getChildren().addAll(header, toolbar, status, scroll);
        Scene scene = new Scene(root, 980, 740);
        ThemeManager.apply(scene);
        stage.setScene(scene);
        InactivityMonitor.attach(scene);

        AnimationTimer sessionGuard = new AnimationTimer() {
            @Override public void handle(long now) {
                if (!Session.isCurrent(actor)) stage.close();
            }
        };
        stage.setOnShown(e -> { sessionGuard.start(); updateZoom(); });
        stage.setOnHidden(e -> {
            sessionGuard.stop();
            image.setImage(null);
            this.document = null;
        });
        showPage(0, firstPage);
    }

    private void saveReport(Download download) {
        if (!Session.isCurrent(actor)) return;
        var chooser = new FileChooser();
        chooser.setTitle("Sačuvaj izvještaj o prijavi");
        chooser.setInitialFileName(download.filename());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF dokument", "*.pdf"));
        var file = chooser.showSaveDialog(stage);
        if (file == null || !stage.isShowing() || !Session.isCurrent(actor)) return;
        if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            AccountTask.message(status, "Naziv datoteke mora završavati sa .pdf.", true);
            return;
        }
        AccountTask.run(root, status, () -> {
            access.verify();
            try {
                Files.write(file.toPath(), download.pdf());
            } catch (IOException e) {
                throw new IllegalArgumentException("Izvještaj nije sačuvan. Provjerite lokaciju i pokušajte ponovo.", e);
            }
            return file.getName();
        }, name -> AccountTask.success(status, "Izvještaj je sačuvan: " + name));
    }

    private void loadPage(int target) {
        if (document == null || !Session.isCurrent(actor) || target < 0 || target >= document.pageCount()) return;
        var selected = document;
        image.setVisible(false);
        AccountTask.run(root, status, () -> {
            access.verify();
            var raster = selected.render(target, 2.0);
            access.verify();
            return raster;
        }, raster -> {
            if (stage.isShowing() && Session.isCurrent(actor)) showPage(target, raster);
        });
    }

    private void showPage(int index, DocumentPreview.Raster raster) {
        if (document == null) return;
        WritableImage fxImage = new WritableImage(raster.width(), raster.height());
        fxImage.getPixelWriter().setPixels(0, 0, raster.width(), raster.height(),
                PixelFormat.getIntArgbInstance(), raster.pixels(), 0, raster.width());
        image.setImage(fxImage);
        image.setVisible(true);
        page = index;
        pages.setText((page + 1) + " / " + document.pageCount());
        previous.setDisable(page == 0);
        next.setDisable(page == document.pageCount() - 1);
        updateZoom();
        scroll.setVvalue(0);
        scroll.setHvalue(0.5);
    }

    private void changeZoom(double delta) {
        if (fit != FitMode.NONE) {
            zoom = displayRatio();
            fit = FitMode.NONE;
        }
        zoom = Math.max(0.1, Math.min(2.5, Math.round((zoom + delta) * 100) / 100.0));
        updateZoom();
    }

    private double displayRatio() {
        if (image.getImage() == null) return INITIAL_ZOOM;
        double widthRatio = Math.max(0.01,
                (scroll.getViewportBounds().getWidth() - 36) / image.getImage().getWidth());
        double heightRatio = Math.max(0.01,
                (scroll.getViewportBounds().getHeight() - 36) / image.getImage().getHeight());
        return switch (fit) {
            case NONE -> zoom;
            case WIDTH -> widthRatio;
            case PAGE -> Math.min(widthRatio, heightRatio);
        };
    }

    private void updateZoom() {
        if (image.getImage() == null) return;
        double ratio = displayRatio();
        image.setFitWidth(Math.max(1, image.getImage().getWidth() * ratio));
        zoomLabel.setText(Math.round(ratio * 100) + "%");
    }
}
