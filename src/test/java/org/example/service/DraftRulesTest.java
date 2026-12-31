package org.example.service;

import org.example.model.Application;
import org.example.model.CiklusStudija;
import org.example.model.DraftDocument;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember;
import org.example.model.HouseholdMember.Income;
import org.example.model.HouseholdMember.IncomeType;
import org.example.model.HouseholdMember.MemberStatus;
import org.example.model.HouseholdMember.Relation;
import org.example.model.Konkurs;
import org.example.model.OdnosiSeNa;
import org.example.model.RequiredDocument;
import org.example.model.Role;
import org.example.model.StatusKonkursa;
import org.example.model.StatusPrijave;
import org.example.model.AuthUser;
import org.example.model.User;
import org.example.service.ApplicationDraft.Studies;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DraftRulesTest {
    private final HouseholdMember student = new HouseholdMember(0, "Test Student", Relation.STUDENT, 2000,
            MemberStatus.STUDENT_UCENIK, true, List.of());
    private final HouseholdMember child = new HouseholdMember(-1, "Test Dijete", Relation.DIJETE, 2020,
            MemberStatus.DIJETE, false, List.of());
    private final Studies studies = new Studies("Univerzitet", "Fakultet", null, CiklusStudija.I, 2,
            new BigDecimal("8.90"));

    @AfterEach
    void clearSession() {
        Session.clear();
    }

    @Test
    void onlyTheOwnerCanResumeAnExistingDraft() {
        var draft = new Application(12L, 7L, 3L);
        assertDoesNotThrow(() -> DraftRules.requireEditable(draft, 12L));
        assertThrows(IllegalArgumentException.class, () -> DraftRules.requireEditable(draft, 99L));
    }

    @ParameterizedTest
    @EnumSource(value = StatusPrijave.class, mode = EnumSource.Mode.EXCLUDE, names = "DRAFT")
    void everySubmittedApplicationBlocksAnotherApplication(StatusPrijave status) {
        var submitted = new Application(12L, 7L, 3L);
        submitted.setStatus(status);
        var error = assertThrows(IllegalArgumentException.class, () -> DraftRules.requireEditable(submitted, 12L));
        assertTrue(error.getMessage().contains("JMBG već postoji prijava na ovaj konkurs"));
    }

    @Test
    void onlyTheStudentCompetitionKeyIsReportedAsADuplicateApplication() {
        String message = "Duplicate entry '12-7' for key 'prijave.uq_prijava_student_konkurs'";
        var duplicate = new SQLException(message, "23000", 1062);
        var error = assertThrows(IllegalArgumentException.class, () -> KonkursSqlErrors.applicationInsert(duplicate));
        assertTrue(error.getMessage().contains("JMBG već postoji prijava na ovaj konkurs"));
        assertFalse(error.getMessage().contains("12-7"));
        assertSame(duplicate, error.getCause());

        var protocol = new SQLException("Duplicate entry '123' for key 'prijave.uq_prijava_broj_protokola'", "23000", 1062);
        var other = new SQLException(message, "23000", 1452);
        assertSame(protocol, KonkursSqlErrors.applicationInsert(protocol));
        assertSame(other, KonkursSqlErrors.applicationInsert(other));
    }

    @Test
    void replacementAdvancesOnlyTheMatchingDocumentVersion() {
        var slot = new Slot(9, 50L, 2);
        var previous = new DraftDocument(slot, "dokaz.pdf", 3, 100, "a.pdf", "a".repeat(64),
                DraftDocument.Integrity.UNAVAILABLE);
        var draft = new ApplicationDraft(null, null, List.of(), List.of(), List.of(), Map.of(), Map.of(slot, previous));

        assertEquals(4, draft.nextDocumentVersion(slot));
        assertEquals(1, draft.nextDocumentVersion(new Slot(9, 50L, 1)));
        assertEquals(1, draft.nextDocumentVersion(new Slot(9, 51L, 2)));
        assertEquals(1, draft.nextDocumentVersion(new Slot(9, null, 2)));
        assertEquals(1, draft.nextDocumentVersion(new Slot(10, 50L, 2)));
        assertEquals(3, draft.documents().get(slot).version());
    }

    @Test
    void refusesAnotherReplacementAtTheDatabaseVersionLimit() {
        var slot = new Slot(9, null);
        var last = new DraftDocument(slot, "dokaz.pdf", 65535, 100, "a.pdf", "a".repeat(64),
                DraftDocument.Integrity.VERIFIED);
        var draft = new ApplicationDraft(null, null, List.of(), List.of(), List.of(), Map.of(), Map.of(slot, last));
        assertThrows(IllegalArgumentException.class, () -> draft.nextDocumentVersion(slot));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"KOMISIJA", "ADMIN"})
    void staffCannotOpenOrSaveDraft(Role role) {
        var user = new User(1, "Demo", "Test", "demo", "demo@example.invalid", "hash", true);
        user.setId(1L);
        Session.setCurrentUser(new AuthUser(user, role));
        var actor = Session.getCurrentUser();
        var service = new ApplicationService(() -> fail("Nedozvoljen pristup bazi"), Path.of("."));
        assertThrows(SecurityException.class, () -> service.available(actor));
        assertThrows(SecurityException.class, () -> service.open(actor, 1L));
        assertThrows(SecurityException.class, () -> service.save(actor, null));
    }

    @Test
    void onlyOpenCompetitionWithinDatesIsAvailable() {
        var competition = new Konkurs();
        var start = LocalDateTime.of(2026, 1, 1, 10, 0);
        competition.setDatumOd(start);
        competition.setDatumDo(start.plusDays(1));
        assertFalse(DraftRules.open(competition, start));
        competition.setStatus(StatusKonkursa.OTVOREN);
        assertFalse(DraftRules.open(competition, start.minusSeconds(1)));
        assertTrue(DraftRules.open(competition, start));
        assertTrue(DraftRules.open(competition, start.plusDays(1)));
        assertFalse(DraftRules.open(competition, start.plusDays(1).plusSeconds(1)));
    }

    @Test
    void requiresContactAndStudyFieldsAndLimitsYearToSix() {
        assertThrows(IllegalArgumentException.class, () ->
                new ApplicationDraft.Contact(" ", "Adresa", "Vitez", "Vitez", "061").validated());
        assertThrows(IllegalArgumentException.class, () ->
                new ApplicationDraft.Contact("Ime", "Adresa", "Vitez", "Vitez", null).validated());
        assertThrows(IllegalArgumentException.class, studies::validated);
        assertThrows(IllegalArgumentException.class, () ->
                new Studies("", "F", "S", CiklusStudija.I, 1, BigDecimal.TEN).validated());
        assertThrows(IllegalArgumentException.class, () ->
                new Studies("U", "F", "S", CiklusStudija.I, 7, BigDecimal.TEN).validated());
        assertEquals(6, new Studies("U", "F", "S", CiklusStudija.I, 6, BigDecimal.TEN).validated().year());
        assertEquals(new BigDecimal("8.90"), DraftRules.decimal(" 8,90 ", "Prosjek"));
        assertThrows(IllegalArgumentException.class, () ->
                new Studies("U", "F", "S", CiklusStudija.I, 1, new BigDecimal("10.01")).validated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "1.000,00", "8,111", "abc", "1e3"})
    void badAmountsAreRejected(String value) {
        assertThrows(IllegalArgumentException.class, () -> DraftRules.decimal(value, "Iznos"));
    }

    @Test
    void rejectsMultipleIncomesForTheSameMember() {
        var pay = new Income(IncomeType.PLATA, null, BigDecimal.TEN);
        var father = new HouseholdMember(-1, "Otac", Relation.OTAC, 1970, MemberStatus.ZAPOSLEN,
                false, List.of(pay, pay));
        assertThrows(IllegalArgumentException.class, () -> DraftRules.validateHousehold(List.of(student, father)));
    }

    @Test
    void householdRequiresUniqueKeysOneApplicantAndValidIncome() {
        assertDoesNotThrow(() -> DraftRules.validateHousehold(List.of(student, child)));
        assertThrows(IllegalArgumentException.class, () -> DraftRules.validateHousehold(List.of(child)));
        assertThrows(IllegalArgumentException.class, () -> DraftRules.validateHousehold(List.of(student, student)));
        assertThrows(IllegalArgumentException.class, () -> DraftRules.validateHousehold(List.of(student, child, child)));
        var invalid = new HouseholdMember(-2, "Test", Relation.OTAC, 1980, MemberStatus.ZAPOSLEN, false,
                List.of(new Income(IncomeType.PLATA, null, new BigDecimal("-1"))));
        assertThrows(IllegalArgumentException.class, () -> DraftRules.validateHousehold(List.of(student, invalid)));
    }

    @Test
    void documentsMatchCategoryYearCycleScopeAndActiveFlag() {
        var general = requirement(1, OdnosiSeNa.STUDENT);
        var family = requirement(2, OdnosiSeNa.CLAN_DOMACINSTVA);
        family.setKategorijaId(5L);
        var adult = requirement(3, OdnosiSeNa.SVI_PUNOLJETNI);
        var inactive = requirement(4, OdnosiSeNa.STUDENT);
        inactive.setAktivan(false);
        var requirements = List.of(general, family, adult, inactive);
        var members = List.of(student, child);
        assertEquals(Set.of(new Slot(1, null), new Slot(2, 0L), new Slot(2, -1L), new Slot(3, 0L)),
                DraftRules.applicable(requirements, 5, studies, members).keySet());
        assertEquals(Set.of(new Slot(1, null), new Slot(3, 0L)),
                DraftRules.applicable(requirements, 6, studies, members).keySet());
        for (var other : List.of(new Studies(null, null, null, CiklusStudija.II, 2, null),
                new Studies(null, null, null, CiklusStudija.I, 3, null),
                new Studies(null, null, null, CiklusStudija.I, 1, null))) {
            assertTrue(DraftRules.applicable(requirements, 5, other, members).isEmpty());
        }
    }

    private RequiredDocument requirement(long id, OdnosiSeNa target) {
        var requirement = new RequiredDocument(1L, null, 1, true, 2, 2, CiklusStudija.I, null, target, null, true);
        requirement.setId(id);
        return requirement;
    }
    @Test
    void averageBelowCategoryMinimumBlocksSubmission() {
        var category = new org.example.model.Kategorija(1L, "Opća", null, 5L, new BigDecimal("8.00"), true);
        assertDoesNotThrow(() -> DraftRules.requireAverage(category, new BigDecimal("8.00")));
        var error = assertThrows(IllegalArgumentException.class,
                () -> DraftRules.requireAverage(category, new BigDecimal("7.99")));
        assertTrue(error.getMessage().contains("ispod minimuma"));
        assertThrows(IllegalArgumentException.class, () -> DraftRules.requireAverage(category, null));
        var open = new org.example.model.Kategorija(1L, "Bez minimuma", null, 5L, null, true);
        assertDoesNotThrow(() -> DraftRules.requireAverage(open, new BigDecimal("6.00")));
    }

    @Test
    void everyHouseholdMemberNeedsTheirOwnFirstAttachment() {
        var family = requirement(12, OdnosiSeNa.CLAN_DOMACINSTVA);
        var applicable = DraftRules.applicable(List.of(family), 5, studies, List.of(student, child));
        var applicant = new Slot(12, student.key());
        var dependent = new Slot(12, child.key());
        var second = new Slot(12, child.key(), 2);
        var firstPdf = new DraftDocument(applicant, "prvi.pdf", 1, 10, "a.pdf", "a".repeat(64),
                DraftDocument.Integrity.VERIFIED);
        var extraPdf = new DraftDocument(second, "drugi.pdf", 1, 10, "b.pdf", "b".repeat(64),
                DraftDocument.Integrity.VERIFIED);
        assertEquals(List.of(dependent), DraftRules.missingDocuments(applicable,
                Map.of(applicant, firstPdf, second, extraPdf)));
        var childPdf = new DraftDocument(dependent, "dijete.pdf", 2, 10, "c.pdf", "c".repeat(64),
                DraftDocument.Integrity.VERIFIED);
        assertTrue(DraftRules.missingDocuments(applicable,
                Map.of(applicant, firstPdf, dependent, childPdf)).isEmpty());
    }

    @Test
    void missingRequiredDocumentsAreReported() {
        var required = new RequiredDocument(1L, null, 1, true, null, null, null, null, OdnosiSeNa.STUDENT, null, true);
        required.setId(7L);
        var optional = new RequiredDocument(1L, null, 2, false, null, null, null, null, OdnosiSeNa.STUDENT, null, true);
        optional.setId(8L);
        var slots = Map.of(new Slot(7, null), required, new Slot(8, null), optional);
        assertEquals(List.of(new Slot(7, null)), DraftRules.missingDocuments(slots, Map.of()));
        var file = new DraftDocument(new Slot(7, null), "a.pdf", 1, 10, "k.pdf", "a".repeat(64),
                DraftDocument.Integrity.VERIFIED);
        assertTrue(DraftRules.missingDocuments(slots, Map.of(new Slot(7, null), file)).isEmpty());
    }
}
