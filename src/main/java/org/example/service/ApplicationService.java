package org.example.service;

import org.example.dao.ApplicationDao;
import org.example.dao.AuditDao;
import org.example.dao.CategoryDao;
import org.example.dao.CompetitionDao;
import org.example.dao.DocumentDao;
import org.example.dao.HouseholdDao;
import org.example.dao.ReferenceDao;
import org.example.dao.StudentDao;
import org.example.dao.SupplementRequestDao;
import org.example.dao.UserDao;
import org.example.model.Application;
import org.example.model.ApplicationDocument;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember;
import org.example.model.Kategorija;
import org.example.model.Konkurs;
import org.example.model.RequiredDocument;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.model.Student;
import org.example.model.StudentApplicationResult;
import org.example.model.SupplementRequest;
import org.example.model.TipDokumenta;
import org.example.service.ApplicationDraft.Changes;
import org.example.service.ApplicationDraft.Contact;
import org.example.service.ApplicationDraft.Studies;
import org.example.util.ConnectionProvider;
import org.example.util.DatabaseConnection;
import org.example.util.DateTimes;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class ApplicationService {
    private final UserDao users = new UserDao();
    private final StudentDao students = new StudentDao();
    private final CompetitionDao competitions = new CompetitionDao();
    private final CategoryDao categories = new CategoryDao();
    private final ApplicationDao applications = new ApplicationDao();
    private final HouseholdDao households = new HouseholdDao();
    private final DocumentDao documents = new DocumentDao();
    private final ReferenceDao references = new ReferenceDao();
    private final AuditDao audit = new AuditDao();
    private final ConnectionProvider connections;
    private final Path folder;
    private final Supplier<FileStorageService> storage;

    public ApplicationService() {
        this(DatabaseConnection::getConnection, DraftFiles.defaultFolder(), FileStorageService::new);
    }

    // Eksplicitno zadano lokalno spremište za rad bez pristupa R2.
    ApplicationService(ConnectionProvider connections, Path folder) {
        this(connections, folder, null);
    }

    ApplicationService(ConnectionProvider connections, Path folder, Supplier<FileStorageService> storage) {
        this.connections = connections;
        this.folder = folder;
        this.storage = storage;
    }

    public List<Konkurs> available(SessionUser actor) throws SQLException {
        requireStudent(actor);
        return AccountTransaction.runAuthorized(actor, c -> {
            Student student = owner(c, actor);
            var unavailable = applications.findByStudentId(c, student.getId()).stream()
                    .filter(a -> a.getStatus() != StatusPrijave.DRAFT).map(Application::getKonkursId).collect(Collectors.toSet());
            var now = DateTimes.nowUtc();
            return competitions.findByStatus(c, StatusKonkursa.OTVOREN).stream()
                    .filter(k -> DraftRules.open(k, now) && !unavailable.contains(k.getId())).toList();
        }, connections);
    }

    public List<StudentApplicationResult> myResults(SessionUser actor) throws SQLException {
        requireStudent(actor);
        return AccountTransaction.runAuthorized(actor, c -> {
            requireActiveStudent(c, actor);
            return applications.findStudentResults(c, actor.id());
        }, connections);
    }

    public List<SupplementRequest> supplementRequests(SessionUser actor) throws SQLException {
        requireStudent(actor);
        return AccountTransaction.runAuthorized(actor, c ->
                new SupplementRequestDao().findForStudent(c, owner(c, actor).getId()), connections);
    }

    public record SupplementReplacement(StatusPrijave status, List<SupplementRequest> remaining) {
        public SupplementReplacement {
            remaining = List.copyOf(remaining);
        }
    }

    /** Samo zamjenski PDF za neriješeni zahtjev, bez izmjene podataka podnesene prijave. */
    public SupplementReplacement replaceSupplement(SessionUser actor, long documentId, Path source) throws SQLException {
        requireStudent(actor);
        if (documentId <= 0) throw new IllegalArgumentException("Odaberite dokument za dopunu.");
        var requests = new SupplementRequestDao();
        try (var files = new DraftFiles(folder, storage)) {
            var cleanup = new R2Cleanup(connections, documents, audit, actor.id());
            return AccountTransaction.execute(c -> {
                long studentId = owner(c, actor).getId();
                var replacement = requests.lockReplacement(c, studentId, documentId)
                        .orElseThrow(() -> new IllegalArgumentException("Zahtjev za dopunu više nije dostupan. Osvježite prikaz."));
                if (!SupplementRequestService.canReplace(replacement.competitionStatus(),
                        replacement.deadline(), replacement.databaseNow())) {
                    throw new IllegalArgumentException("Rok za dopunu je istekao ili konkurs više nije dostupan.");
                }
                if (replacement.version() >= 65535) {
                    throw new IllegalArgumentException("Dostignut je najveći broj verzija ovog dokumenta.");
                }
                var requirement = documents.findRequirementById(c, replacement.requirementId())
                        .orElseThrow(() -> new IllegalArgumentException("Zahtjev dokumenta nije pronađen."));
                var stored = files.store(replacement.applicationId(), source, requirement.pdfLimitBytes());
                long pdfId = documents.insertPdf(c, stored.original(), stored.safeName(), stored.key(), stored.size(),
                        PdfValidation.MIME_TYPE, stored.hash(), actor.id());
                var document = new ApplicationDocument(replacement.applicationId(), replacement.requirementId(),
                        replacement.memberId(), pdfId);
                document.setRedniBroj(replacement.number());
                document.setVerzija(replacement.version() + 1);
                long newId = documents.insert(c, document);
                audit.log(c, actor.id(), "INSERT", "dokumenti_prijave", newId,
                        "Dostavljena dopuna za dokument " + documentId + ", verzija " + document.getVerzija());

                StatusPrijave status = StatusPrijave.DOPUNA_TRAZENA;
                if (!requests.hasOutstanding(c, replacement.applicationId())) {
                    if (!applications.updateStatus(c, replacement.applicationId(), status, StatusPrijave.U_PROVJERI)) {
                        throw new IllegalArgumentException("Status prijave je u međuvremenu promijenjen.");
                    }
                    status = StatusPrijave.U_PROVJERI;
                    audit.log(c, actor.id(), "STATUS_CHANGE", "prijave", replacement.applicationId(),
                            "Sve zatražene dopune dostavljene (DOPUNA_TRAZENA -> U_PROVJERI)");
                }
                return new SupplementReplacement(status, requests.findForStudent(c, studentId));
            }, actor, connections, outcome -> files.finish(outcome, cleanup));
        } catch (SQLException error) {
            if ("40001".equals(error.getSQLState()) || error.getErrorCode() == 1205) {
                throw new IllegalArgumentException("Prijava je zauzeta ili promijenjena. Osvježite prikaz i pokušajte ponovo.", error);
            }
            throw KonkursSqlErrors.translate(error);
        }
    }

    public ApplicationDraft open(SessionUser actor, long competitionId) throws SQLException {
        requireStudent(actor);
        var draft = AccountTransaction.runAuthorized(actor, c -> load(c, actor, competitionId), connections);
        try (var files = new DraftFiles(folder, storage)) {
            return verifyDocuments(actor, draft, files);
        }
    }

    public ApplicationDraft save(SessionUser actor, Changes changes) throws SQLException {
        requireStudent(actor);
        try (var files = new DraftFiles(folder, storage)) {
            var cleanup = new R2Cleanup(connections, documents, audit, actor.id());
            ApplicationDraft saved = AccountTransaction.execute(c -> {
                ApplicationDraft current = load(c, actor, changes.competitionId());
                saveDraft(c, actor, current, changes, files);
                return load(c, actor, changes.competitionId());
            }, actor, connections, outcome -> files.finish(outcome, cleanup));
            return verifyDocuments(actor, saved, files);
        }
    }

    /** VES-110: nacrt prelazi u PODNESENA; broj protokola izdaje baza. */
    public Application submit(SessionUser actor, long competitionId) throws SQLException {
        requireStudent(actor);
        return AccountTransaction.execute(c -> {
            ApplicationDraft current = load(c, actor, competitionId);
            Application app = current.application();
            if (app.getId() == null) {
                throw new IllegalArgumentException("Prvo sačuvajte nacrt prijave.");
            }
            Kategorija category = current.categories().stream()
                    .filter(k -> Objects.equals(k.getId(), app.getKategorijaId())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Odaberite aktivnu kategoriju i sačuvajte nacrt."));
            Studies studies = new Studies(app.getUniverzitetSnapshot(), app.getFakultetSnapshot(),
                    app.getSmjerSnapshot(), app.getCiklusStudijaSnapshot(), app.getGodinaStudijaSnapshot(),
                    app.getProsjekOcjenaSnapshot()).validated();
            DraftRules.validateHousehold(current.members());
            DraftRules.requireAverage(category, studies.average());
            var missing = DraftRules.missingDocuments(
                    current.applicable(category.getId(), studies, current.members()), current.documents());
            if (!missing.isEmpty()) {
                throw new IllegalArgumentException("Nedostaju obavezni prilozi (" + missing.size()
                        + "). Priložite sve obavezne PDF-ove prije podnošenja.");
            }
            try {
                ApplicationStatusService.transition(c, applications, app.getId(),
                        StatusPrijave.DRAFT, StatusPrijave.PODNESENA);
            } catch (SQLException error) {
                if ("45000".equals(error.getSQLState())) {
                    throw new IllegalArgumentException("Prijava nije podnesena: " + error.getMessage(), error);
                }
                throw error;
            }
            var submitted = applications.findById(c, app.getId()).orElseThrow();
            audit.log(c, actor.id(), "STATUS_CHANGE", "prijave", app.getId(),
                    "Prijava podnesena (DRAFT -> PODNESENA), protokol " + submitted.getBrojProtokola());
            return submitted;
        }, actor, connections);
    }

    // Provjeravamo sadržaj priloga izvan transakcije, bez zaključanih redova u bazi.
    private ApplicationDraft verifyDocuments(SessionUser actor, ApplicationDraft draft, DraftFiles files) {
        if (draft.documents().isEmpty()) {
            return draft;
        }
        Map<Slot, DraftDocument> checked = new HashMap<>();
        draft.documents().forEach((slot, file) ->
                checked.put(slot, file.checked(files.verify(draft.application().getId(), file))));
        Authorization.requireCurrentSession(actor);
        return new ApplicationDraft(draft.student(), draft.application(), draft.categories(), draft.members(),
                draft.requirements(), draft.documentTypes(), Map.copyOf(checked));
    }

    private void requireStudent(SessionUser actor) {
        Authorization.requireCurrentSession(actor);
        if (actor.role() != Role.STUDENT) {
            throw Authorization.accessDenied();
        }
    }

    private void requireActiveStudent(Connection c, SessionUser actor) throws SQLException {
        if (users.lockActiveAccount(c, actor.id(), Role.STUDENT).isEmpty()) {
            throw Authorization.accessDenied();
        }
    }

    private Student owner(Connection c, SessionUser actor) throws SQLException {
        requireActiveStudent(c, actor);
        return students.findByUserId(c, actor.id())
                .orElseThrow(() -> new IllegalArgumentException("Prvo popunite podatke studentskog profila."));
    }

    private ApplicationDraft load(Connection c, SessionUser actor, long competitionId) throws SQLException {
        Student student = owner(c, actor);
        competitions.findForApplication(c, competitionId).filter(k -> DraftRules.open(k, DateTimes.nowUtc()))
                .orElseThrow(() -> new IllegalArgumentException("Konkurs trenutno nije otvoren za prijave."));
        Application app = applications.lockByJmbgAndCompetition(c, student.getJmbg(), competitionId).orElse(null);
        if (app != null) {
            DraftRules.requireEditable(app, student.getId());
        }
        var options = categories.findByCompetitionId(c, competitionId).stream().filter(Kategorija::isAktivna).toList();
        var types = references.findDocumentTypes(c).stream().collect(Collectors.toMap(TipDokumenta::id, type -> type));
        var requirements = new ArrayList<>(documents.findRequirementsByCompetitionId(c, competitionId));
        var additional = documents.additionalRequirements(c, competitionId);
        requirements.addAll(additional);
        List<HouseholdMember> members = new ArrayList<>();
        Map<Slot, DraftDocument> attached = new HashMap<>();
        if (app == null) {
            app = new Application(student.getId(), competitionId, null);
            app.setUniverzitetSnapshot(student.getNazivUniverziteta());
            app.setFakultetSnapshot(student.getNazivFakulteta());
            app.setSmjerSnapshot(student.getSmjer());
            app.setCiklusStudijaSnapshot(student.getCiklusStudija());
            app.setGodinaStudijaSnapshot(student.getGodinaStudija());
            app.setProsjekOcjenaSnapshot(student.getProsjekOcjena());
        } else {
            members.addAll(households.findByApplication(c, app.getId()));
            if (members.stream().anyMatch(member -> !member.incomes().isEmpty())) {
                for (DraftDocument file : documents.findIncomeProofs(c, app.getId())) {
                    attached.put(file.slot(), file);
                }
            }
            for (DraftDocument file : documents.findDraftDocuments(c, app.getId())) {
                attached.put(file.slot(), file);
            }
            if (!additional.isEmpty()) {
                for (DraftDocument file : documents.findDraftDocuments(c, app.getId(), true)) {
                    attached.put(file.slot(), file);
                }
            }
        }
        if (members.stream().noneMatch(HouseholdMember::applicant)) {
            members.addFirst(new HouseholdMember(0, actor.fullName(), HouseholdMember.Relation.STUDENT,
                    student.getDatumRodjenja().getYear(), HouseholdMember.MemberStatus.STUDENT_UCENIK, true, List.of()));
        }
        return new ApplicationDraft(student, app, options, List.copyOf(members), requirements, types, Map.copyOf(attached));
    }

    private void saveDraft(Connection c, SessionUser actor, ApplicationDraft current, Changes input, DraftFiles files)
            throws SQLException {
        Application app = current.application();
        Student student = current.student();
        if (input.draftId() == null && app.getId() != null) {
            throw new IllegalArgumentException("Za vaš JMBG već postoji nacrt prijave na ovaj konkurs. "
                    + "Ponovo otvorite konkurs da nastavite uređivati nacrt.");
        }
        if (!Objects.equals(app.getId(), input.draftId()) || !Objects.equals(app.getAzuriranAt(), input.draftVersion())
                || !Objects.equals(student.getAzuriranAt(), input.profileVersion())) {
            throw new IllegalArgumentException("Podaci su u međuvremenu izmijenjeni. Ponovo otvorite prijavu.");
        }
        if (current.categories().stream().noneMatch(k -> k.getId() == input.categoryId())) {
            throw new IllegalArgumentException("Odaberite aktivnu kategoriju ovog konkursa.");
        }
        Contact contact = input.contact().validated();
        Studies studies = input.studies().validated();
        DraftRules.validateHousehold(input.members());
        var slots = current.applicable(input.categoryId(), studies, input.members());
        if (!Collections.disjoint(input.uploads().keySet(), input.removals())
                || input.uploads().keySet().stream().anyMatch(s -> !slots.containsKey(s.first()))
                || !current.documents().keySet().containsAll(input.removals())
                || current.documents().keySet().stream().anyMatch(s -> !slots.containsKey(s.first()) && !input.removals().contains(s))) {
            throw new IllegalArgumentException("Provjerite priloge koji više ne odgovaraju podacima prijave.");
        }
        if (!contact.equals(Contact.from(student))) {
            students.updateContact(c, actor.id(), contact.parent(), contact.address(), contact.town(),
                    contact.municipality(), contact.phone());
            audit.log(c, actor.id(), "UPDATE", "studenti", student.getId(), "Ažuriran kontakt iz nacrta prijave");
        }
        app.setKategorijaId(input.categoryId());
        studies.applyTo(app);
        boolean creating = app.getId() == null;
        if (creating) {
            try {
                app.setId(applications.insert(c, app));
            } catch (SQLException error) {
                throw KonkursSqlErrors.applicationInsert(error);
            }
        } else if (!applications.updateDetails(c, app)) {
            throw new IllegalArgumentException("Nacrt više nije dostupan za izmjene.");
        }
        // Veze s prilozima uklanjamo prije brisanja člana na kojeg se odnose.
        for (Slot slot : input.removals()) {
            var removed = documents.removeDraftDocument(c, app.getId(), slot, actor.id());
            if (removed.isEmpty()) {
                throw new IllegalArgumentException("Dokument se ne može ukloniti iz nacrta.");
            }
            for (var file : removed) {
                if (file.pdfDeleted()) {
                    files.removeAfterCommit(app.getId(), file.key(), file.pdfId());
                    audit.log(c, actor.id(), "DELETE", "pdf_datoteke", file.pdfId(),
                            "Uklonjen zapis PDF-a bez referenci za prijavu " + app.getId());
                }
            }
            audit.log(c, actor.id(), "UPDATE", "prijave", app.getId(),
                    "Uklonjen prilog " + slot.number() + " za zahtjev " + slot.requirementId());
        }
        var ids = saveMembers(c, app.getId(), current.members(), input.members());
        saveUploads(c, actor, current, input, files, slots, ids);
        audit.log(c, actor.id(), creating ? "INSERT" : "UPDATE", "prijave", app.getId(), "Sačuvan nacrt prijave");
    }

    private void saveUploads(Connection c, SessionUser actor, ApplicationDraft current, Changes input, DraftFiles files,
                             Map<Slot, RequiredDocument> slots, Map<Long, Long> ids) throws SQLException {
        for (var upload : input.uploads().entrySet()) {
            Slot slot = upload.getKey();
            int version = current.nextDocumentVersion(slot);
            RequiredDocument requirement = slots.get(slot.first());
            var stored = files.store(current.application().getId(), upload.getValue(), requirement.pdfLimitBytes());
            long pdf = documents.insertPdf(c, stored.original(), stored.safeName(), stored.key(), stored.size(),
                    PdfValidation.MIME_TYPE, stored.hash(), actor.id());
            Long member = slot.memberKey() == null ? null : ids.get(slot.memberKey());
            var document = new ApplicationDocument(current.application().getId(), slot.requirementId(), member, pdf);
            document.setRedniBroj(slot.number());
            document.setVerzija(version);
            // Zamjena uvijek dobija novi red i novi PDF. Prethodni red zadržava svoj status i datoteku.
            boolean additional = slot.requirementId() < 0;
            boolean income = slot.incomeType() != null;
            long documentId = income ? documents.insertIncomeProof(c, document, slot.incomeType(), actor.id())
                    : additional ? documents.insertAdditional(c, document, actor.id()) : documents.insert(c, document);
            String entity = income ? "dokazi_primanja_nacrta" : additional ? "dodatni_prilozi_nacrta" : "dokumenti_prijave";
            audit.log(c, actor.id(), "INSERT", entity, documentId,
                    "Priložen PDF uz prijavu " + document.getPrijavaId() + ", verzija " + document.getVerzija());
        }
    }

    private Map<Long, Long> saveMembers(Connection c, long applicationId, List<HouseholdMember> current,
                                       List<HouseholdMember> edited) throws SQLException {
        var existing = current.stream().collect(Collectors.toMap(HouseholdMember::key, m -> m));
        Map<Long, Long> ids = new HashMap<>();
        for (HouseholdMember member : edited) {
            HouseholdMember old = existing.remove(member.key());
            if (old == null) {
                if (member.key() >= 0 || member.applicant()) {
                    throw Authorization.accessDenied();
                }
            } else if (old.applicant() != member.applicant() || member.applicant()
                    && (!member.name().equals(old.name()) || member.birthYear() != old.birthYear())) {
                throw Authorization.accessDenied();
            }
            long id = member.key();
            if (id <= 0) {
                id = households.insert(c, applicationId, member);
            } else if (!member.equals(old)) {
                households.update(c, applicationId, member);
            }
            if (old == null || member.key() <= 0 || !old.incomes().equals(member.incomes())) {
                households.replaceIncomes(c, id, member.incomes());
            }
            ids.put(member.key(), id);
        }
        for (HouseholdMember removed : existing.values()) {
            households.delete(c, applicationId, removed.key());
        }
        return ids;
    }
}
