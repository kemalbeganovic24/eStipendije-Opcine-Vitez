package org.example.service;

import org.example.dao.AuditDao;
import org.example.dao.CategoryDao;
import org.example.dao.CommitteeDao;
import org.example.dao.CompetitionDao;
import org.example.dao.CriterionDao;
import org.example.dao.DocumentDao;
import org.example.dao.ReferenceDao;
import org.example.dao.ScaleDao;
import org.example.dao.UserDao;
import org.example.model.AuthUser;
import org.example.model.DokumentObrasca;
import org.example.model.PredlozakKategorije;
import org.example.model.IzvorBodovanja;
import org.example.model.Kategorija;
import org.example.model.KomisijaClan;
import org.example.model.Konkurs;
import org.example.model.Kriterij;
import org.example.model.RequiredDocument;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.SkalaInterval;
import org.example.model.StatusKonkursa;
import org.example.model.TipDokumenta;
import org.example.model.TipKriterija;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;
import org.example.util.DateTimes;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Administrator postavlja konkurs: osnovni podaci, kategorije, kriteriji bodovanja (sa skalama), zahtijevani
 * dokumenti i komisija. Status ide NACRT → OTVOREN → ZATVOREN.
 *
 * <p>Struktura konkursa (osnovno, kategorije, kriteriji, dokumenti) mijenja se samo dok je konkurs NACRT.
 * Komisija se može mijenjati i nakon otvaranja. Sve izmjene su u transakciji i upisuju se u audit log.
 */
public class KonkursService {

    private final CompetitionDao competitions;
    private final CategoryDao categories;
    private final CriterionDao criteria;
    private final ScaleDao scales;
    private final DocumentDao documents;
    private final CommitteeDao committee;
    private final ReferenceDao references;
    private final UserDao users;
    private final AuditDao audit;
    private final ConnectionProvider connectionProvider;

    public KonkursService() {
        this(new CompetitionDao(), new CategoryDao(), new CriterionDao(), new ScaleDao(), new DocumentDao(),
                new CommitteeDao(), new ReferenceDao(), new UserDao(), new AuditDao(),
                DatabaseConnection::getConnection);
    }

    KonkursService(CompetitionDao competitions, CategoryDao categories, CriterionDao criteria, ScaleDao scales,
                   DocumentDao documents, CommitteeDao committee, ReferenceDao references, UserDao users,
                   AuditDao audit, ConnectionProvider connectionProvider) {
        this.competitions = Objects.requireNonNull(competitions);
        this.categories = Objects.requireNonNull(categories);
        this.criteria = Objects.requireNonNull(criteria);
        this.scales = Objects.requireNonNull(scales);
        this.documents = Objects.requireNonNull(documents);
        this.committee = Objects.requireNonNull(committee);
        this.references = Objects.requireNonNull(references);
        this.users = Objects.requireNonNull(users);
        this.audit = Objects.requireNonNull(audit);
        this.connectionProvider = Objects.requireNonNull(connectionProvider);
    }

    // ------------------------------------------------------------------ čitanje

    public List<Konkurs> listCompetitions() throws SQLException {
        return read(connection -> competitions.findAll(connection));
    }

    public Konkurs getCompetition(long id) throws SQLException {
        return read(connection -> competitions.findById(connection, id)
                .orElseThrow(KonkursService::notFound));
    }

    public List<Kategorija> listCategories(long competitionId) throws SQLException {
        return read(connection -> categories.findByCompetitionId(connection, competitionId));
    }

    public List<Kriterij> listCriteria(long competitionId) throws SQLException {
        return read(connection -> criteria.findByCompetitionId(connection, competitionId));
    }

    public List<SkalaInterval> listScaleBands(long criterionId) throws SQLException {
        return read(connection -> scales.findByCriterionId(connection, criterionId));
    }

    public List<RequiredDocument> listRequirements(long competitionId) throws SQLException {
        return read(connection -> documents.findRequirementsByCompetitionId(connection, competitionId));
    }

    public List<KomisijaClan> listCommittee(long competitionId) throws SQLException {
        return read(connection -> committee.findByCompetitionId(connection, competitionId));
    }

