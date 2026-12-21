package org.example.service;

import org.apache.pdfbox.Loader;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Integrity;
import org.example.util.AppConfig;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.CREATE_NEW;

/** Kopije PDF-ova u spremištu. Izvorni fajl koji student odabere nikad se ne mijenja. */
final class DraftFiles {
    record Stored(String original, String safeName, String key, long size, String hash) {}

    private static final Pattern SAFE_NAME = Pattern.compile("[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}[.]pdf");
    private final Path folder;
    private final List<Path> created = new ArrayList<>();
    private final List<Path> removed = new ArrayList<>();

    static Path defaultFolder() {
        String directory = AppConfig.get("app.documents.dir");
        return directory == null ? Path.of(System.getProperty("user.home"), ".estipendija", "documents")
                : Path.of(directory);
    }

    DraftFiles(Path folder) {
        this.folder = folder.toAbsolutePath().normalize();
    }

    private static String prefix(long applicationId) {
        return "prijava-" + applicationId + "/";
    }

    Stored store(long applicationId, Path source, long maximum) {
        if (!Files.isRegularFile(source, NOFOLLOW_LINKS)) {
            throw new IllegalArgumentException("Odabrana datoteka nije dostupna. Odaberite je ponovo.");
        }
        String name = source.getFileName().toString();
        if (name.length() > 255 || !name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new IllegalArgumentException("Odaberite PDF s nazivom do 255 znakova.");
        }
        String safeName = UUID.randomUUID() + ".pdf";
        String key = prefix(applicationId) + safeName;
        Path copy = folder.resolve(key);
        try {
            Files.createDirectories(copy.getParent());
            if (!safeParent(copy)) {
                throw new IOException();
            }
            MessageDigest digest = sha256();
            long size = 0;
            try (var input = Files.newInputStream(source, NOFOLLOW_LINKS);
                 var output = new DigestOutputStream(Files.newOutputStream(copy, CREATE_NEW), digest)) {
                created.add(copy);
                byte[] buffer = new byte[8192];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    size += n;
                    if (size > maximum) {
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
            return new Stored(name, safeName, key, size, HexFormat.of().formatHex(digest.digest()));
        } catch (IOException exception) {
            throw new IllegalArgumentException("Ne mogu pročitati ili pohraniti PDF. Provjerite pristup datotekama.");
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    Integrity verify(long applicationId, DraftDocument document) {
        Path path = resolve(applicationId, document.storageKey());
        try {
            if (path == null || !safeParent(path) || !Files.isRegularFile(path, NOFOLLOW_LINKS)) {
                return Integrity.UNAVAILABLE;
            }
            if (Files.size(path) != document.sizeBytes()) {
                return Integrity.MISMATCH;
            }
            MessageDigest digest = sha256();
            try (var input = new DigestInputStream(Files.newInputStream(path, NOFOLLOW_LINKS), digest)) {
                input.transferTo(OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(document.sha256())
                    ? Integrity.VERIFIED : Integrity.MISMATCH;
        } catch (IOException exception) {
            return Integrity.UNAVAILABLE;
        }
    }

    // Stariji nacrti imaju samo UUID.pdf. Nove putanje moraju pripadati baš ovoj prijavi.
    private Path resolve(long applicationId, String key) {
        String prefix = prefix(applicationId);
        String name = key.startsWith(prefix) ? key.substring(prefix.length()) : key;
        return SAFE_NAME.matcher(name).matches() ? folder.resolve(key) : null;
    }

    private boolean safeParent(Path path) throws IOException {
        Path parent = path.getParent();
        return parent.equals(folder) || Files.isDirectory(parent, NOFOLLOW_LINKS)
                && folder.toRealPath().resolve(parent.getFileName()).equals(parent.toRealPath());
    }

    void removeAfterCommit(long applicationId, String key) {
        Path path = resolve(applicationId, key);
        if (path != null) {
            removed.add(path);
        }
    }

    void finish(AccountTransaction.Outcome outcome) {
        if (outcome == AccountTransaction.Outcome.UNKNOWN) {
            // Sačuvaj obje kopije dok se ne utvrdi koje su ostale u bazi.
            return;
        }
        for (Path path : outcome == AccountTransaction.Outcome.COMMITTED ? removed : created) {
            try {
                if (safeParent(path) && Files.isRegularFile(path, NOFOLLOW_LINKS)) {
                    Files.deleteIfExists(path);
                    if (!path.getParent().equals(folder)) {
                        Files.deleteIfExists(path.getParent());
                    }
                }
            } catch (DirectoryNotEmptyException ignored) {
                // Ostali prilozi ove prijave još koriste direktorij.
            } catch (IOException exception) {
                System.getLogger(DraftFiles.class.getName()).log(System.Logger.Level.WARNING,
                        "Nije uspjelo uklanjanje neiskorištene PDF kopije.");
            }
        }
    }
}
