package org.example.service;

import org.apache.pdfbox.Loader;
import org.example.util.AppConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static java.nio.file.StandardOpenOption.CREATE_NEW;

/** Kopije PDF-ova u spremištu. Izvorni fajl koji student odabere nikad se ne mijenja. */
final class DraftFiles {
    record Stored(String original, String key, long size, String hash) {}

    private final Path folder;
    private final List<Path> created = new ArrayList<>();
    private final List<Path> removed = new ArrayList<>();

    static Path defaultFolder() {
        String directory = AppConfig.get("app.documents.dir");
        return directory == null ? Path.of(System.getProperty("user.home"), ".estipendija", "documents")
                : Path.of(directory);
    }

    DraftFiles(Path folder) {
        this.folder = folder;
    }

    Stored store(Path source, Long maximum) {
        if (!Files.isRegularFile(source)) {
            throw new IllegalArgumentException("Odabrana datoteka nije dostupna. Odaberite je ponovo.");
        }
        String name = source.getFileName().toString();
        if (name.length() > 255 || !name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new IllegalArgumentException("Odaberite PDF s nazivom do 255 znakova.");
        }
        String key = UUID.randomUUID() + ".pdf";
        Path copy = folder.resolve(key);
        try {
            Files.createDirectories(folder);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long size = 0;
            try (var input = Files.newInputStream(source);
                 var output = new DigestOutputStream(Files.newOutputStream(copy, CREATE_NEW), digest)) {
                created.add(copy);
                byte[] buffer = new byte[8192];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    size += n;
                    if (maximum != null && size > maximum) {
                        throw new IllegalArgumentException("Dokument „" + name + "” je veći od dozvoljene veličine.");
                    }
                    output.write(buffer, 0, n);
                }
            }
            try (var pdf = Loader.loadPDF(copy.toFile())) {
                if (pdf.isEncrypted() || pdf.getNumberOfPages() < 1) {
                    throw new IOException();
                }
            } catch (IOException exception) {
                throw new IllegalArgumentException("Dokument „" + name + "” nije čitljiv PDF bez lozinke.");
            }
            return new Stored(name, key, size, HexFormat.of().formatHex(digest.digest()));
        } catch (IOException exception) {
            throw new IllegalArgumentException("Ne mogu pročitati ili pohraniti PDF. Provjerite pristup datotekama.");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    void removeAfterCommit(String key) {
        // Brišemo samo naše generisane nazive, nikad proizvoljnu putanju iz baze.
        if (key.matches("[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}[.]pdf")) {
            removed.add(folder.resolve(key));
        }
    }

    void finish(boolean committed) {
        for (Path path : committed ? removed : created) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException exception) {
                System.getLogger(DraftFiles.class.getName()).log(System.Logger.Level.WARNING,
                        "Nije uspjelo uklanjanje neiskorištene PDF kopije.");
            }
        }
    }
}