    /** Aktivni članovi komisije (uloga KOMISIJA) koje je moguće imenovati. */
    public List<AuthUser> listAppointableUsers() throws SQLException {
        return read(connection -> users.findAll(connection).stream()
                .filter(account -> account.role() == Role.KOMISIJA && account.user().isAktivan())
                .toList());
    }

    public List<IzvorBodovanja> listScoringSources() throws SQLException {
        return read(references::findScoringSources);
    }

    public List<TipDokumenta> listDocumentTypes() throws SQLException {
        return read(references::findDocumentTypes);
    }

    /** Šta još nedostaje da se konkurs otvori; prazna lista znači da je spreman. */
    public List<String> checkReadyToOpen(long competitionId) throws SQLException {
        return read(connection -> {
            Konkurs competition = competitions.findById(connection, competitionId)
                    .orElseThrow(KonkursService::notFound);
            return KonkursStatusRules.problemsForOpening(readiness(connection, competition),
                    DateTimes.nowUtc());
        });
    }

    // ------------------------------------------------------------------ konkurs

    public long createCompetition(KonkursInputs.Competition input) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        Konkurs competition = KonkursValidation.competition(input);
        competition.setKreiraoKorisnikId(actor.id());
        competition.setIzmijenioKorisnikId(actor.id());
        return write(actor, connection -> {
            long id = competitions.insert(connection, competition);
            audit.log(connection, actor.id(), "INSERT", "konkursi", id, "Kreiran konkurs (nacrt)");
            return id;
        });
    }

    public void updateCompetition(long competitionId, KonkursInputs.Competition input) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        Konkurs changes = KonkursValidation.competition(input);
        write(actor, connection -> {
            Konkurs current = lockDraft(connection, competitionId);
            changes.setId(current.getId());
            changes.setStatus(current.getStatus());
            changes.setIzmijenioKorisnikId(actor.id());
            if (changes.getBrojStipendija() < current.getBrojStipendija()) {
                requireQuotaWithinTotal(connection, changes, List.of(), null);
            }
            if (!competitions.update(connection, changes, StatusKonkursa.NACRT)) {
                throw new IllegalArgumentException("Konkurs više nije nacrt, izmjena nije moguća.");
            }
            audit.log(connection, actor.id(), "UPDATE", "konkursi", competitionId, "Izmijenjeni podaci konkursa");
            return null;
        });
    }

    public void deleteCompetition(long competitionId) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            lockDraft(connection, competitionId);
            try {
                if (!competitions.deleteDraft(connection, competitionId)) {
                    throw new IllegalArgumentException("Samo nacrt konkursa se može obrisati.");
                }
            } catch (SQLException exception) {
                // Nacrt s kategorijama, kriterijima... ne može se obrisati (FK RESTRICT).
                if (exception.getErrorCode() == 1451) {
                    throw new IllegalArgumentException("Konkurs ima kategorije, kriterije, dokumente ili članove "
                            + "komisije. Prvo ih obrišite.");
                }
                throw exception;
            }
            audit.log(connection, actor.id(), "DELETE", "konkursi", competitionId, "Obrisan nacrt konkursa");
            return null;
        });
    }

    /** Pomjera konkurs na sljedeći status (NACRT → OTVOREN → ZATVOREN). */
    public void changeStatus(long competitionId, StatusKonkursa target) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        if (target == null) {
            throw new IllegalArgumentException("Odaberite novi status.");
        }
        write(actor, connection -> {
            Konkurs current = competitions.findByIdForUpdate(connection, competitionId)
                    .orElseThrow(KonkursService::notFound);
            StatusKonkursa from = current.getStatus();
            if (!KonkursStatusRules.canSetManually(from, target)) {
                throw new IllegalArgumentException("Promjena statusa " + from + " → " + target + " nije dozvoljena.");
            }
            if (target == StatusKonkursa.OTVOREN) {
                List<String> problems = KonkursStatusRules.problemsForOpening(readiness(connection, current),
                        DateTimes.nowUtc());
                if (!problems.isEmpty()) {
                    throw new IllegalArgumentException("Konkurs se ne može otvoriti:\n- "
                            + String.join("\n- ", problems));
                }
            }
            current.setStatus(target);
            current.setIzmijenioKorisnikId(actor.id());
            if (!competitions.update(connection, current, from)) {
                throw new IllegalArgumentException("Status konkursa je u međuvremenu promijenjen. Osvježite prikaz.");
            }
            audit.log(connection, actor.id(), "STATUS_CHANGE", "konkursi", competitionId,
                    "Status konkursa: " + from + " → " + target);
            return null;
        });
    }

    // ------------------------------------------------------------------ kategorije

    public long addCategory(long competitionId, KonkursInputs.Category input) throws SQLException {
        return addCategories(competitionId, Collections.singletonList(input)).getFirst();
    }

    /** Sve odabrane kategorije i njihovi audit zapisi spremaju se u jednoj transakciji. */
    public List<Long> addCategories(long competitionId, List<KonkursInputs.Category> inputs) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        if (inputs == null || inputs.isEmpty()) {
            throw new IllegalArgumentException("Unesite kvotu za barem jednu kategoriju.");
        }
        List<Kategorija> additions = inputs.stream()
                .map(input -> KonkursValidation.category(input, competitionId)).toList();
        return write(actor, connection -> {
            Konkurs competition = lockDraft(connection, competitionId);
            requireQuotaWithinTotal(connection, competition, additions, null);
            List<Long> ids = new ArrayList<>();
            for (Kategorija category : additions) {
                long id = categories.insert(connection, category);
                audit.log(connection, actor.id(), "INSERT", "kategorije_stipendija", id,
                        "Dodana kategorija „" + category.getNaziv() + "” (konkurs " + competitionId + ")");
                ids.add(id);
            }
            return ids;
        });
    }

    public void updateCategory(long categoryId, KonkursInputs.Category input) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            Kategorija current = categories.findById(connection, categoryId).orElseThrow(KonkursService::notFound);
            Konkurs competition = lockDraft(connection, current.getKonkursId());
            Kategorija changes = KonkursValidation.category(input, current.getKonkursId());
            changes.setId(categoryId);
            requireQuotaWithinTotal(connection, competition, List.of(changes), categoryId);
            if (!categories.update(connection, changes)) {
                throw notFound();
            }
            audit.log(connection, actor.id(), "UPDATE", "kategorije_stipendija", categoryId,
                    "Izmijenjena kategorija „" + changes.getNaziv() + "”");
            return null;
        });
    }

    public void deleteCategory(long categoryId) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            Kategorija current = categories.findById(connection, categoryId).orElseThrow(KonkursService::notFound);
            lockDraft(connection, current.getKonkursId());
            if (!categories.delete(connection, categoryId)) {
                throw notFound();
            }
            audit.log(connection, actor.id(), "DELETE", "kategorije_stipendija", categoryId,
                    "Obrisana kategorija „" + current.getNaziv() + "”");
            return null;
        });
    }

    // ------------------------------------------------------------------ kriteriji

    public long addCriterion(long competitionId, KonkursInputs.Criterion input) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        return write(actor, connection -> {
            lockDraft(connection, competitionId);
            Kriterij criterion = KonkursValidation.criterion(input, competitionId, sourcesByCode(connection));
            requireCategoryBelongs(connection, criterion.getKategorijaId(), competitionId);
            long id = criteria.insert(connection, criterion);
            audit.log(connection, actor.id(), "INSERT", "kriteriji_bodovanja", id,
                    "Dodan kriterij „" + criterion.getNaziv() + "” (konkurs " + competitionId + ")");
            return id;
        });
    }

    public void updateCriterion(long criterionId, KonkursInputs.Criterion input) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            Kriterij current = criteria.findById(connection, criterionId).orElseThrow(KonkursService::notFound);
            lockDraft(connection, current.getKonkursId());
            Kriterij changes = KonkursValidation.criterion(input, current.getKonkursId(), sourcesByCode(connection));
            requireCategoryBelongs(connection, changes.getKategorijaId(), current.getKonkursId());
            var highest = scales.highestPointsForUpdate(connection, criterionId);
            if (highest.isPresent()) {
                if (changes.getTipKriterija() != TipKriterija.SKALA) {
                    throw new IllegalArgumentException("Kriterij ima intervale skale. Obrišite ih prije promjene tipa.");
                }
                if (changes.getMaxBodova().compareTo(highest.get()) < 0) {
                    String minimum = highest.get().stripTrailingZeros().toPlainString().replace('.', ',');
                    throw new IllegalArgumentException("Unesite najmanje " + minimum
                            + " u polje „Maksimalni bodovi” ili prvo smanjite bodove u intervalima skale.");
                }
            }
            changes.setId(criterionId);
            if (!criteria.update(connection, changes)) {
                throw notFound();
            }
            audit.log(connection, actor.id(), "UPDATE", "kriteriji_bodovanja", criterionId,
                    "Izmijenjen kriterij „" + changes.getNaziv() + "”");
            return null;
        });
    }

    public void deleteCriterion(long criterionId) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            Kriterij current = criteria.findById(connection, criterionId).orElseThrow(KonkursService::notFound);
            lockDraft(connection, current.getKonkursId());
            for (SkalaInterval band : scales.findByCriterionId(connection, criterionId)) {
                scales.delete(connection, criterionId, band.id());
            }
            if (!criteria.delete(connection, criterionId)) {
                throw notFound();
            }
            audit.log(connection, actor.id(), "DELETE", "kriteriji_bodovanja", criterionId,
                    "Obrisan kriterij „" + current.getNaziv() + "”");
            return null;
        });
    }

    // ------------------------------------------------------------------ skala kriterija

    public long addScaleBand(long criterionId, String from, String to, String points) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        return write(actor, connection -> {
            Kriterij criterion = criteria.findById(connection, criterionId).orElseThrow(KonkursService::notFound);
            lockDraft(connection, criterion.getKonkursId());
            if (criterion.getTipKriterija() != TipKriterija.SKALA) {
                throw new IllegalArgumentException("Intervali se dodaju samo kriteriju tipa skala.");
            }
            KonkursValidation.ScaleBand band = KonkursValidation.scaleBand(from, to, points,
                    criterion.getMaxBodova());
            KonkursValidation.requireNoOverlap(scales.findByCriterionId(connection, criterionId), band);
            long id = scales.insert(connection, criterionId, band.from(), band.to(), band.points());
            audit.log(connection, actor.id(), "INSERT", "skale_kriterija", id,
                    "Dodan interval skale (kriterij " + criterionId + ")");
            return id;
        });
    }

    public void deleteScaleBand(long criterionId, long bandId) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            Kriterij criterion = criteria.findById(connection, criterionId).orElseThrow(KonkursService::notFound);
            lockDraft(connection, criterion.getKonkursId());
            if (!scales.delete(connection, criterionId, bandId)) {
                throw notFound();
            }
            audit.log(connection, actor.id(), "DELETE", "skale_kriterija", bandId,
                    "Obrisan interval skale (kriterij " + criterionId + ")");
            return null;
        });
    }

    // ------------------------------------------------------------------ zahtijevani dokumenti

    public void applyDocumentTemplate(long competitionId, long categoryId, PredlozakKategorije template)
            throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        if (template == null) {
            throw new IllegalArgumentException("Odaberite obrazac.");
        }
        write(actor, connection -> {
            lockDraft(connection, competitionId);
            requireCategoryBelongs(connection, categoryId, competitionId);
            var existing = documents.findRequirementsByCompetitionId(connection, competitionId);
            Map<String, Integer> types = new LinkedHashMap<>();
            for (var type : references.findDocumentTypes(connection)) {
                types.put(type.sifra(), type.id());
            }
            int added = 0;
            for (var document : DokumentObrasca.zaKategoriju(template)) {
                Integer typeId = types.get(document.name());
                if (typeId == null) {
                    typeId = references.insertDocumentType(connection, document.name(), document.naziv());
                    audit.log(connection, actor.id(), "INSERT", "tipovi_dokumenata", typeId.longValue(),
                            "Dodan tip dokumenta " + document.name());
                }
                var requirement = document.zahtjev(competitionId, categoryId, typeId);
                // Sačuvaj ručne postavke, uključujući opće zahtjeve i ograničenja po godinama.
                boolean configured = existing.stream().anyMatch(r ->
                        (r.getKategorijaId() == null || r.getKategorijaId() == categoryId)
                        && r.getTipDokumentaId().equals(requirement.getTipDokumentaId())
                        && r.getOdnosiSeNa() == requirement.getOdnosiSeNa());
                if (!configured) {
                    long id = documents.insertRequirement(connection, requirement);
                    audit.log(connection, actor.id(), "INSERT", "zahtjevi_dokumenata", id,
                            "Obrazac " + template + ", kategorija " + categoryId + ", dokument " + document.name());
                    added++;
                }
            }
            if (added == 0) {
                throw new IllegalArgumentException("Svi tipovi iz obrasca već su podešeni. Provjerite postojeće zahtjeve.");
            }
            return null;
        });
    }

    public long addRequirement(long competitionId, KonkursInputs.Requirement input) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        RequiredDocument requirement = KonkursValidation.requirement(input, competitionId);
        return write(actor, connection -> {
            lockDraft(connection, competitionId);
            requireCategoryBelongs(connection, requirement.getKategorijaId(), competitionId);
            long id = documents.insertRequirement(connection, requirement);
            audit.log(connection, actor.id(), "INSERT", "zahtjevi_dokumenata", id,
                    "Dodan zahtijevani dokument (konkurs " + competitionId + ")");
            return id;
        });
    }

    public void updateRequirement(long requirementId, KonkursInputs.Requirement input) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            RequiredDocument current = documents.findRequirementById(connection, requirementId)
                    .orElseThrow(KonkursService::notFound);
            lockDraft(connection, current.getKonkursId());
            RequiredDocument changes = KonkursValidation.requirement(input, current.getKonkursId());
            requireCategoryBelongs(connection, changes.getKategorijaId(), current.getKonkursId());
            changes.setId(requirementId);
            if (!documents.updateRequirement(connection, changes)) {
                throw notFound();
            }
            audit.log(connection, actor.id(), "UPDATE", "zahtjevi_dokumenata", requirementId,
                    "Izmijenjen zahtijevani dokument");
            return null;
        });
    }

    public void deleteRequirement(long requirementId) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            RequiredDocument current = documents.findRequirementById(connection, requirementId)
                    .orElseThrow(KonkursService::notFound);
            lockDraft(connection, current.getKonkursId());
            if (!documents.deleteRequirement(connection, requirementId)) {
                throw notFound();
            }
            audit.log(connection, actor.id(), "DELETE", "zahtjevi_dokumenata", requirementId,
                    "Obrisan zahtijevani dokument");
            return null;
        });
    }

    // ------------------------------------------------------------------ komisija

    public void appointCommitteeMember(long competitionId, long userId) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            Konkurs competition = competitions.findByIdForUpdate(connection, competitionId)
                    .orElseThrow(KonkursService::notFound);
            if (!KonkursStatusRules.isCommitteeEditable(competition.getStatus())) {
                throw new IllegalArgumentException("Komisija se više ne može mijenjati za ovaj konkurs.");
            }
            if (users.lockActiveAccount(connection, userId, Role.KOMISIJA).isEmpty()) {
                throw new IllegalArgumentException("Odabrani korisnik nije aktivan član komisije.");
            }
            committee.appoint(connection, competitionId, userId);
            audit.log(connection, actor.id(), "INSERT", "clanovi_komisije_konkursa", competitionId,
                    "Imenovan član komisije (korisnik " + userId + ")");
            return null;
        });
    }

    public void removeCommitteeMember(long competitionId, long userId) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        write(actor, connection -> {
            Konkurs competition = competitions.findByIdForUpdate(connection, competitionId)
                    .orElseThrow(KonkursService::notFound);
            StatusKonkursa status = competition.getStatus();
            if (!KonkursStatusRules.isCommitteeEditable(status)) {
                throw new IllegalArgumentException("Komisija se više ne može mijenjati za ovaj konkurs.");
            }
            if (status != StatusKonkursa.NACRT && committee.lockActiveReviewers(connection, competitionId)
                    .stream().noneMatch(member -> member.id() != userId)) {
                throw new IllegalArgumentException("Otvoreni konkurs mora imati najmanje jednog člana komisije.");
            }
            boolean removed = status == StatusKonkursa.NACRT
                    ? committee.delete(connection, competitionId, userId)
                    : committee.deactivate(connection, competitionId, userId);
            if (!removed) {
                throw new IllegalArgumentException("Korisnik nije član komisije ovog konkursa.");
            }
            audit.log(connection, actor.id(), "DELETE", "clanovi_komisije_konkursa", competitionId,
                    "Uklonjen član komisije (korisnik " + userId + ")");
            return null;
        });
    }

    // ------------------------------------------------------------------ pomoćno

    private <T> T read(AccountTransaction.Work<T> work) throws SQLException {
        SessionUser actor = Authorization.require(Role.ADMIN);
        return AccountTransaction.runAuthorized(actor, work, connectionProvider);
    }

    private <T> T write(SessionUser actor, AccountTransaction.Work<T> work) throws SQLException {
        try {
            return AccountTransaction.runAuthorized(actor, work, connectionProvider);
        } catch (SQLException exception) {
            throw KonkursSqlErrors.translate(exception);
        }
    }

    private Konkurs lockDraft(Connection connection, long competitionId) throws SQLException {
        Konkurs competition = competitions.findByIdForUpdate(connection, competitionId)
                .orElseThrow(KonkursService::notFound);
        if (!KonkursStatusRules.isStructureEditable(competition.getStatus())) {
            throw new IllegalArgumentException("Konkurs nije nacrt (" + competition.getStatus()
                    + "), pa se ne može mijenjati.");
        }
        return competition;
    }

    private Map<String, IzvorBodovanja> sourcesByCode(Connection connection) throws SQLException {
        Map<String, IzvorBodovanja> map = new LinkedHashMap<>();
        for (IzvorBodovanja source : references.findScoringSources(connection)) {
            map.put(source.sifra(), source);
        }
        return map;
    }

    private void requireCategoryBelongs(Connection connection, Long categoryId, long competitionId)
            throws SQLException {
        if (categoryId == null) {
            return;
        }
        Kategorija category = categories.findById(connection, categoryId).orElse(null);
        if (category == null || !Long.valueOf(competitionId).equals(category.getKonkursId())) {
            throw new IllegalArgumentException("Odabrana kategorija ne pripada ovom konkursu.");
        }
    }

    public static long activeQuota(List<Kategorija> categories) {
        return categories.stream().filter(Kategorija::isAktivna).mapToLong(Kategorija::getKvotaStipendija).sum();
    }

    /** Zbir kvota aktivnih kategorija ne smije prelaziti ukupan broj stipendija konkursa. */
    private void requireQuotaWithinTotal(Connection connection, Konkurs competition, List<Kategorija> additions,
                                         Long replacingId) throws SQLException {
        long sum = activeQuota(additions);
        for (Kategorija other : categories.findByCompetitionId(connection, competition.getId())) {
            if (other.isAktivna() && !Objects.equals(other.getId(), replacingId)) {
                sum += other.getKvotaStipendija();
            }
        }
        if (sum > competition.getBrojStipendija()) {
            throw new IllegalArgumentException("Zbir kvota kategorija (" + sum
                    + ") ne smije biti veći od ukupnog broja stipendija (" + competition.getBrojStipendija() + ").");
        }
    }

    private KonkursStatusRules.Readiness readiness(Connection connection, Konkurs competition) throws SQLException {
        long id = competition.getId();
        List<Kategorija> activeCategories = categories.findByCompetitionId(connection, id).stream()
                .filter(Kategorija::isAktivna).toList();
        long quotaSum = activeCategories.stream().mapToLong(Kategorija::getKvotaStipendija).sum();
        List<Kriterij> activeCriteria = criteria.findByCompetitionId(connection, id).stream()
                .filter(Kriterij::isAktivan).toList();
        int scaleWithoutBands = 0;
        for (Kriterij criterion : activeCriteria) {
            if (criterion.getTipKriterija() == TipKriterija.SKALA
                    && scales.countByCriterionId(connection, criterion.getId()) == 0) {
                scaleWithoutBands++;
            }
        }
        int requirements = (int) documents.findRequirementsByCompetitionId(connection, id).stream()
                .filter(RequiredDocument::isAktivan).count();
        LocalDateTime ends = competition.getDatumDo();
        return new KonkursStatusRules.Readiness(activeCategories.size(), quotaSum, competition.getBrojStipendija(),
                activeCriteria.size(), scaleWithoutBands, requirements, committee.countActive(connection, id), ends);
    }

    private static IllegalArgumentException notFound() {
        return new IllegalArgumentException("Traženi zapis ne postoji (možda je obrisan). Osvježite prikaz.");
    }
}
