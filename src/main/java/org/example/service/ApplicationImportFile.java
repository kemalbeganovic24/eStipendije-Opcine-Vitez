package org.example.service;

import org.apache.commons.csv.CSVFormat;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.example.model.CiklusStudija;
import org.example.model.HouseholdMember;
import org.example.service.ApplicationDraft.Contact;
import org.example.service.ApplicationDraft.Studies;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipInputStream;

final class ApplicationImportFile {
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_ROWS = 500;
    private static final List<String> HEADER = List.of("Ime", "Prezime", "JMBG", "Datum rođenja", "Korisničko ime",
            "E-mail", "Ime roditelja", "Telefon", "Adresa", "Mjesto", "Općina", "Univerzitet", "Fakultet",
            "Smjer", "Ciklus", "Godina studija", "Prosjek");
    private static final DateTimeFormatter LOCAL_DATE = DateTimeFormatter.ofPattern("d.M.uuuu[.]")
            .withResolverStyle(ResolverStyle.STRICT);

    record Entry(int row, String firstName, String lastName, String jmbg, LocalDate birth, String username,
                 String email, Contact contact, Studies studies) {
        HouseholdMember applicant() {
            return new HouseholdMember(0, firstName + " " + lastName, HouseholdMember.Relation.STUDENT,
                    birth.getYear(), HouseholdMember.MemberStatus.STUDENT_UCENIK, true, List.of());
        }
    }

    private final List<Entry> entries = new ArrayList<>();
    private final Set<String> jmbgs = new HashSet<>();
    private final Set<String> usernames = new HashSet<>();
    private final Set<String> emails = new HashSet<>();
    private boolean headerRead;

