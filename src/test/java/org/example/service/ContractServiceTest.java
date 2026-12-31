package org.example.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.dao.ContractDao;
import org.example.dao.ContractViewDao;
import org.example.model.AuthUser;
import org.example.model.Role;
import org.example.model.SessionUser;
import org.example.model.StatusUgovora;
import org.example.model.Ugovor;
import org.example.model.User;
import org.example.util.Session;
import org.h2.tools.RunScript;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import static org.example.model.StatusUgovora.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContractServiceTest {
    private static final long WINNER = 64;
    private static final LocalDate DATE = LocalDate.of(2027, 10, 1);
    private static final LocalDate SIGNED_ON = DATE.plusDays(3);
    private static final BigDecimal MONTHLY = new BigDecimal("175.25");

    private Connection keeper;
    private ContractService service;
    private SessionUser admin;
    private long templateId;

    @BeforeEach
    void setup(@TempDir Path folder) throws SQLException, IOException {
        String url = "jdbc:h2:mem:ves149_" + UUID.randomUUID() + ";MODE=MySQL";
        keeper = DriverManager.getConnection(url);
        try (var sql = new InputStreamReader(ContractServiceTest.class.getResourceAsStream("contracts.sql"),
                StandardCharsets.UTF_8)) {
            RunScript.execute(keeper, sql);
        }
        service = new ContractService(() -> DriverManager.getConnection(url), folder, null);
        User user = new User(1, "Test", "Administrator", "admin", "admin@example.com", "hash", true);
        user.setId(7L);
        Session.setCurrentUser(new AuthUser(user, Role.ADMIN));
        admin = Session.getCurrentUser();
        templateId = service.saveTemplate(admin, "Stipendija", "Ugovor {{broj_ugovora}}\n{{student_ime_prezime}}");
    }

    @AfterEach
    void cleanup() throws SQLException {
        Session.clear();
        if (keeper != null) keeper.close();
    }

    @Test
    void listsOnlyWinnersOfPublishedFinalRankingWithTheirApplicationAndBankDetails() throws SQLException {
        var winner = new ContractViewDao.Candidate(WINNER, 41, "P-41", "Test Ana", "Uspjeh",
                "Stipendije 2027", 1, new BigDecimal("92.75"), "  0123456789  ", "  Test banka  ");
        assertEquals(List.of(winner), service.candidates(admin));
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource({
            "61, objavljena preliminarna lista",
            "62, nacrt konačne liste",
            "63, potvrđena ali neobjavljena konačna lista",
            "65, prijava ispod crte",
            "66, odbijena prijava",
            "99, nepostojeća stavka"
    })
    void rejectsIneligibleItemEvenWhenRequestedDirectly(long itemId, String scenario) throws SQLException {
        assertThrows(IllegalArgumentException.class,
                () -> service.create(admin, itemId, templateId, DATE, MONTHLY, 10), scenario);
        assertTrue(service.contracts(admin).isEmpty());
    }

    @Test
    void createsDraftWithSelectedApplicationTermsAndIndependentBankSnapshot() throws SQLException {
        long id = createDraft();
        updateBankDetails("9999999999", "Druga banka");

        var draft = contract(id);
        assertEquals(41L, draft.getPrijavaId());
        assertEquals(WINNER, draft.getRangStavkaId());
        assertEquals(templateId, draft.getSablonId());
        assertEquals(admin.id(), draft.getKreiraoKorisnikId());
        assertEquals("0123456789", draft.getBrojRacunaSnapshot());
        assertEquals("Test banka", draft.getNazivBankeSnapshot());
        assertEquals(List.of(new ContractViewDao.Row(id, 41, "UG-2027-0001", "Test Ana", "Stipendije 2027",
                "Uspjeh", MONTHLY, 10, new BigDecimal("1752.50"), DATE, null, NACRT, false)),
                service.contracts(admin));
    }

    @ParameterizedTest
    @CsvSource({
            ", Banka",
            "'', Banka",
            "' 123456789 ', Banka",
            "0123456789, ",
            "0123456789, ''",
            "0123456789, '   '"
    })
    void rejectsMissingBankOrAccountShorterThanTenCharacters(String account, String bank) throws SQLException {
        updateBankDetails(account, bank);
        var error = assertThrows(IllegalArgumentException.class, this::createDraft);
        assertTrue(error.getMessage().contains("broj računa i naziv banke"));
        assertTrue(service.contracts(admin).isEmpty());
    }

    @Test
    void requiresAnExistingActiveTemplate() throws SQLException {
        service.deactivateTemplate(admin, templateId);
        assertFalse(service.templates(admin).getFirst().active());
        assertThrows(IllegalArgumentException.class, this::createDraft);
        assertThrows(IllegalArgumentException.class,
                () -> service.create(admin, WINNER, 999, DATE, MONTHLY, 10));
        assertTrue(service.contracts(admin).isEmpty());

        long replacement = service.saveTemplate(admin, "Stipendija", "Novi ugovor {{broj_ugovora}}");
        long id = service.create(admin, WINNER, replacement, DATE, MONTHLY, 10);
        assertEquals(replacement, contract(id).getSablonId());
    }

    @Test
    void selectingSecondWinnerKeepsFirstApplicationAvailable() throws SQLException {
        try (var s = keeper.createStatement()) {
            s.execute("UPDATE rang_lista_stavke SET status_stipendije = 'OSTVARIO' WHERE id = 65");
        }
        var candidates = service.candidates(admin);
        assertEquals(2, candidates.size());
        long id = service.create(admin, 65, templateId, DATE, MONTHLY, 10);

        var selected = contract(id);
        assertEquals(65L, selected.getRangStavkaId());
        assertEquals(42L, selected.getPrijavaId());
        assertEquals("1234567890123456", selected.getBrojRacunaSnapshot());
        assertEquals("Banka B", selected.getNazivBankeSnapshot());
        assertEquals(List.of(candidates.getFirst()), service.candidates(admin));
    }

    @Test
    void existingContractExcludesTheEntireApplicationEvenOnAnotherFinalList() throws SQLException {
        createDraft();
        var original = service.contracts(admin);
        assertTrue(service.candidates(admin).isEmpty());
        assertThrows(IllegalArgumentException.class, this::createDraft);

        try (var s = keeper.createStatement()) {
            s.execute("UPDATE rang_liste SET status = 'OBJAVLJENA' WHERE id = 53");
        }
        assertTrue(service.candidates(admin).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> service.create(admin, 63, templateId, DATE.plusDays(1), MONTHLY, 10));
        assertEquals(original, service.contracts(admin));
    }

    @ParameterizedTest
    @CsvSource({", 10", "0, 10", "-1, 10", "175.251, 10", "175.25, 0", "175.25, 121"})
    void invalidTermsCannotCreateADraft(BigDecimal monthly, int installments) throws SQLException {
        assertThrows(IllegalArgumentException.class,
                () -> service.create(admin, WINNER, templateId, DATE, monthly, installments));
        assertTrue(service.contracts(admin).isEmpty());
    }

    @Test
    void draftRequiresContractDate() throws SQLException {
        assertThrows(IllegalArgumentException.class,
                () -> service.create(admin, WINNER, templateId, null, MONTHLY, 10));
        assertTrue(service.contracts(admin).isEmpty());
    }

    @Test
    void previewUsesSampleDataAndDownloadUsesSavedWinnerAndContract(@TempDir Path folder) throws Exception {
        var objects = new HashMap<String, byte[]>();
        var storage = mock(FileStorageService.class);
        doAnswer(call -> {
            objects.put(call.getArgument(0), Files.readAllBytes(call.getArgument(1)));
            return null;
        }).when(storage).upload(anyString(), any(Path.class), eq("application/pdf"));
        when(storage.download(anyString())).thenAnswer(call ->
                new ByteArrayInputStream(objects.get(call.getArgument(0, String.class))));
        String url = keeper.getMetaData().getURL() + ";MODE=MySQL";
        service = new ContractService(() -> DriverManager.getConnection(url), folder, () -> storage);
        Path preview = folder.resolve("pregled.pdf");
        service.previewTemplate(admin, templateId, preview);
        try (var pdf = Loader.loadPDF(preview.toFile())) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("PRIMJER-0001"));
            assertTrue(text.contains("Ime Prezime"));
        }
        assertTrue(service.contracts(admin).isEmpty());
        long id = createDraft();
        Path target = folder.resolve("ugovor.pdf");
        assertThrows(IllegalArgumentException.class, () -> service.downloadPdf(admin, id, target));
        assertFalse(Files.exists(target));
        service.generatePdf(admin, id);
        service.markSigned(admin, id, SIGNED_ON);
        service.downloadPdf(admin, id, target);
        try (var pdf = Loader.loadPDF(target.toFile())) {
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("UG-2027-0001"));
            assertTrue(text.contains("Ana Test"));
            assertFalse(text.contains("PRIMJER"));
        }
        assertThrows(IllegalArgumentException.class, () -> service.downloadPdf(admin, id, folder));
        var downloaded = Files.readAllBytes(target);
        assertEquals(1, objects.size());
        objects.values().iterator().next()[0] ^= 1;
        var error = assertThrows(IllegalArgumentException.class, () -> service.downloadPdf(admin, id, target));
        assertTrue(error.getMessage().contains("Integritet"));
        assertArrayEquals(downloaded, Files.readAllBytes(target));
        assertEquals(POTPISAN, contract(id).getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"KOMISIJA", "STUDENT"})
    void nonAdminsCannotGenerateOrDownloadContractPdf(Role role, @TempDir Path folder) throws Exception {
        long id = createDraft();
        service.generatePdf(admin, id);
        var user = new User(2, "Test", "Korisnik", "test", null, null, true);
        user.setId(8L);
        Session.setCurrentUser(new AuthUser(user, role));
        var actor = Session.getCurrentUser();
        Path target = folder.resolve("kopija.pdf");
        assertThrows(SecurityException.class, () -> service.previewTemplate(actor, templateId, target));
        assertThrows(SecurityException.class, () -> service.generatePdf(actor, id));
        assertThrows(SecurityException.class, () -> service.downloadPdf(actor, id, target));
        assertFalse(Files.exists(target));
    }

    @Test
    void preparedContractAllowsRegeneratingPdfBeforeSigning() throws SQLException {
        long id = createDraft();
        service.generatePdf(admin, id);
        Long firstPdf = contract(id).getPdfDatotekaId();
        assertNotNull(firstPdf);

        service.generatePdf(admin, id);
        var prepared = contract(id);
        assertEquals(PRIPREMLJEN, prepared.getStatus());
        assertNotNull(prepared.getPdfDatotekaId());
        assertNotEquals(firstPdf, prepared.getPdfDatotekaId());
        assertNull(prepared.getDatumPotpisivanja());
    }

    @Test
    void preparesSignsActivatesAndCompletesWithoutLosingPdfOrSigningDate() throws SQLException {
        long id = createDraft();
        assertThrows(IllegalArgumentException.class, () -> service.markSigned(admin, id, SIGNED_ON));
        assertThrows(IllegalArgumentException.class, () -> service.activate(admin, id));
        assertThrows(IllegalArgumentException.class, () -> service.complete(admin, id));
        assertStatus(id, NACRT, null, null);

        service.generatePdf(admin, id);
        Long pdfId = contract(id).getPdfDatotekaId();
        assertNotNull(pdfId);
        assertThrows(IllegalArgumentException.class, () -> service.markSigned(admin, id, null));
        assertThrows(IllegalArgumentException.class, () -> service.markSigned(admin, id, DATE.minusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> service.activate(admin, id));
        assertThrows(IllegalArgumentException.class, () -> service.complete(admin, id));
        assertStatus(id, PRIPREMLJEN, null, pdfId);

        service.markSigned(admin, id, SIGNED_ON);
        assertThrows(IllegalArgumentException.class, () -> service.generatePdf(admin, id));
        assertThrows(IllegalArgumentException.class, () -> service.markSigned(admin, id, SIGNED_ON.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> service.complete(admin, id));
        assertStatus(id, POTPISAN, SIGNED_ON, pdfId);

        service.activate(admin, id);
        assertThrows(IllegalArgumentException.class, () -> service.generatePdf(admin, id));
        assertThrows(IllegalArgumentException.class, () -> service.markSigned(admin, id, SIGNED_ON));
        assertThrows(IllegalArgumentException.class, () -> service.activate(admin, id));
        assertStatus(id, AKTIVAN, SIGNED_ON, pdfId);

        service.complete(admin, id);
        assertTerminal(id, ZAVRSEN, SIGNED_ON, pdfId);
    }

    @ParameterizedTest
    @EnumSource(value = StatusUgovora.class, names = {"NACRT", "PRIPREMLJEN", "POTPISAN", "AKTIVAN"})
    void terminationIsFinalAndPreservesExistingSignaturesAndPdfs(StatusUgovora from) throws SQLException {
        long id = createDraft();
        if (from != NACRT) service.generatePdf(admin, id);
        if (from == POTPISAN || from == AKTIVAN) service.markSigned(admin, id, DATE);
        if (from == AKTIVAN) service.activate(admin, id);
        var before = contract(id);
        assertEquals(from, before.getStatus());

        service.terminate(admin, id);
        assertTerminal(id, RASKINUT, before.getDatumPotpisivanja(), before.getPdfDatotekaId());
    }

    private void assertTerminal(long id, StatusUgovora status, LocalDate signed, Long pdfId) throws SQLException {
        assertStatus(id, status, signed, pdfId);
        assertThrows(IllegalArgumentException.class, () -> service.generatePdf(admin, id));
        assertThrows(IllegalArgumentException.class, () -> service.markSigned(admin, id, SIGNED_ON));
        assertThrows(IllegalArgumentException.class, () -> service.activate(admin, id));
        assertThrows(IllegalArgumentException.class, () -> service.complete(admin, id));
        assertThrows(IllegalArgumentException.class, () -> service.terminate(admin, id));
        assertStatus(id, status, signed, pdfId);
    }

    private void assertStatus(long id, StatusUgovora expected, LocalDate signed, Long pdfId) throws SQLException {
        var current = contract(id);
        assertEquals(expected, current.getStatus());
        assertEquals(signed, current.getDatumPotpisivanja());
        assertEquals(pdfId, current.getPdfDatotekaId());
    }

    private long createDraft() throws SQLException {
        return service.create(admin, WINNER, templateId, DATE, MONTHLY, 10);
    }

    private Ugovor contract(long id) throws SQLException {
        return new ContractDao().findById(keeper, id).orElseThrow();
    }

    private void updateBankDetails(String account, String bank) throws SQLException {
        try (var ps = keeper.prepareStatement("UPDATE studenti SET broj_racuna = ?, naziv_banke = ? WHERE id = 11")) {
            ps.setString(1, account);
            ps.setString(2, bank);
            assertEquals(1, ps.executeUpdate());
        }
    }
}
