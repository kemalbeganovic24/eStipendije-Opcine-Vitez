package org.example.service;

import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Integrity;
import org.example.util.AppConfig;
import software.amazon.awssdk.core.exception.SdkException;

import java.io.IOException;
import java.io.InputStream;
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
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

/** Kopije PDF-ova u spremištu. Izvorni fajl koji student odabere nikad se ne mijenja. */
final class DraftFiles implements AutoCloseable {
    record Stored(String original, String safeName, String key, long size, String hash) {}

    private static final Pattern SAFE_NAME = Pattern.compile("[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}[.]pdf");
    private static final String R2_PREFIX = "r2/";
    private final Path folder;
    private final Supplier<FileStorageService> storageFactory;
    private FileStorageService storage;
    private final List<Path> created = new ArrayList<>();
    private final List<Path> removed = new ArrayList<>();
    private final List<R2Cleanup.Candidate> uploaded = new ArrayList<>();
    private final List<R2Cleanup.Candidate> detached = new ArrayList<>();

    static Path defaultFolder() {
        String directory = AppConfig.get("app.documents.dir");
        return directory == null ? Path.of(System.getProperty("user.home"), ".estipendija", "documents")
                : Path.of(directory);
    }

    DraftFiles(Path folder) {
        this(folder, null);
    }

    DraftFiles(Path folder, Supplier<FileStorageService> storageFactory) {
        this.folder = folder.toAbsolutePath().normalize();
        this.storageFactory = storageFactory;
    }

    private FileStorageService storage() {
        if (storage == null) {
            storage = storageFactory.get();
        }
        return storage;
    }

    @Override
    public void close() {
        if (storage != null) {
            storage.close();
        }
    }

    private static String prefix(long applicationId) {
        return "prijava-" + applicationId + "/";
    }

    private static boolean validRemoteKey(long applicationId, String key) {
        String expected = R2_PREFIX + prefix(applicationId);
        return key.startsWith(expected) && SAFE_NAME.matcher(key.substring(expected.length())).matches();
    }

    Stored store(long applicationId, Path source, long maximum) {
        long expectedSize = PdfValidation.checkSource(source, maximum);
        String name = source.getFileName().toString();
        String safeName = UUID.randomUUID() + ".pdf";
        boolean remote = storageFactory != null;
        String key = (remote ? R2_PREFIX : "") + prefix(applicationId) + safeName;
        try {
            Path copy = remote ? Files.createTempFile("estipendija-", ".pdf") : folder.resolve(key);
            if (!remote) {
                Files.createDirectories(copy.getParent());
                if (!safeParent(copy)) {
                    throw new IOException();
                }
            }
            try {
                String hash = copyAndValidate(source, copy, expectedSize, maximum);
                if (remote) {
                    upload(key, copy);
                }
                return new Stored(name, safeName, key, expectedSize, hash);
            } finally {
                if (remote) {
                    removeTemporaryCopy(copy);
                }
            }
        } catch (IOException exception) {
            throw new IllegalArgumentException("Ne mogu pročitati ili pohraniti PDF. Provjerite pristup datotekama.", exception);
        }
    }

    // Provjera, SHA-256 i upload koriste istu kopiju, čak i ako se izvornik izmijeni.
    private String copyAndValidate(Path source, Path copy, long expectedSize, long maximum) throws IOException {
        String name = source.getFileName().toString();
        MessageDigest digest = sha256();
        long size = 0;
        var mode = storageFactory == null ? CREATE_NEW : WRITE;
        try (var input = Files.newInputStream(source, NOFOLLOW_LINKS);
             var output = new DigestOutputStream(Files.newOutputStream(copy, mode, NOFOLLOW_LINKS), digest)) {
            if (storageFactory == null) {
                created.add(copy);
            }
            byte[] buffer = new byte[8192];
            int n;
            while ((n = input.read(buffer)) != -1) {
                size += n;
                PdfValidation.checkSize(name, size, maximum);
                output.write(buffer, 0, n);
            }
        }
        if (size != expectedSize) {
            throw new IllegalArgumentException("„" + name + "” je izmijenjen tokom kopiranja. Odaberite ga ponovo.");
        }
        PdfValidation.checkContent(copy, name);
        return HexFormat.of().formatHex(digest.digest());
    }

    private void upload(String key, Path copy) {
        try {
            storage().upload(key, copy, PdfValidation.MIME_TYPE);
            // I prvi INSERT može pasti prije nego što baza dodijeli ID.
            uploaded.add(new R2Cleanup.Candidate(key, null));
        } catch (SdkException | IllegalStateException | IllegalArgumentException exception) {
            throw new IllegalArgumentException("Slanje PDF-a u spremište nije uspjelo. Pokušajte ponovo.", exception);
        }
    }

    private static void removeTemporaryCopy(Path copy) {
        try {
            Files.deleteIfExists(copy);
        } catch (IOException exception) {
            System.getLogger(DraftFiles.class.getName()).log(System.Logger.Level.WARNING,
                    "Nije uspjelo uklanjanje privremene PDF kopije.");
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
        String key = document.storageKey();
        try {
            if (key.startsWith(R2_PREFIX)) {
                if (storageFactory == null || !validRemoteKey(applicationId, key)) {
                    return Integrity.UNAVAILABLE;
                }
                return verifyContent(storage().download(key), document);
            }
            Path path = resolve(applicationId, key);
            if (path == null || !safeParent(path) || !Files.isRegularFile(path, NOFOLLOW_LINKS)) {
                return Integrity.UNAVAILABLE;
            }
            if (Files.size(path) != document.sizeBytes()) {
                return Integrity.MISMATCH;
            }
            return verifyContent(Files.newInputStream(path, NOFOLLOW_LINKS), document);
        } catch (IOException | SdkException | IllegalStateException | IllegalArgumentException exception) {
            return Integrity.UNAVAILABLE;
        }
    }

    private static Integrity verifyContent(InputStream content, DraftDocument document) throws IOException {
        MessageDigest digest = sha256();
        try (var input = new DigestInputStream(content, digest)) {
            long size = input.transferTo(OutputStream.nullOutputStream());
            return size == document.sizeBytes()
                    && HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(document.sha256())
                    ? Integrity.VERIFIED : Integrity.MISMATCH;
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

    void removeAfterCommit(long applicationId, String key, long pdfId) {
        if (key.startsWith(R2_PREFIX)) {
            if (storageFactory == null || !validRemoteKey(applicationId, key)) {
                throw new IllegalArgumentException("Nije moguće sigurno ukloniti PDF iz spremišta ove prijave.");
            }
            detached.add(new R2Cleanup.Candidate(key, pdfId));
            return;
        }
        removeAfterCommit(applicationId, key);
    }

    void removeAfterCommit(long applicationId, String key) {
        Path path = resolve(applicationId, key);
        if (path != null) {
            removed.add(path);
        }
    }

    void finish(AccountTransaction.Outcome outcome, R2Cleanup cleanup) {
        finish(outcome);
        cleanup.finish(outcome, uploaded, detached, key -> storage().delete(key));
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