    static List<Entry> read(Path path) {
        var file = new ApplicationImportFile();
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".csv") && !name.endsWith(".xlsx") && !name.endsWith(".xls")) {
            throw new IllegalArgumentException("Odaberite CSV ili Excel datoteku (.csv, .xlsx ili .xls).");
        }
        try (var input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IllegalArgumentException("Datoteka može imati najviše 5 MB.");
            if (name.endsWith(".csv")) file.csv(bytes);
            else file.excel(bytes);
        } catch (IOException | UncheckedIOException error) {
            throw new IllegalArgumentException("Datoteka se ne može pročitati. Provjerite format i koristite UTF-8 za CSV.", error);
        }
        if (file.entries.isEmpty()) throw new IllegalArgumentException("Datoteka ne sadrži prijave.");
        return List.copyOf(file.entries);
    }

    private void csv(byte[] bytes) throws IOException {
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        String header = text.lines().filter(line -> !line.isBlank()).findFirst().orElse("");
        var format = CSVFormat.RFC4180.builder().setDelimiter(header.contains(";") ? ';' : ',')
                .setIgnoreSurroundingSpaces(true).get();
        try (var parser = format.parse(new StringReader(text))) {
            for (var record : parser) {
                accept((int) parser.getCurrentLineNumber(), record.toList());
            }
        }
    }

    private void excel(byte[] bytes) throws IOException {
        // Ograniči i raspakovanu veličinu XLSX prije nego što POI učita radnu knjigu u memoriju.
        try (var archive = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            byte[] buffer = new byte[8192];
            long total = 0;
            while (archive.getNextEntry() != null) {
                for (int n; (n = archive.read(buffer)) != -1;) {
                    total += n;
                    if (total > 20L * 1024 * 1024) throw new IllegalArgumentException("Excel datoteka je prevelika.");
                }
            }
        }
        try (var workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            if (workbook.getNumberOfSheets() != 1) {
                throw new IllegalArgumentException("Koristite jednu radnu stranicu s prijavama.");
            }
            for (var row : workbook.getSheetAt(0)) {
                List<String> values = new ArrayList<>();
                for (int i = 0; i < row.getLastCellNum(); i++) {
                    values.add(value(row.getCell(i), row.getRowNum() + 1));
                }
                accept(row.getRowNum() + 1, values);
            }
        } catch (IllegalArgumentException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new IllegalArgumentException("Provjerite Excel datoteku i uklonite zaštitu lozinkom.", error);
        }
    }

    private String value(Cell cell, int row) {
        if (cell == null) return "";
        return switch (cell.getCellType()) {
            case BLANK -> "";
            case STRING -> cell.getStringCellValue();
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cell)) yield cell.getLocalDateTimeCellValue().toLocalDate().toString();
                String number = BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
                if (cell.getColumnIndex() == 2 && number.matches("[0-9]{12}")) number = "0" + number;
                yield number;
            }
            default -> throw invalid(row, "Koristite tekst, brojeve i datume bez formula i grešaka.");
        };
    }

    private void accept(int row, List<String> values) {
        if (values.stream().allMatch(String::isBlank)) return;
        if (values.size() < HEADER.size() || values.stream().skip(HEADER.size()).anyMatch(v -> !v.isBlank())) {
            throw invalid(row, "Očekuje se " + HEADER.size() + " kolona iz predloška.");
        }
        String[] v = values.stream().limit(HEADER.size()).map(String::strip).toArray(String[]::new);
        if (!headerRead) {
            for (int i = 0; i < v.length; i++) {
                if (!HEADER.get(i).equalsIgnoreCase(v[i])) {
                    throw invalid(row, "U koloni " + (i + 1) + " očekuje se zaglavlje „" + HEADER.get(i) + "”.");
                }
            }
            headerRead = true;
            return;
        }
        if (entries.size() >= MAX_ROWS) throw invalid(row, "Uvezite najviše 500 prijava odjednom.");
        try {
            LocalDate birth = date(v[3]);
            String jmbg = StudentValidation.jmbg(v[2], birth);
            String username = AccountValidation.username(v[4]);
            String email = AccountValidation.email(v[5]);
            if (!jmbgs.add(jmbg)) throw new IllegalArgumentException("JMBG se ponavlja u datoteci.");
            if (!usernames.add(username.toLowerCase(Locale.ROOT))) throw new IllegalArgumentException("Korisničko ime se ponavlja.");
            if (!emails.add(email.toLowerCase(Locale.ROOT))) throw new IllegalArgumentException("E-mail adresa se ponavlja.");
            String first = AccountValidation.personName(v[0], "Ime", 100, true);
            String last = AccountValidation.personName(v[1], "Prezime", 100, true);
            var contact = new Contact(v[6], v[8], v[9], v[10], v[7]).validated();
            if (!v[14].matches("(?i)I{1,3}")) throw new IllegalArgumentException("Ciklus mora biti I, II ili III.");
            if (!v[15].matches("[1-6]")) throw new IllegalArgumentException("Godina studija mora biti od 1 do 6.");
            BigDecimal average = DraftRules.decimal(v[16], "Prosjek");
            var studies = new Studies(v[11], v[12], v[13], CiklusStudija.valueOf(v[14].toUpperCase(Locale.ROOT)),
                    Integer.valueOf(v[15]), average == null ? null : average.setScale(2)).validated();
            var entry = new Entry(row, first, last, jmbg, birth, username, email, contact, studies);
            DraftRules.validateHousehold(List.of(entry.applicant()));
            entries.add(entry);
        } catch (IllegalArgumentException error) {
            throw invalid(row, error.getMessage());
        }
    }

    private LocalDate date(String text) {
        try {
            return text.contains(".") ? LocalDate.parse(text, LOCAL_DATE) : LocalDate.parse(text);
        } catch (DateTimeParseException error) {
            throw new IllegalArgumentException("Unesite datum rođenja u obliku dd.MM.gggg. ili gggg-MM-dd.");
        }
    }

    static IllegalArgumentException invalid(int row, String message) {
        return new IllegalArgumentException("Red " + row + " – " + message);
    }
}
