package org.example.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.model.*;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember.*;
import org.example.service.ApplicationDetailsService.ApplicationDetails;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ApplicationReportTest {
    private static final LocalDateTime SUBMITTED = LocalDateTime.of(2025, 10, 6, 9, 20);

    private ApplicationDetails details(List<DocumentPreviewEntry> files) {
        var app = new Application(7L, 1L, 2L);
        app.setId(42L);
        app.setBrojProtokola("STIP-2025-0042");
        app.setVrijemeZaprimanja(SUBMITTED);
        app.setStatus(StatusPrijave.PODNESENA);
        app.setUniverzitetSnapshot("Univerzitet u Sarajevu");
        app.setFakultetSnapshot("Elektrotehnički fakultet");
        app.setSmjerSnapshot("Računarstvo i informatika");
        app.setCiklusStudijaSnapshot(CiklusStudija.I);
        app.setGodinaStudijaSnapshot(2);
        app.setProsjekOcjenaSnapshot(new BigDecimal("9.25"));
        var student = new Student(1L, LocalDate.of(2004, 4, 15), "Ogledna ulica 1", "Vitez", "Vitez");
        student.setTelefon("061 000 000");
        student.setJmbg("1234567890123");
        var user = new User(1, "Šejla", "Čolić", "test", "test@example.invalid", null, true);
        var competition = new Konkurs();
        competition.setNaziv("Konkurs za dodjelu studentskih stipendija");
        competition.setAkademskaGodina("2025/2026");
        var members = List.of(new HouseholdMember(1, "Šejla Čolić", Relation.STUDENT, 2004,
                        MemberStatus.STUDENT_UCENIK, true, List.of()),
                new HouseholdMember(2, "Đurđa Čolić", Relation.MAJKA, 1980, MemberStatus.ZAPOSLEN, false,
                        List.of(new Income(IncomeType.PLATA, null, new BigDecimal("1200.00")))));
        return new ApplicationDetails(app, student, new AuthUser(user, Role.STUDENT), competition, members, files, false);
    }

    private RequiredDocument requirement(long id, boolean mandatory, OdnosiSeNa target) {
        var r = new RequiredDocument(1L, 2L, (int) id, mandatory, null, null, null, null, target, null, true);
        r.setId(id);
        return r;
    }

    private DocumentPreviewEntry file(Slot slot, String name, int version) {
        return new DocumentPreviewEntry(version, "Potvrda o redovnom studiju", name, 1000, version,
                SUBMITTED, StatusDokumenta.NA_CEKANJU, null, true, null, null, slot);
    }

    ApplicationReport sample() {
        var slot = new Slot(1, null);
        var d = details(List.of(file(slot, "studij.pdf", 2), file(slot, "stara.pdf", 1)));
        return ApplicationReport.build(d, "Uspjeh u studiranju", List.of(
                requirement(1, true, OdnosiSeNa.STUDENT), requirement(2, true, OdnosiSeNa.STUDENT),
                requirement(3, false, OdnosiSeNa.STUDENT)), Map.of(
                1, new TipDokumenta(1, "STUDIJ", "Potvrda o redovnom studiju"),
                2, new TipDokumenta(2, "OCJENE", "Uvjerenje o položenim ispitima")));
    }

    @Test
    void reportsOnlyRequiredMissingDocumentsAndLatestVersion() throws Exception {
        var report = sample();
        assertEquals(List.of("Uvjerenje o položenim ispitima", "Platna lista · Đurđa Čolić"), report.missing());
        try (var pdf = Loader.loadPDF(ApplicationReportPdf.render(report))) {
            var text = new PDFTextStripper().getText(pdf);
            for (String part : List.of("e-Stipendije Vitez", "DATUM IZDAVANJA", "Šejla Čolić", "STIP-2025-0042",
                    "NEDOSTAJE", "Platna lista", "studij.pdf", "9,25")) assertTrue(text.contains(part), part);
            assertFalse(text.contains("stara.pdf"));
            assertFalse(text.contains("1234567890123"));
        }
    }

    @Test
    void matchesEachMemberAndIncomeSeparately() {
        var d = details(List.of(file(new Slot(5, 1L), "student.pdf", 1),
                file(new Slot(0, 2L, 1, IncomeType.PLATA), "plata.pdf", 1)));
        var report = ApplicationReport.build(d, "Test", List.of(requirement(5, true, OdnosiSeNa.CLAN_DOMACINSTVA)),
                Map.of(5, new TipDokumenta(5, "POTVRDA", "Potvrda")));
        assertEquals(List.of("Potvrda · Đurđa Čolić"), report.missing());
    }

    @Test
    void checksConditionalProofsAndAgeAtSubmission() {
        var original = details(List.of());
        var people = new ArrayList<>(original.household());
        people.add(new HouseholdMember(3, "Edin", Relation.BRAT, 2008, MemberStatus.STUDENT_UCENIK, false, List.of()));
        var d = new ApplicationDetails(original.application(), original.student(), original.candidateAccount(),
                original.competition(), people, List.of(), false);
        var school = requirement(1, false, OdnosiSeNa.STUDENT);
        school.setNapomena("Uslovno: školovanje");
        var report = ApplicationReport.build(d, "Test", List.of(school,
                requirement(2, false, OdnosiSeNa.CLAN_DOMACINSTVA),
                requirement(3, true, OdnosiSeNa.SVI_PUNOLJETNI)), Map.of(
                1, new TipDokumenta(1, "POTVRDA_SKOL", "Školovanje"),
                2, new TipDokumenta(2, "DOKAZ_PRIMANJA", "Primanja"),
                3, new TipDokumenta(3, "POTVRDA", "Potvrda")));
        assertEquals(List.of("Školovanje · Edin · Uslovno: školovanje", "Primanja · Đurđa Čolić",
                "Potvrda · Šejla Čolić", "Potvrda · Đurđa Čolić"), report.missing());
    }

    @Test
    void wrapsLongNamesAndRepeatsHeaderOnEveryPage() throws Exception {
        var files = new ArrayList<DocumentPreviewEntry>();
        for (int i = 1; i <= 35; i++) files.add(file(new Slot(1, null, i), "ž".repeat(150) + i + ".pdf", 1));
        var report = new ApplicationReport(details(files), "Test", List.of(), files);
        try (var pdf = Loader.loadPDF(ApplicationReportPdf.render(report))) {
            assertTrue(pdf.getNumberOfPages() > 1);
            var text = new PDFTextStripper().getText(pdf);
            assertEquals(pdf.getNumberOfPages(), text.split("e-Stipendije Vitez").length - 1);
            assertTrue(text.contains("35.pdf"));
            assertFalse(text.contains("NEDOSTAJE"));
        }
    }
}
