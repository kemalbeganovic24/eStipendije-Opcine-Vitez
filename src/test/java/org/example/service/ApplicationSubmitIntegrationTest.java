package org.example.service;

import org.example.dao.UserDao;
import org.example.model.CiklusStudija;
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
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** VES-115: podnošenje prijave. Isti uslovi pokretanja kao ApplicationDraftIntegrationTest. */
@Tag("integration")
@EnabledIfEnvironmentVariable(named = "VES43_TEST_PORT", matches = "[0-9]+")
class ApplicationSubmitIntegrationTest {
    @TempDir Path directory;

    @AfterEach
    void logout() {
        Session.clear();
    }

    @Test
    void submitIsRejectedUntilDraftIsCompleteAndStaysDraft() throws Exception {
        String url = "jdbc:mysql://127.0.0.1:" + System.getenv("VES43_TEST_PORT")
                + "/estipendija_ves43_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";
        ConnectionProvider connections = () -> DriverManager.getConnection(url, "ves43_tester",
                System.getenv("VES43_TEST_PASSWORD"));
        UserDao users = new UserDao(connections);
        Session.setCurrentUser(users.findByUsername("demo.amar").orElseThrow());
        var actor = Session.getCurrentUser();
        var service = new ApplicationService(connections, directory.resolve("stored"));
        long competition = service.available(actor).getFirst().getId();

        // Bez sačuvanog nacrta nema podnošenja.
        var initial = service.open(actor, competition);
        var noDraft = assertThrows(IllegalArgumentException.class, () -> service.submit(actor, competition));
        assertTrue(noDraft.getMessage().contains("Prvo sačuvajte"));

        // Prosjek ispod minimuma kategorije.
        var lowAverage = service.save(actor, changes(initial, new BigDecimal("6.00")));
        var low = assertThrows(IllegalArgumentException.class, () -> service.submit(actor, competition));
        assertTrue(low.getMessage().contains("ispod minimuma"));

        // Dovoljan prosjek, ali nema obaveznih priloga.
        var enough = service.save(actor, changes(lowAverage, new BigDecimal("9.10")));
        var documents = assertThrows(IllegalArgumentException.class, () -> service.submit(actor, competition));
        assertTrue(documents.getMessage().contains("Nedostaju obavezni prilozi"));

        // Nijedan neuspjeli pokušaj ne smije promijeniti status ni izdati protokol.
        var after = service.open(actor, competition).application();
        assertEquals(enough.application().getId(), after.getId());
        assertEquals(StatusPrijave.DRAFT, after.getStatus());
        assertNull(after.getBrojProtokola());
        assertNull(after.getVrijemeZaprimanja());

        // Podnošenje je dozvoljeno samo studentu.
        Session.setCurrentUser(users.findByUsername("demo.admin").orElseThrow());
        assertThrows(SecurityException.class, () -> service.submit(actor, competition));
    }

    private Changes changes(ApplicationDraft draft, BigDecimal average) {
        var app = draft.application();
        var studies = new Studies("Demo", "Novi fakultet", "Test", CiklusStudija.I, 2, average);
        return new Changes(app.getKonkursId(), draft.categories().getFirst().getId(), app.getId(), app.getAzuriranAt(),
                draft.student().getAzuriranAt(), new Contact("Test", "Nova adresa 2", "Vitez", "Vitez", "061 123 456"),
                studies, draft.members(), Map.of(), Set.of());
    }
}
