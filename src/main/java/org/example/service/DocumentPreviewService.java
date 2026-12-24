package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.DocumentDao;
import org.example.model.RequiredDocument;
import org.example.model.SessionUser;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;
import software.amazon.awssdk.core.exception.SdkException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Read-only pregled priloga za administratora i komisiju (VES-138). */
public final class DocumentPreviewService {
    private static final Pattern SAFE_NAME =
            Pattern.compile("[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}[.]pdf");
    private final DocumentDao documents = new DocumentDao();
    private final AuditDao audit = new AuditDao();
    private final ConnectionProvider connections;
    private final Path localFolder;
    private final Supplier<FileStorageService> storageFactory;

    public DocumentPreviewService() {
        this(DatabaseConnection::getConnection, DraftFiles.defaultFolder(), FileStorageService::new);
    }

    DocumentPreviewService(ConnectionProvider connections, Path localFolder,
                           Supplier<FileStorageService> storageFactory) {
        this.connections = Objects.requireNonNull(connections);
        this.localFolder = Objects.requireNonNull(localFolder).toAbsolutePath().normalize();
        this.storageFactory = Objects.requireNonNull(storageFactory);
    }

    public DocumentPreview open(SessionUser actor, long applicationId, long documentId) throws SQLException {
        ApplicationReviewAccess.requireRole(actor);
        if (applicationId <= 0 || documentId <= 0) {
            throw new IllegalArgumentException("Odaberite ispravan dokument.");
        }
        // Ne držimo zaključane redove baze za vrijeme mrežnog preuzimanja.
        var metadata = AccountTransaction.runAuthorized(actor,
                c -> authorizedMetadata(c, actor, applicationId, documentId), connections);
        byte[] bytes = download(applicationId, metadata);
        var preview = new DocumentPreview(bytes, metadata.mimeType());
        AccountTransaction.runAuthorized(actor, c -> {
            if (!metadata.equals(authorizedMetadata(c, actor, applicationId, documentId))) {
                throw new IllegalArgumentException("Dokument je promijenjen. Osvježite detalje prijave.");
            }
            audit.log(c, actor.id(), "DOCUMENT_DOWNLOAD", "dokumenti_prijave", documentId,
                    "Preuzimanje sadržaja za pregled u aplikaciji.");
            return null;
        }, connections);
        Authorization.requireCurrentSession(actor);
        return preview;
    }

    /** Ponovna provjera prije prikaza sljedeće stranice već učitanog PDF-a. */
    public void checkAccess(SessionUser actor, long applicationId, long documentId) throws SQLException {
        ApplicationReviewAccess.requireRole(actor);
        AccountTransaction.runAuthorized(actor, c -> {
            authorizedMetadata(c, actor, applicationId, documentId);
            return null;
        }, connections);
    }

    private DocumentDao.PdfMetadata authorizedMetadata(Connection c, SessionUser actor,
                                                         long applicationId, long documentId) throws SQLException {
        ApplicationReviewAccess.requireApplication(c, actor, applicationId);
        var document = documents.findById(c, documentId)
                .filter(d -> Objects.equals(d.getPrijavaId(), applicationId))
                .orElseThrow(() -> new IllegalArgumentException("Dokument ne pripada odabranoj prijavi."));
        return documents.findPdfById(c, document.getPdfDatotekaId())
                .orElseThrow(() -> new IllegalArgumentException("Datoteka dokumenta nije dostupna."));
    }

    byte[] download(long applicationId, DocumentDao.PdfMetadata metadata) {
        if (!PdfValidation.MIME_TYPE.equals(metadata.mimeType())) {
            throw new IllegalArgumentException("Spremište trenutno podržava samo PDF priloge.");
        }
        long size = metadata.sizeBytes();
        if (size < 1 || size > RequiredDocument.MAX_PDF_BYTES) {
            throw new IllegalArgumentException("Veličina dokumenta nije dozvoljena.");
        }
        String key = metadata.storageKey();
        if (key != null && key.startsWith("demo/")) {
            throw new IllegalArgumentException("Ovo je demonstracijski zapis. Stvarna datoteka nije pohranjena.");
        }
        String prefix = "prijava-" + applicationId + "/";
        try {
            if (key != null && key.startsWith("r2/" + prefix)
                    && SAFE_NAME.matcher(key.substring(("r2/" + prefix).length())).matches()) {
                try (var storage = storageFactory.get(); var stream = storage.download(key)) {
                    return verifiedBytes(stream, metadata);
                }
            }
            if (key == null || !(SAFE_NAME.matcher(key).matches()
                    || key.startsWith(prefix) && SAFE_NAME.matcher(key.substring(prefix.length())).matches())) {
                throw new IllegalArgumentException("Ključ dokumenta nije ispravan.");
            }
            Path file = localFolder.resolve(key);
            Path root = localFolder.toRealPath();
            if (!Files.isRegularFile(file, NOFOLLOW_LINKS)
                    || !file.getParent().toRealPath().equals(root.resolve(key).getParent())) {
                throw new IOException("Local document is missing or unsafe");
            }
            try (var stream = Files.newInputStream(file, NOFOLLOW_LINKS)) {
                return verifiedBytes(stream, metadata);
            }
        } catch (IOException | SdkException | IllegalStateException ex) {
            throw new IllegalArgumentException("Dokument nije dostupan u spremištu. Provjerite konfiguraciju ili vezu.", ex);
        }
    }

    static byte[] verifiedBytes(InputStream input, DocumentDao.PdfMetadata metadata) throws IOException {
        long size = metadata.sizeBytes();
        if (size <= 0 || size > RequiredDocument.MAX_PDF_BYTES) {
            throw new IllegalArgumentException("Veličina dokumenta nije dozvoljena.");
        }
        var bytes = input.readNBytes((int) size + 1);
        if (bytes.length != size || !hash(bytes).equalsIgnoreCase(metadata.sha256())) {
            throw new IllegalArgumentException("Integritet dokumenta nije potvrđen. Pregled je zaustavljen.");
        }
        return bytes;
    }

    private static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
