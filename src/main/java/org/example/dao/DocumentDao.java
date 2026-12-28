package org.example.dao;

import org.example.model.ApplicationDocument;
import org.example.model.CiklusStudija;
import org.example.model.DraftDocument;
import org.example.model.DocumentPreviewEntry;
import org.example.model.HouseholdMember.IncomeType;
import org.example.model.OdnosiSeNa;
import org.example.model.RequiredDocument;
import org.example.model.StatusDokumenta;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

public final class DocumentDao {
    public record PdfMetadata(long id, String originalName, String safeName, String storageKey, long sizeBytes,
                              String mimeType, String sha256, long uploadedBy, LocalDateTime uploadedAt) {
    }

    public long insertPdf(Connection connection, String originalName, String safeName, String storageKey,
                          long sizeBytes, String mimeType, String sha256, long uploadedBy) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO pdf_datoteke (originalni_naziv, sigurni_naziv, storage_kljuc, velicina_bajta,
                                          mime_tip, sha256_hash, postavio_korisnik_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, originalName, safeName, storageKey, sizeBytes, mimeType, sha256, uploadedBy);
    }

    public Optional<PdfMetadata> findPdfById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM pdf_datoteke WHERE id = ?", row -> new PdfMetadata(
                row.getLong("id"), row.getString("originalni_naziv"), row.getString("sigurni_naziv"),
                row.getString("storage_kljuc"), row.getLong("velicina_bajta"), row.getString("mime_tip"),
                row.getString("sha256_hash"), row.getLong("postavio_korisnik_id"),
                row.getObject("postavljeno_at", LocalDateTime.class)), id);
    }

    public long insertRequirement(Connection connection, RequiredDocument requirement) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO zahtjevi_dokumenata (konkurs_id, kategorija_id, tip_dokumenta_id, obavezan, godina_od,
                    godina_do, ciklus_studija, maksimalno_bajta, odnosi_se_na, napomena, aktivan)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, requirement.getKonkursId(), requirement.getKategorijaId(), requirement.getTipDokumentaId(),
                requirement.isObavezan(), requirement.getGodinaOd(), requirement.getGodinaDo(), requirement.getCiklusStudija(),
                requirement.getMaksimalnoBajta(), requirement.getOdnosiSeNa(), requirement.getNapomena(), requirement.isAktivan());
    }

    public Optional<RequiredDocument> findRequirementById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM zahtjevi_dokumenata WHERE id = ?", DocumentDao::mapRequirement, id);
    }

    public List<RequiredDocument> findRequirementsByCompetitionId(Connection connection, long competitionId) throws SQLException {
        return JdbcQueries.findAll(connection, "SELECT * FROM zahtjevi_dokumenata WHERE konkurs_id = ? ORDER BY id",
                DocumentDao::mapRequirement, competitionId);
    }

    // Negativni ključ u nacrtu razlikuje dodatni prilog od službenog zahtjeva s istim ID-jem.
    // U obje tabele baza i dalje koristi vlastite pozitivne ključeve.
    public List<RequiredDocument> additionalRequirements(Connection connection, long competitionId) throws SQLException {
        try {
            return JdbcQueries.findAll(connection, """
                    SELECT id, tip_dokumenta_id, obavezan, napomena
                    FROM dodatni_zahtjevi_nacrta WHERE konkurs_id = ? ORDER BY id
                    """, row -> {
                var requirement = new RequiredDocument(competitionId, null, row.getInt("tip_dokumenta_id"),
                        row.getBoolean("obavezan"), null, null, null, null, OdnosiSeNa.STUDENT,
                        row.getString("napomena"), true);
                requirement.setId(-row.getLong("id"));
                return requirement;
            }, competitionId);
        } catch (SQLException error) {
            // Starije instalacije bez dodatnih priloga.
            if (error.getErrorCode() == 1146 && "42S02".equals(error.getSQLState())) return List.of();
            throw error;
        }
    }

    public long insertAdditional(Connection connection, ApplicationDocument document, long userId) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO dodatni_prilozi_nacrta
                    (prijava_id, zahtjev_dokumenta_id, redni_broj, verzija, pdf_datoteka_id)
                SELECT p.id, z.id, ?, ?, f.id FROM prijave p
                JOIN studenti s ON s.id = p.student_id
                JOIN dodatni_zahtjevi_nacrta z ON z.konkurs_id = p.konkurs_id
                JOIN pdf_datoteke f ON f.id = ? AND f.postavio_korisnik_id = s.korisnik_id
                WHERE p.id = ? AND p.status = 'DRAFT' AND z.id = ? AND s.korisnik_id = ?
                """, document.getRedniBroj(), document.getVerzija(), document.getPdfDatotekaId(),
                document.getPrijavaId(), -document.getZahtjevDokumentaId(), userId);
    }

    public long insertIncomeProof(Connection connection, ApplicationDocument document, IncomeType income, long userId)
            throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO dokazi_primanja_nacrta
                    (prijava_id, clan_domacinstva_id, vrsta_primanja, redni_broj, verzija, pdf_datoteka_id)
                SELECT p.id, m.id, ?, ?, ?, f.id FROM prijave p
                JOIN studenti s ON s.id = p.student_id
                JOIN clanovi_domacinstva m ON m.prijava_id = p.id
                JOIN pdf_datoteke f ON f.id = ? AND f.postavio_korisnik_id = s.korisnik_id
                WHERE p.id = ? AND p.status = 'DRAFT' AND m.id = ? AND s.korisnik_id = ?
                  AND EXISTS (SELECT 1 FROM primanja_clanova i WHERE i.clan_domacinstva_id = m.id AND i.vrsta_primanja = ?)
                """, income, document.getRedniBroj(), document.getVerzija(), document.getPdfDatotekaId(),
                document.getPrijavaId(), document.getClanDomacinstvaId(), userId, income);
    }

    public boolean updateRequirement(Connection connection, RequiredDocument requirement) throws SQLException {
        return JdbcQueries.modify(connection, """
                UPDATE zahtjevi_dokumenata SET kategorija_id = ?, tip_dokumenta_id = ?, obavezan = ?, godina_od = ?,
                    godina_do = ?, ciklus_studija = ?, maksimalno_bajta = ?, odnosi_se_na = ?, napomena = ?, aktivan = ?
                WHERE id = ?
                """, requirement.getKategorijaId(), requirement.getTipDokumentaId(), requirement.isObavezan(),
                requirement.getGodinaOd(), requirement.getGodinaDo(), requirement.getCiklusStudija(),
                requirement.getMaksimalnoBajta(), requirement.getOdnosiSeNa(), requirement.getNapomena(),
                requirement.isAktivan(), requirement.getId());
    }

    public boolean deleteRequirement(Connection connection, long id) throws SQLException {
        return JdbcQueries.modify(connection, "DELETE FROM zahtjevi_dokumenata WHERE id = ?", id);
    }

    public long insert(Connection connection, ApplicationDocument document) throws SQLException {
        return JdbcQueries.insert(connection, """
                INSERT INTO dokumenti_prijave (prijava_id, zahtjev_dokumenta_id, clan_domacinstva_id, redni_broj,
                                               verzija, pdf_datoteka_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """, document.getPrijavaId(), document.getZahtjevDokumentaId(), document.getClanDomacinstvaId(),
                document.getRedniBroj(), document.getVerzija(), document.getPdfDatotekaId());
    }

    public Optional<ApplicationDocument> findById(Connection connection, long id) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT * FROM dokumenti_prijave WHERE id = ?", DocumentDao::map, id);
    }

    public List<DraftDocument> findDraftDocuments(Connection connection, long applicationId) throws SQLException {
        return findDraftDocuments(connection, applicationId, false);
    }

    public List<DraftDocument> findDraftDocuments(Connection connection, long applicationId, boolean additional)
            throws SQLException {
        return loadVersions(connection, applicationId, additional, false);
    }

    public List<DraftDocument> findIncomeProofs(Connection connection, long applicationId) throws SQLException {
        return loadVersions(connection, applicationId, false, true);
    }

    private List<DraftDocument> loadVersions(Connection connection, long applicationId, boolean additional, boolean income)
            throws SQLException {
        record VersionRow(DraftDocument.Slot slot, int version, String name, long size, LocalDateTime createdAt,
                          String key, String hash) {}
        String table = income ? "dokazi_primanja_nacrta" : additional ? "dodatni_prilozi_nacrta" : "dokumenti_prijave";
        String member = additional ? "NULL" : "d.clan_domacinstva_id";
        String key = income ? "0 AS zahtjev_dokumenta_id, d.vrsta_primanja" : "d.zahtjev_dokumenta_id";
        var rows = JdbcQueries.findAll(connection, """
                SELECT %s, %s AS clan_domacinstva_id, d.redni_broj, d.verzija, d.kreiran_at,
                       f.originalni_naziv, f.velicina_bajta, f.storage_kljuc, f.sha256_hash
                FROM %s d JOIN pdf_datoteke f ON f.id = d.pdf_datoteka_id
                WHERE d.prijava_id = ?
                ORDER BY zahtjev_dokumenta_id, clan_domacinstva_id, d.redni_broj, d.verzija DESC
                """.formatted(key, member, table), row -> new VersionRow(new DraftDocument.Slot(
                        (additional ? -1 : 1) * row.getLong("zahtjev_dokumenta_id"),
                        row.getObject("clan_domacinstva_id", Long.class), row.getInt("redni_broj"),
                        income ? IncomeType.valueOf(row.getString("vrsta_primanja")) : null),
                        row.getInt("verzija"), row.getString("originalni_naziv"), row.getLong("velicina_bajta"),
                        row.getObject("kreiran_at", LocalDateTime.class), row.getString("storage_kljuc"), row.getString("sha256_hash")),
                applicationId);

        var bySlot = rows.stream().collect(Collectors.groupingBy(VersionRow::slot, LinkedHashMap::new, Collectors.toList()));
        return bySlot.values().stream().map(versions -> {
            var latest = versions.getFirst();
            var history = versions.stream().skip(1)
                    .map(v -> new DraftDocument.PreviousVersion(v.version(), v.name(), v.size(), v.createdAt()))
                    .toList();
            return new DraftDocument(latest.slot(), latest.name(), latest.version(), latest.size(), latest.key(),
                    latest.hash(), DraftDocument.Integrity.UNCHECKED, history);
        }).toList();
    }

    /** Prilozi iz tabela za nacrt nemaju red u dokumenti_prijave pa dobijaju negativne sintetičke ID-eve. */
    public static final long ADDITIONAL_OFFSET = 1_000_000_000L;

    public static long previewRowId(long documentId) {
        long value = Math.abs(documentId);
        return value > ADDITIONAL_OFFSET ? value - ADDITIONAL_OFFSET : value;
    }

    public static String previewEntity(long documentId) {
        if (documentId > 0) return "dokumenti_prijave";
        return Math.abs(documentId) > ADDITIONAL_OFFSET ? "dodatni_prilozi_nacrta" : "dokazi_primanja_nacrta";
    }

    public List<DocumentPreviewEntry> findPreviewEntries(Connection connection, long applicationId) throws SQLException {
        List<DocumentPreviewEntry> entries = new ArrayList<>(JdbcQueries.findAll(connection, """
                SELECT d.id, d.zahtjev_dokumenta_id, d.clan_domacinstva_id, d.redni_broj,
                       t.naziv AS tip, f.originalni_naziv, f.velicina_bajta,
                       d.verzija, f.postavljeno_at, d.status, d.napomena_komisije,
                       d.pregledao_korisnik_id, d.pregledano_at,
                       NOT EXISTS (
                           SELECT 1 FROM dokumenti_prijave noviji
                           WHERE noviji.prijava_id = d.prijava_id
                             AND noviji.zahtjev_dokumenta_id = d.zahtjev_dokumenta_id
                             AND noviji.subjekt_kljuc = d.subjekt_kljuc
                             AND noviji.redni_broj = d.redni_broj AND noviji.verzija > d.verzija
                       ) AS zadnja_verzija
                FROM dokumenti_prijave d
                JOIN pdf_datoteke f ON f.id = d.pdf_datoteka_id
                JOIN zahtjevi_dokumenata z ON z.id = d.zahtjev_dokumenta_id
                JOIN tipovi_dokumenata t ON t.id = z.tip_dokumenta_id
                WHERE d.prijava_id = ?
                ORDER BY d.zahtjev_dokumenta_id, d.clan_domacinstva_id, d.redni_broj, d.verzija DESC
                """, row -> new DocumentPreviewEntry(row.getLong("id"), row.getString("tip"),
                row.getString("originalni_naziv"), row.getLong("velicina_bajta"), row.getInt("verzija"),
                row.getObject("postavljeno_at", LocalDateTime.class),
                JdbcQueries.readEnum(row, "status", StatusDokumenta.class),
                row.getString("napomena_komisije"), row.getBoolean("zadnja_verzija"),
                row.getObject("pregledao_korisnik_id", Long.class),
                row.getObject("pregledano_at", LocalDateTime.class),
                new DraftDocument.Slot(row.getLong("zahtjev_dokumenta_id"),
                        row.getObject("clan_domacinstva_id", Long.class), row.getInt("redni_broj"))), applicationId));
        try {
            entries.addAll(JdbcQueries.findAll(connection, """
                    SELECT a.id, a.zahtjev_dokumenta_id, a.redni_broj, t.naziv AS tip, f.originalni_naziv,
                           f.velicina_bajta, a.verzija, f.postavljeno_at
                    FROM dodatni_prilozi_nacrta a
                    JOIN pdf_datoteke f ON f.id = a.pdf_datoteka_id
                    JOIN dodatni_zahtjevi_nacrta z ON z.id = a.zahtjev_dokumenta_id
                    JOIN tipovi_dokumenata t ON t.id = z.tip_dokumenta_id
                    WHERE a.prijava_id = ? ORDER BY a.zahtjev_dokumenta_id, a.redni_broj, a.verzija DESC
                    """, row -> new DocumentPreviewEntry(-(ADDITIONAL_OFFSET + row.getLong("id")),
                            "Dodatni prilog: " + row.getString("tip"), row.getString("originalni_naziv"),
                            row.getLong("velicina_bajta"), row.getInt("verzija"),
                            row.getObject("postavljeno_at", LocalDateTime.class), StatusDokumenta.NA_CEKANJU, null, false, null, null,
                            new DraftDocument.Slot(-row.getLong("zahtjev_dokumenta_id"), null, row.getInt("redni_broj"))),
                    applicationId));
            entries.addAll(JdbcQueries.findAll(connection, """
                    SELECT i.id, i.clan_domacinstva_id, i.redni_broj, i.vrsta_primanja, m.ime_prezime,
                           f.originalni_naziv, f.velicina_bajta, i.verzija,
                           f.postavljeno_at
                    FROM dokazi_primanja_nacrta i
                    JOIN pdf_datoteke f ON f.id = i.pdf_datoteka_id
                    JOIN clanovi_domacinstva m ON m.id = i.clan_domacinstva_id
                    WHERE i.prijava_id = ? ORDER BY i.clan_domacinstva_id, i.vrsta_primanja, i.redni_broj, i.verzija DESC
                    """, row -> new DocumentPreviewEntry(-row.getLong("id"),
                            "Dokaz primanja (" + incomeLabel(row.getString("vrsta_primanja")) + "): "
                                    + row.getString("ime_prezime"), row.getString("originalni_naziv"),
                            row.getLong("velicina_bajta"), row.getInt("verzija"),
                            row.getObject("postavljeno_at", LocalDateTime.class), StatusDokumenta.NA_CEKANJU, null, false, null, null,
                            new DraftDocument.Slot(0, row.getLong("clan_domacinstva_id"), row.getInt("redni_broj"),
                                    IncomeType.valueOf(row.getString("vrsta_primanja")))),
                    applicationId));
        } catch (SQLException error) {
            // Starije instalacije bez tabela za nacrt.
            if (!(error.getErrorCode() == 1146 && "42S02".equals(error.getSQLState()))) throw error;
        }
        return entries;
    }

    private static String incomeLabel(String type) {
        return switch (type) {
            case "PLATA" -> "plata";
            case "PENZIJA" -> "penzija";
            case "SOCIJALNA_POMOC" -> "socijalna pomoć";
            case "HONORAR" -> "honorar";
            default -> "ostalo";
        };
    }

    /** PDF za pregled: službeni dokument (ID > 0) ili prilog iz tabela za nacrt (ID < 0). */
    public Optional<Long> findPreviewPdfId(Connection connection, long applicationId, long documentId)
            throws SQLException {
        if (documentId > 0) {
            return findById(connection, documentId)
                    .filter(d -> Objects.equals(d.getPrijavaId(), applicationId))
                    .map(ApplicationDocument::getPdfDatotekaId);
        }
        String table = previewEntity(documentId);
        return JdbcQueries.findOne(connection,
                "SELECT pdf_datoteka_id FROM " + table + " WHERE id = ? AND prijava_id = ?",
                row -> row.getLong(1), previewRowId(documentId), applicationId);
    }

    public List<ApplicationDocument> findByApplicationId(Connection connection, long applicationId) throws SQLException {
        return JdbcQueries.findAll(connection, """
                SELECT * FROM dokumenti_prijave WHERE prijava_id = ?
                ORDER BY zahtjev_dokumenta_id, clan_domacinstva_id, redni_broj, verzija, id
                """, DocumentDao::map, applicationId);
    }

    public record RemovedDocument(long pdfId, String key, boolean pdfDeleted) {}

    public List<RemovedDocument> removeDraftDocument(Connection connection, long applicationId, DraftDocument.Slot slot,
                                                     long userId) throws SQLException {
        record File(long id, String key) {}
        boolean additional = slot.requirementId() < 0;
        boolean income = slot.incomeType() != null;
        String table = income ? "dokazi_primanja_nacrta" : additional ? "dodatni_prilozi_nacrta" : "dokumenti_prijave";
        String pending = additional || income ? "" : " AND d.status = 'NA_CEKANJU'";
        String subject = income ? "d.clan_domacinstva_id" : additional ? "0" : "d.subjekt_kljuc";
        String key = income ? "d.vrsta_primanja" : "d.zahtjev_dokumenta_id";
        List<File> files = JdbcQueries.findAll(connection, """
                SELECT f.id, f.storage_kljuc FROM %s d
                JOIN prijave p ON p.id = d.prijava_id JOIN pdf_datoteke f ON f.id = d.pdf_datoteka_id
                WHERE p.id = ? AND p.status = 'DRAFT'%s
                  AND %s = ? AND %s = ?
                  AND d.redni_broj = ? AND f.postavio_korisnik_id = ?
                ORDER BY f.id FOR UPDATE
                """.formatted(table, pending, key, subject), row -> new File(row.getLong(1), row.getString(2)),
                applicationId, income ? slot.incomeType().name() : Math.abs(slot.requirementId()),
                slot.memberKey() == null ? 0L : slot.memberKey(), slot.number(), userId);
        List<RemovedDocument> removed = new ArrayList<>();
        for (File file : files) {
            if (!JdbcQueries.modify(connection, additional || income ?
                    "DELETE FROM " + table + " WHERE prijava_id = ? AND pdf_datoteka_id = ?" : """
                    DELETE FROM dokumenti_prijave WHERE prijava_id = ? AND pdf_datoteka_id = ? AND status = 'NA_CEKANJU'
                    """, applicationId, file.id())) {
                throw new SQLException("Prilog je u međuvremenu izmijenjen.");
            }
            boolean deleted = JdbcQueries.modify(connection, """
                    DELETE FROM pdf_datoteke
                    WHERE id = ? AND postavio_korisnik_id = ?
                      AND NOT EXISTS (SELECT 1 FROM dokumenti_prijave WHERE pdf_datoteka_id = ?)
                      AND NOT EXISTS (SELECT 1 FROM zalbe WHERE prilog_pdf_id = ?)
                      AND NOT EXISTS (SELECT 1 FROM ugovori WHERE pdf_datoteka_id = ?)
                      AND NOT EXISTS (SELECT 1 FROM backup_evidencija WHERE storage_kljuc = ?)
                    """, file.id(), userId, file.id(), file.id(), file.id(), file.key());
            removed.add(new RemovedDocument(file.id(), file.key(), deleted));
        }
        return removed;
    }

    /** Sve veze na PDF vode preko kataloga. Backup koristi ključ direktno. */
    public boolean isStorageKeyReferencedForUpdate(Connection connection, String key) throws SQLException {
        return JdbcQueries.findOne(connection, "SELECT id FROM pdf_datoteke WHERE storage_kljuc = ? FOR UPDATE",
                row -> row.getLong(1), key).isPresent()
                || JdbcQueries.findOne(connection, "SELECT id FROM backup_evidencija WHERE storage_kljuc = ? FOR UPDATE",
                row -> row.getLong(1), key).isPresent();
    }

    public boolean lockPendingLatestForReview(Connection connection, long applicationId, long documentId)
            throws SQLException {
        return JdbcQueries.findOne(connection, """
                SELECT d.id FROM dokumenti_prijave d
                WHERE d.prijava_id = ? AND d.id = ? AND d.status = 'NA_CEKANJU'
                  AND NOT EXISTS (
                      SELECT 1 FROM dokumenti_prijave noviji
                      WHERE noviji.prijava_id = d.prijava_id
                        AND noviji.zahtjev_dokumenta_id = d.zahtjev_dokumenta_id
                        AND noviji.subjekt_kljuc = d.subjekt_kljuc
                        AND noviji.redni_broj = d.redni_broj AND noviji.verzija > d.verzija
                  )
                FOR UPDATE
                """, row -> row.getLong(1), applicationId, documentId).isPresent();
    }

    public boolean review(Connection connection, long id, StatusDokumenta decision, String note, long reviewerId)
            throws SQLException {
        if (decision == null || decision == StatusDokumenta.NA_CEKANJU) {
            throw new IllegalArgumentException("Potrebna je odluka o dokumentu.");
        }
        return JdbcQueries.modify(connection, """
                UPDATE dokumenti_prijave SET status = ?, napomena_komisije = ?, pregledao_korisnik_id = ?
                WHERE id = ? AND status = 'NA_CEKANJU'
                """, decision, note, reviewerId, id);
    }

    private static ApplicationDocument map(ResultSet row) throws SQLException {
        ApplicationDocument document = new ApplicationDocument(row.getLong("prijava_id"), row.getLong("zahtjev_dokumenta_id"),
                row.getObject("clan_domacinstva_id", Long.class), row.getLong("pdf_datoteka_id"));
        document.setId(row.getLong("id"));
        document.setRedniBroj(row.getInt("redni_broj"));
        document.setVerzija(row.getInt("verzija"));
        document.setStatus(JdbcQueries.readEnum(row, "status", StatusDokumenta.class));
        document.setNapomenaKomisije(row.getString("napomena_komisije"));
        document.setPregledaoKorisnikId(row.getObject("pregledao_korisnik_id", Long.class));
        document.setPregledanoAt(row.getObject("pregledano_at", LocalDateTime.class));
        document.setKreiranAt(row.getObject("kreiran_at", LocalDateTime.class));
        return document;
    }

    private static RequiredDocument mapRequirement(ResultSet row) throws SQLException {
        RequiredDocument requirement = new RequiredDocument(row.getLong("konkurs_id"),
                row.getObject("kategorija_id", Long.class), row.getInt("tip_dokumenta_id"), row.getBoolean("obavezan"),
                row.getObject("godina_od", Integer.class), row.getObject("godina_do", Integer.class),
                JdbcQueries.readEnum(row, "ciklus_studija", CiklusStudija.class), row.getObject("maksimalno_bajta", Long.class),
                JdbcQueries.readEnum(row, "odnosi_se_na", OdnosiSeNa.class), row.getString("napomena"), row.getBoolean("aktivan"));
        requirement.setId(row.getLong("id"));
        return requirement;
    }
}
