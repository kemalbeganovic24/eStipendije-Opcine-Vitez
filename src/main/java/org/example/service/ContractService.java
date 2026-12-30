package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.ContractDao;
import org.example.dao.ContractTemplateDao;
import org.example.dao.ContractViewDao;
import org.example.dao.DocumentDao;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusUgovora;
import org.example.model.Ugovor;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/** Ugovori o stipendiranju: šabloni, kreiranje za dobitnike, PDF iz šablona i statusi (samo administrator). */
public final class ContractService {
    public static final int MAX_INSTALLMENTS = 120;
    private static final long PDF_LIMIT = 5L * 1024 * 1024;
    private final ContractDao contracts = new ContractDao();
    private final ContractTemplateDao templates = new ContractTemplateDao();
    private final ContractViewDao views = new ContractViewDao();
    private final DocumentDao documents = new DocumentDao();
    private final AuditDao audit = new AuditDao();
    private final ConnectionProvider connections;
    private final Path folder;
    private final Supplier<FileStorageService> storage;

    public ContractService() {
        this(DatabaseConnection::getConnection, DraftFiles.defaultFolder(), FileStorageService::new);
    }

    ContractService(ConnectionProvider connections, Path folder, Supplier<FileStorageService> storage) {
        this.connections = Objects.requireNonNull(connections);
        this.folder = Objects.requireNonNull(folder);
        this.storage = storage;
    }

    // ---- Šabloni ----

    public List<ContractTemplateDao.Template> templates(SessionUser actor) throws SQLException {
        requireAdmin(actor);
        return AccountTransaction.runAuthorized(actor, templates::findAll, connections);
    }

