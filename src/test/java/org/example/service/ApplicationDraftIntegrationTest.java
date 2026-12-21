package org.example.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.dao.UserDao;
import org.example.model.CiklusStudija;
import org.example.model.DraftDocument.Slot;
import org.example.model.HouseholdMember;
import org.example.model.HouseholdMember.Income;
import org.example.model.HouseholdMember.IncomeType;
import org.example.model.HouseholdMember.MemberStatus;
import org.example.model.HouseholdMember.Relation;
import org.example.model.StatusPrijave;
import org.example.service.ApplicationDraft.Changes;
import org.example.service.ApplicationDraft.Contact;
import org.example.service.ApplicationDraft.Studies;
import org.example.util.ConnectionProvider;
import org.example.util.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Pokreće se samo nad zasebnom lokalnom bazom sa svježe učitanim demo podacima. */
@Tag("integration")
@EnabledIfEnvironmentVariable(named = "VES43_TEST_PORT", matches = "[0-9]+")
class ApplicationDraftIntegrationTest {
    @TempDir Path directory;

    @AfterEach
    void logout() {
        Session.clear();
    }

    @Test
    void saveResumeReplaceAndRemoveWithoutSubmittingOrChangingAnotherProfile() throws Exception {
        String url = "jdbc:mysql://127.0.0.1:" + System.getenv("VES43_TEST_PORT")
                + "/estipendija_ves43_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";
        ConnectionProvider connections = () -> DriverManager.getConnection(url, "ves43_tester",
                System.getenv("VES43_TEST_PASSWORD"));
        UserDao users = new UserDao(connections);
        Session.setCurrentUser(users.findByUsername("demo.lejla").orElseThrow());
        var actor = Session.getCurrentUser();
        var service = new ApplicationService(connections, directory.resolve("stored"));
        long competition = service.available(actor).getFirst().getId();
        var initial = service.open(actor, competition);
        assertNull(initial.application().getId());
        assertTrue(initial.members().getFirst().applicant());
        var member = new HouseholdMember(-1, "Demo Roditelj", Relation.MAJKA, 1976, MemberStatus.ZAPOSLEN, false,
                List.of(new Income(IncomeType.PLATA, null, new BigDecimal("852.50")),
                        new Income(IncomeType.HONORAR, "Test", new BigDecimal("80.00"))));
        var members = List.of(initial.members().getFirst(), member);
        var slot = new Slot(initial.requirements().getFirst().getId(), null);
        var pdf = directory.resolve("dokaz.pdf");
        Files.writeString(pdf, "Nije PDF");
        var create = changes(initial, members, Map.of(slot, pdf), Set.of());
        assertThrows(IllegalArgumentException.class, () -> service.save(actor, create));
        assertNull(service.open(actor, competition).application().getId());
        try (var copies = Files.list(directory.resolve("stored"))) {
            assertEquals(0, copies.count());
        }
        try (var document = new PDDocument()) {
            document.addPage(new PDPage());
            try (var output = Files.newOutputStream(pdf)) {
                document.save(output);
            }
        }
        var saved = service.save(actor, create);
        assertThrows(IllegalArgumentException.class, () -> service.save(actor, create));
        var resumed = service.open(actor, competition);
        assertEquals(saved.application().getId(), resumed.application().getId());
        assertEquals("Nova adresa 2", resumed.student().getAdresa());
        assertEquals(initial.student().getNazivFakulteta(), resumed.student().getNazivFakulteta());
        assertEquals("Novi fakultet", resumed.application().getFakultetSnapshot());
        assertEquals(member.incomes(), resumed.members().getLast().incomes());
        assertEquals("dokaz.pdf", resumed.documents().get(slot).name());
        assertEquals(1, resumed.documents().get(slot).version());
        var invalid = Files.writeString(directory.resolve("neispravan.pdf"), "Ovo nije PDF");
        var second = new Slot(slot.requirementId(), null, 2);
        var rejected = changes(resumed, resumed.members(), Map.of(second, invalid), Set.of(slot));
        assertThrows(IllegalArgumentException.class, () -> service.save(actor, rejected));
        assertEquals(resumed.documents(), service.open(actor, competition).documents());
        try (var copies = Files.walk(directory.resolve("stored"))) {
            assertEquals(1, copies.filter(Files::isRegularFile).count());
        }
        var updated = service.save(actor, changes(resumed, resumed.members(), Map.of(slot, pdf), Set.of()));
        assertEquals(2, updated.documents().get(slot).version());
        var foreignMember = new HouseholdMember(99887766, "Tuđi član", Relation.OTAC, 1960,
                MemberStatus.PENZIONER, false, List.of());
        assertThrows(SecurityException.class, () -> service.save(actor, changes(updated,
                List.of(updated.members().getFirst(), foreignMember), Map.of(), Set.of(slot))));
        assertEquals(2, service.open(actor, competition).documents().get(slot).version());
        assertThrows(IllegalArgumentException.class, () -> service.save(actor,
                changes(resumed, resumed.members(), Map.of(), Set.of())));
        var removed = service.save(actor, changes(updated, List.of(updated.members().getFirst()), Map.of(), Set.of(slot)));
        assertTrue(removed.documents().isEmpty());
        assertEquals(1, removed.members().size());
        assertEquals(StatusPrijave.DRAFT, removed.application().getStatus());
        assertNull(removed.application().getBrojProtokola());
        assertNull(removed.application().getVrijemeZaprimanja());
        assertTrue(Files.exists(pdf));
        Session.setCurrentUser(users.findByUsername("demo.amar").orElseThrow());
        assertThrows(SecurityException.class, () -> service.open(actor, competition));
        var other = service.open(Session.getCurrentUser(), competition);
        assertNull(other.application().getId());
        assertEquals(1, other.members().size());
        Session.setCurrentUser(users.findByUsername("demo.tarik").orElseThrow());
        assertTrue(service.available(Session.getCurrentUser()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.open(Session.getCurrentUser(), competition));
        assertThrows(IllegalArgumentException.class, () -> service.save(Session.getCurrentUser(), create));
    }

    private Changes changes(ApplicationDraft draft, List<HouseholdMember> members, Map<Slot, Path> files,
                            Set<Slot> removals) {
        var app = draft.application();
        var studies = new Studies("Demo", "Novi fakultet", "Test", CiklusStudija.I, 2, new BigDecimal("9.10"));
        return new Changes(app.getKonkursId(), draft.categories().getFirst().getId(), app.getId(), app.getAzuriranAt(),
                draft.student().getAzuriranAt(), new Contact(null, "Nova adresa 2", "Vitez", "Vitez", null),
                studies, members, files, removals);
    }
}