    /** Svaki spremljeni sadržaj je nova verzija istog naziva, jer se korišteni šablon ne mijenja. */
    public long saveTemplate(SessionUser actor, String name, String content) throws SQLException {
        requireAdmin(actor);
        String title = required(name, "Unesite naziv šablona.");
        String text = required(content, "Unesite tekst šablona.");
        var unknown = ContractRenderer.unknownPlaceholders(text);
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("Nepoznati placeholderi u šablonu: " + String.join(", ", unknown));
        }
        return AccountTransaction.runAuthorized(actor, c -> {
            int version = templates.nextVersion(c, title);
            long id = templates.insert(c, title, version, text, actor.id());
            audit.log(c, actor.id(), "INSERT", "sabloni_ugovora", id, "Šablon ugovora, verzija " + version + ".");
            return id;
        }, connections);
    }

    public void deactivateTemplate(SessionUser actor, long templateId) throws SQLException {
        requireAdmin(actor);
        AccountTransaction.runAuthorized(actor, c -> {
            if (!templates.deactivate(c, templateId)) {
                throw new IllegalArgumentException("Šablon je već neaktivan ili ne postoji.");
            }
            audit.log(c, actor.id(), "UPDATE", "sabloni_ugovora", templateId, "Šablon ugovora deaktiviran.");
            return null;
        }, connections);
    }

    /** PDF odabranog šablona sa izmišljenim podacima, samo za pregled. Ništa se ne upisuje u bazu. */
    public void previewTemplate(SessionUser actor, long templateId, Path target) throws SQLException {
        requireAdmin(actor);
        var template = AccountTransaction.runAuthorized(actor, c -> templates.findById(c, templateId)
                .orElseThrow(() -> new IllegalArgumentException("Šablon nije pronađen.")), connections);
        java.util.Map<String, String> sample = new java.util.LinkedHashMap<>();
        sample.put("broj_ugovora", "PRIMJER-0001");
        sample.put("datum_ugovora", java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy.")));
        sample.put("student_ime_prezime", "Ime Prezime");
        sample.put("student_adresa", "Ulica bb");
        sample.put("student_mjesto", "Vitez");
        sample.put("broj_racuna", "1234567890123456");
        sample.put("naziv_banke", "Primjer banka");
        sample.put("kategorija", "Kategorija A");
        sample.put("konkurs", "Konkurs za stipendije");
        sample.put("akademska_godina", "2026/2027");
        sample.put("mjesecni_iznos", "150,00 KM");
        sample.put("broj_rata", "10");
        sample.put("ukupni_iznos", "1500,00 KM");
        sample.put("protokol_prijave", "PRIMJER-1");
        try {
            ContractPdf.write(target, ContractRenderer.render(template.content(), sample));
        } catch (IOException error) {
            throw new IllegalArgumentException("Ne mogu spremiti PDF na odabrano mjesto.", error);
        }
    }

    // ---- Ugovori ----

    public List<ContractViewDao.Candidate> candidates(SessionUser actor) throws SQLException {
        requireAdmin(actor);
        return AccountTransaction.runAuthorized(actor, views::findCandidates, connections);
    }

    public List<ContractViewDao.Row> contracts(SessionUser actor) throws SQLException {
        requireAdmin(actor);
        return AccountTransaction.runAuthorized(actor, views::findRows, connections);
    }

    public long create(SessionUser actor, long itemId, long templateId, LocalDate contractDate, BigDecimal monthly,
                       int installments) throws SQLException {
        requireAdmin(actor);
        if (contractDate == null) throw new IllegalArgumentException("Odaberite datum ugovora.");
        validateTerms(monthly, installments);
        try {
            return AccountTransaction.runAuthorized(actor, c -> {
                var candidate = views.findCandidate(c, itemId).orElseThrow(() -> new IllegalArgumentException(
                        "Student nije dobitnik na objavljenoj konačnoj listi ili već ima ugovor."));
                if (candidate.account() == null || candidate.account().strip().length() < 10
                        || candidate.bank() == null || candidate.bank().isBlank()) {
                    throw new IllegalArgumentException(
                            "Student nema unesen broj računa i naziv banke. Podatke unosi student u profilu.");
                }
                var template = templates.findById(c, templateId).filter(ContractTemplateDao.Template::active)
                        .orElseThrow(() -> new IllegalArgumentException("Odaberite aktivan šablon ugovora."));
                String number = "UG-" + contractDate.getYear() + "-"
                        + String.format("%04d", views.nextContractSequence(c));
                var contract = new Ugovor(candidate.applicationId(), candidate.itemId(), template.id(), number,
                        candidate.account().strip(), candidate.bank().strip(), contractDate,
                        monthly.setScale(2, java.math.RoundingMode.HALF_UP), installments, actor.id());
                long id = contracts.insert(c, contract);
                audit.log(c, actor.id(), "INSERT", "ugovori", id, "Kreiran ugovor " + number + ".");
                return id;
            }, connections);
        } catch (SQLException error) {
            throw KonkursSqlErrors.translate(error);
        }
    }

    /** Popunjava šablon podacima iz baze, pravi PDF i sprema ga. Dozvoljeno dok ugovor nije potpisan. */
    public void generatePdf(SessionUser actor, long contractId) throws SQLException {
        requireAdmin(actor);
        Path temp = null;
        try (var files = new DraftFiles(folder, storage)) {
            temp = Files.createTempFile("ugovor-", ".pdf");
            Path pdf = temp;
            AccountTransaction.runAuthorized(actor, c -> {
                var contract = contracts.findById(c, contractId)
                        .orElseThrow(() -> new IllegalArgumentException("Ugovor nije pronađen."));
                if (contract.getStatus() != StatusUgovora.NACRT && contract.getStatus() != StatusUgovora.PRIPREMLJEN) {
                    throw new IllegalArgumentException("PDF se može praviti samo prije potpisivanja ugovora.");
                }
                var template = templates.findById(c, contract.getSablonId())
                        .orElseThrow(() -> new IllegalArgumentException("Šablon ugovora nije pronađen."));
                var data = views.findRenderData(c, contractId)
                        .orElseThrow(() -> new IllegalArgumentException("Podaci ugovora nisu pronađeni."));
                String text = ContractRenderer.render(template.content(), ContractRenderer.values(data));
                try {
                    ContractPdf.write(pdf, text);
                } catch (IOException error) {
                    throw new IllegalStateException("PDF ugovora nije napravljen.", error);
                }
                var stored = files.store(data.applicationId(), pdf, PDF_LIMIT);
                long pdfId = documents.insertPdf(c, contract.getBrojUgovora() + ".pdf", stored.safeName(),
                        stored.key(), stored.size(), PdfValidation.MIME_TYPE, stored.hash(), actor.id());
                if (!contracts.updateStatus(c, contractId, contract.getStatus(), StatusUgovora.PRIPREMLJEN, null,
                        pdfId)) {
                    throw new IllegalArgumentException("Status ugovora je promijenjen. Osvježite prikaz.");
                }
                audit.log(c, actor.id(), "STATUS_CHANGE", "ugovori", contractId,
                        "Generisan PDF ugovora " + contract.getBrojUgovora() + ".");
                return null;
            }, connections);
        } catch (IOException error) {
            throw new IllegalStateException("Privremeni PDF nije napravljen.", error);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // Privremeni fajl ostaje u sistemskom temp folderu.
                }
            }
        }
    }

    /** Preuzima spremljeni PDF ugovora u odabrani fajl. */
    public void downloadPdf(SessionUser actor, long contractId, Path target) throws SQLException {
        requireAdmin(actor);
        var found = AccountTransaction.runAuthorized(actor, c -> {
            var contract = contracts.findById(c, contractId)
                    .orElseThrow(() -> new IllegalArgumentException("Ugovor nije pronađen."));
            if (contract.getPdfDatotekaId() == null) {
                throw new IllegalArgumentException("Za ugovor još nije napravljen PDF.");
            }
            var metadata = documents.findPdfById(c, contract.getPdfDatotekaId())
                    .orElseThrow(() -> new IllegalArgumentException("PDF ugovora nije pronađen."));
            return new Object[] {contract.getPrijavaId(), metadata};
        }, connections);
        var previewer = new DocumentPreviewService(connections, folder, storage);
        byte[] bytes = previewer.download((Long) found[0], (DocumentDao.PdfMetadata) found[1]);
        try {
            Files.write(target, bytes);
        } catch (IOException error) {
            throw new IllegalArgumentException("Ne mogu spremiti PDF na odabrano mjesto.", error);
        }
    }

    public void markSigned(SessionUser actor, long contractId, LocalDate signedOn) throws SQLException {
        requireAdmin(actor);
        if (signedOn == null) throw new IllegalArgumentException("Unesite datum potpisivanja.");
        transition(actor, contractId, StatusUgovora.PRIPREMLJEN, StatusUgovora.POTPISAN, signedOn,
                "Ugovor je potpisan.", "Potpisati se može samo ugovor sa napravljenim PDF-om (status Pripremljen).");
    }

    public void activate(SessionUser actor, long contractId) throws SQLException {
        requireAdmin(actor);
        transition(actor, contractId, StatusUgovora.POTPISAN, StatusUgovora.AKTIVAN, null,
                "Ugovor je aktiviran.", "Aktivirati se može samo potpisan ugovor.");
    }

    public void complete(SessionUser actor, long contractId) throws SQLException {
        requireAdmin(actor);
        transition(actor, contractId, StatusUgovora.AKTIVAN, StatusUgovora.ZAVRSEN, null,
                "Ugovor je završen.", "Završiti se može samo aktivan ugovor.");
    }

    public void terminate(SessionUser actor, long contractId) throws SQLException {
        requireAdmin(actor);
        try {
            AccountTransaction.runAuthorized(actor, c -> {
                var contract = contracts.findById(c, contractId)
                        .orElseThrow(() -> new IllegalArgumentException("Ugovor nije pronađen."));
                if (contract.getStatus() == StatusUgovora.ZAVRSEN || contract.getStatus() == StatusUgovora.RASKINUT) {
                    throw new IllegalArgumentException("Ugovor je već završen ili raskinut.");
                }
                contracts.updateStatus(c, contractId, contract.getStatus(), StatusUgovora.RASKINUT,
                        contract.getDatumPotpisivanja(), contract.getPdfDatotekaId());
                audit.log(c, actor.id(), "STATUS_CHANGE", "ugovori", contractId, "Ugovor je raskinut.");
                return null;
            }, connections);
        } catch (SQLException error) {
            throw KonkursSqlErrors.translate(error);
        }
    }

    private void transition(SessionUser actor, long contractId, StatusUgovora from, StatusUgovora to,
                            LocalDate signedOn, String description, String wrongStatus) throws SQLException {
        try {
            AccountTransaction.runAuthorized(actor, c -> {
                var contract = contracts.findById(c, contractId)
                        .orElseThrow(() -> new IllegalArgumentException("Ugovor nije pronađen."));
                if (contract.getStatus() != from) throw new IllegalArgumentException(wrongStatus);
                LocalDate signing = signedOn != null ? signedOn : contract.getDatumPotpisivanja();
                if (signedOn != null && signedOn.isBefore(contract.getDatumUgovora())) {
                    throw new IllegalArgumentException("Datum potpisivanja ne može biti prije datuma ugovora.");
                }
                if (!contracts.updateStatus(c, contractId, from, to, signing, contract.getPdfDatotekaId())) {
                    throw new IllegalArgumentException("Status ugovora je promijenjen. Osvježite prikaz.");
                }
                audit.log(c, actor.id(), "STATUS_CHANGE", "ugovori", contractId, description);
                return null;
            }, connections);
        } catch (SQLException error) {
            throw KonkursSqlErrors.translate(error);
        }
    }

    static void validateTerms(BigDecimal monthly, int installments) {
        if (monthly == null || monthly.signum() <= 0) {
            throw new IllegalArgumentException("Mjesečni iznos mora biti veći od nule.");
        }
        if (monthly.scale() > 2 && monthly.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Iznos može imati najviše dvije decimale.");
        }
        if (installments < 1 || installments > MAX_INSTALLMENTS) {
            throw new IllegalArgumentException("Broj rata mora biti između 1 i " + MAX_INSTALLMENTS + ".");
        }
    }

    private static String required(String value, String message) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(message);
        return value.strip();
    }

    private static void requireAdmin(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.ADMIN) throw Authorization.accessDenied();
    }

}
