# Vitez eStipendija

[![CI](https://github.com/kemalbeganovic24/eStipendije-Opcine-Vitez/actions/workflows/ci.yml/badge.svg)](https://github.com/kemalbeganovic24/eStipendije-Opcine-Vitez/actions/workflows/ci.yml)

Desktop aplikacija za upravljanje stipendijama Općine Vitez.

*Radni naziv projekta. Projektni zadatak iz predmeta Metode razvoja softvera, Politehnički fakultet Univerziteta u Zenici, akademska 2026/2027.*


---

## 1. O projektu

### Problem
Dodjela općinskih stipendija se danas oslanja na papirne prijave, ručnu provjeru dokumenata i ručno bodovanje. To je sporo, podložno greškama i teško za praćenje, a građani nemaju uvid u to kako je odluka donesena. Studenti moraju fizički dostavljati prijave u općinu.

### Rješenje
Vitez eStipendija digitalizira cijeli proces: student sam podnosi prijavu elektronski, bez odlaska u općinu, a općinska služba upravlja konkursom, raspoređuje prijave komisiji, provjerava ih i boduje po pravilniku, te izrađuje rang-liste, ugovore i izvještaje u PDF formatu.

### Ciljevi
- Studentima omogućiti podnošenje prijave bez odlaska u općinu
- Smanjiti papirologiju i vrijeme potrebno komisiji za obradu prijava
- Osigurati pravedno i ponovljivo bodovanje prema pravilniku
- Povećati transparentnost kroz evidenciju svake izmjene (audit log)
- Omogućiti brzo generisanje rang-lista, ugovora i izvještaja

### Naručilac
Općina Vitez, Služba za društvene djelatnosti. *(Status saradnje: u razgovoru.)*

---

## 2. Korisničke uloge

- **Administrator (općinski službenik):** upravlja konkursima, kriterijima, korisnicima (dodaje i uređuje korisnike, među njima i članove komisije, te ih deaktivira ili briše), dodjeljuje prijave komisiji, vodi postavke i backup, ima uvid u sve prijave i audit log
- **Član komisije:** vidi samo prijave koje su mu dodijeljene, pregleda ih i razmatra, boduje, korigira bodove uz obrazloženje, pravi i potvrđuje rang-listu, odlučuje o žalbama
- **User (student / aplikant):** unosi svoje podatke, prilaže PDF dokumente uz nacrt, vidi samo vlastitu prijavu i prati njen status.

Student ne vidi tuđe prijave, korisnike ni postavke konkursa. Komisija ne unosi i ne mijenja prijave.

---

## 3. Funkcionalnosti

### VES-105 – Pregled konkursa za komisiju

Aktivni član komisije otvara **Konkursi** i čita otvorene, zatvorene, objavljene i arhivirane konkurse na kojima je aktivno imenovan, čak i prije raspodjele prijava. Nacrti nisu vidljivi. Zaseban ekran prikazuje osnovne podatke, kategorije, kriterije i skale, dokumentacijske zahtjeve i članstvo bez administrativnih dugmadi. Sve promjene konfiguracije ostaju isključivo administratorske. Komisija može pokrenuti postojeći izračun bodova samo uz status konkursa ZATVOREN, aktivan račun i aktivnu nezavršenu vlastitu dodjelu; konačna, povučena i nacrt prijave se ne boduju. Čitanje bodova ponovo provjerava pristup prijavi. Odobravanje, odbijanje i traženje dopune dokumenta također su dozvoljeni samo na zatvorenom konkursu uz aktivnu vlastitu dodjelu i odgovarajuću fazu prijave, a dopuna i uz važeći rok. Na otvorenom konkursu dokumenti su dostupni samo za pregled; pravo studenta da dostavi već zatraženu dopunu do roka ostaje nepromijenjeno. Generisanje rang-liste nije bodovanje: komisija ga ne može pokrenuti dok je konkurs otvoren ili nacrt; zatvoren i objavljen konkurs (konačna lista nakon žalbi) zadržavaju mogućnost generisanja uz aktivno imenovanje. Arhivirani konkurs je samo za čitanje. Postojeći administratorski tok je nepromijenjen. Provjere se izvršavaju na servisu unutar transakcije, bez promjena šeme baze.

### Autentifikacija i autorizacija
- Prijava korisnika, hashiranje lozinki (BCrypt)
- Kontrola pristupa po ulogama u cijelom interfejsu, uz provjeru u servisnom sloju
- Promjena lozinke, zaključavanje računa nakon više neuspjelih pokušaja

### Konkursi
- Administrator na ekranu **Konkursi** može pretraživati naziv ili akademsku godinu i kombinovati filtere statusa i godine. Rezultati se mijenjaju tokom unosa. **Osvježi** ponovo učitava podatke uz zadržavanje dostupnih filtera, a **Očisti filtere** vraća sve konkurse.
- Kreiranje i uređivanje konkursa, kategorija, rokova (datum i sat isteka roka)
- Definisanje kriterija bodovanja i obaveznih dokumenata
- Statusi konkursa: nacrt, otvoren, zatvoren, objavljen, arhiviran

#### Kategorije konkursa (VES-37)

U meniju **Konkursi** administrator bira nacrt, zatim **Kategorije → Dodaj iz obrasca**.
Unosi kvotu za svaku željenu kategoriju. Prazna polja se preskaču. Predlošci prate
[prijavne obrasce za 2025/2026. godinu](docs/Vitez_eStipendija_potrebna_dokumentacija.pdf).

| Bez bodovanja | Uz bodovanje |
| --- | --- |
| BB1 – Učenici generacije srednje škole na prvoj godini studija | A – Visok prosjek ocjena |
| BB2 – Studenti romske populacije | B – Deficitarna zanimanja |
| BB3 – Studenti bez oba roditelja | C – Slabiji socioekonomski status |
| BB4 – Studenti s invalidnošću 90% ili 100% | |

**Spremi** dodaje odabrane kategorije kao aktivne u jednoj transakciji. Zbir svih aktivnih kvota
ne smije preći broj stipendija konkursa. Za druge kategorije postoji **Dodaj ručno**.
Naziv, opis, kvota, minimalni prosjek i aktivnost uređuju se preko **Izmijeni** dok je konkurs nacrt.
Kriteriji i zahtijevani dokumenti podešavaju se zasebno na odgovarajućim karticama.

#### Obavezni dokumenti po kategoriji (VES-39)

U nacrtu konkursa otvorite **Dokumenti → Dodaj iz obrasca** i odaberite kategoriju.
Za poznate kategorije aplikacija prepoznaje obrazac po nazivu. Za ručno unesene kategorije
možete odabrati obrazac ili dodavati dokumente pojedinačno preko **Dodaj**.

| Obrazac | Obavezni tipovi | Uslovni tipovi |
| --- | ---: | ---: |
| BB1 i BB2 | 5 | 0 |
| BB3 | 6 | 0 |
| BB4 | 7 | 0 |
| A i B | 5 | 2 |
| C | 6 | 5 |

**Spremi** dodaje nedostajuće tipove u šifrarnik i nove zahtjeve za odabranu kategoriju.
Za isti tip i istu osobu postojeći zahtjev kategorije ili cijelog konkursa ostaje nepromijenjen.
Prije otvaranja provjerite neaktivne zahtjeve i ograničenja po godini ili ciklusu.
Filter kategorije uključuje i zajedničke dokumente konkursa.

Pri ručnom dodavanju dokumenta odaberite **Obavezno**, **Uslovno** ili **Opcionalno**.
Za uslovni prilog u napomeni opišite kada se dostavlja. U koraku **Dokumenti** uz svaki zahtjev
postoji zasebno dugme **Dodaj PDF**. Brojač pokazuje koliko obaveznih zahtjeva ima priložen PDF.
Za BB3 oba smrtna lista prilažu se uz isti zahtjev.

Ako je u koraku **Porodica** brat ili sestra označen kao student ili učenik, potvrda o školovanju
iz obrasca C označava se kao obavezna uz imena iz kućne liste. Za dokaz o primanjima svakog člana
prikazuje se uputa prema njegovom statusu. Za uslove koji se ne mogu utvrditi iz prijave
student vidi oznaku **Uslovno** i objašnjenje.

Na otvorenom DEMO konkursu za 2026/2027. nakon CIPS-a slijedi sedam dodatnih priloga iz
obrazaca A i B. Tabele `dodatni_zahtjevi_nacrta` i `dodatni_prilozi_nacrta` čuvaju spisak
i pojedinačne verzije PDF-ova. Prilozi su dio studentskog nacrta i ne mijenjaju službene
zahtjeve zaključanog konkursa ili ranije podnesene prijave.

### Prijave i dokumenti
- Svaki član može imati jedno primanje ili biti bez primanja. Nakon unosa plate, penzije, socijalne pomoći, honorara ili drugog primanja u koraku **Dokumenti** pojavljuje se polje za PDF s imenom člana. Pri promjeni vrste primanja prethodno priloženi dokaz treba izričito ukloniti. Tabela `dokazi_primanja_nacrta` čuva verzije dokaza za koje konkurs nema odgovarajući zahtjev.
- Za nastavak i spremanje nacrta obavezna su sva polja ličnih podataka i studija. Godina studija u prijavi može biti od 1 do 6. U koraku **Porodica** prikazuju se broj članova, ukupna mjesečna primanja i prosjek po članu u KM. Prosjek uključuje podnosioca i članove bez primanja.
- U desktop aplikaciji student otvara **Prijava na konkurs**, bira otvoreni konkurs i kategoriju te prolazi kroz **Lične podatke**, **Školovanje**, **Porodicu** i **Dokumente**. Dugme **Sačuvaj nacrt** sprema prijavu u statusu `DRAFT`. Ponovnim izborom istog konkursa nastavlja se postojeći nacrt. Podnošenje i dodjela broja protokola su zaseban korak.
- Kontaktni podaci se čuvaju na studentskom profilu. Podaci o studiju se preuzimaju iz profila pri prvom unosu, a daljnje izmjene važe samo za tu prijavu. Kućna lista uključuje podnosioca i primanja po članu.
- U koraku **Dokumenti** odaberite **Dodaj PDF** uz traženi dokument studenta ili člana domaćinstva. Možete odabrati više PDF-ova. **Zamijeni PDF** čuva novu verziju pojedinog priloga. **Ukloni** označava sve verzije tog priloga za brisanje, a **Vrati** poništava uklanjanje prije spremanja.
- Aplikacija prihvata PDF dokumente do **10 MB po datoteci**, uključujući tačno 10 485 760 bajtova. Konkurs može odrediti manji limit za pojedini zahtjev. Dozvoljena veličina prikazuje se uz svaki zahtjev.
- Nakon odabira aplikacija provjerava nastavak `.pdf`, MIME tip, veličinu, PDF zaglavlje i strukturu dokumenta. PDF mora imati barem jednu stranicu i biti bez šifriranja. Ako jedna datoteka u grupi ne prođe provjeru, cijeli novi odabir se odbija i prethodni prilozi ostaju sačuvani.
- Klikom na **Sačuvaj nacrt** aplikacija ponovo provjerava veličinu i sadržaj svakog novog ili zamijenjenog PDF-a prema važećim pravilima konkursa. Nacrt se može spremiti i bez svih obaveznih priloga.
- Student sam podnosi prijavu: lični podaci, studij, kategorija, članovi domaćinstva i primanja
- Sistem automatski dodjeljuje broj prijave, bilježi vrijeme zaprimanja i provjerava rok konkursa
- Zaštita od dvostrukih prijava: jedan student ima jednu prijavu po konkursu
- Pregled dokumenata u aplikaciji, odobravanje ili odbijanje uz napomenu

#### Moje prijave (VES-122)

Student na ekranu **Moje prijave** vidi svoje nacrte i podnesene prijave, trenutni status,
konkurs i kategoriju. Podnesene prijave imaju broj protokola i vrijeme zaprimanja.
Nakon objave rang-liste student vidi svoju poziciju, bodove i ishod dodjele.
Prikazuje se posljednja objavljena verzija konačne liste za kategoriju, a do njene objave
posljednja objavljena preliminarna lista. Dugme **Osvježi** ponovo učitava podatke.

### Raspodjela, bodovanje i rang-liste
- Nasumična i ravnomjerna raspodjela prijava članovima komisije
- Automatski izračun bodova iz konfigurabilnih pravila
- Ručna korekcija bodova uz obavezno obrazloženje
- Rang-liste s pravilima izjednačenja, potvrda i objava
- Čuvanje verzija rang-lista (preliminarna i konačna)

#### VES-55 – Moje dodijeljene prijave

Član komisije kroz zaseban ekran vidi isključivo svoje neotkazane dodjele za konkurse u kojima je aktivno imenovan. Račun i uloga se provjeravaju u servisu pri svakom učitavanju. Jedan parametrizovan upit vraća samo potrebne kolone i koristi postojeće indekse dodjela i članstva; ne učitava PDF, osjetljive podatke profila ni prijave drugih članova. Ukupan broj, konkursi i filtrirani rezultati potiču iz istog autorizovanog rezultata upita. Filteri obuhvataju konkurs, status prijave, status dodjele i doslovnu pretragu protokola ili tačnog ID-a studenta; osvježi i povratak iz detalja zadržavaju važeće filtere, ali ponovo učitavaju podatke. Neuspjelo osvježavanje ne ostavlja stare redove dostupnim. Detalji, dokumenti i njihove provjere prava koriste postojeću implementaciju VES-138 (i povezane VES zadatke kada se spoje). Ekran ne mijenja statuse, ne raspodjeljuje prijave i ne zahtijeva izmjene baze ili konfiguracije.

### Izvještaji i ugovori
- Izvoz rang-lista i izvještaja u PDF (iText / PDFBox) i Excel
- Generisanje ugovora za stipendiste iz šablona

### Dodatno
- Dashboard i grafikoni (prijave po kategoriji, školi i prosjeku)
- Pretraga i filtriranje, svijetla i tamna tema
- Backup baze podataka
- Notifikacije u aplikaciji
- Audit log: ko je, šta i kada promijenio

---

## 4. Tok procesa

1. Administrator kreira konkurs, kategorije, kriterije i listu obaveznih dokumenata, pa ga otvori za prijave
2. Student upisuje svoje podatke, bira kategoriju, unosi članove domaćinstva i primanja te prilaže PDF dokumente uz nacrt
3. Pri podnošenju sistem provjerava rok, dodjeljuje broj prijave i bilježi vrijeme zaprimanja. Student prati status prijave
4. Nakon isteka roka, konkurs se zatvara za nove prijave
5. Administrator nasumično i ravnomjerno raspoređuje prijave članovima komisije
6. Svaki član komisije pregleda samo svoje prijave, provjerava dokumente i po potrebi traži dopunu
7. Sistem računa bodove, a komisija može korigovati uz obrazloženje
8. Generiše se preliminarna rang-lista i otvara žalbeni rok
9. Nakon žalbi komisija potvrđuje konačnu listu
10. Generišu se ugovori i izvještaji, a konkurs se arhivira

### Statusi prijave
DRAFT, PODNESENA, U_PROVJERI, DOPUNA_TRAŽENA, PROVJERENA, BODOVANA, NA_RANG_LISTI, ODOBRENA, ODBIJENA, ŽALBA, KONAČNA, POVUČENA

#### VES-53 — Dozvoljeni prelazi statusa

Centralna pravila su definisana u `StatusPrijave` i dostupna kroz
`ApplicationStatusService`. Nazivi u kodu i bazi ostaju nepromijenjeni.

| Trenutni status | Dozvoljeni sljedeći statusi |
|---|---|
| DRAFT | PODNESENA |
| PODNESENA | U_PROVJERI, DOPUNA_TRAZENA, POVUCENA |
| U_PROVJERI | PROVJERENA, DOPUNA_TRAZENA |
| DOPUNA_TRAZENA | U_PROVJERI, POVUCENA |
| PROVJERENA | BODOVANA, DOPUNA_TRAZENA |
| BODOVANA | NA_RANG_LISTI |
| NA_RANG_LISTI | ZALBA, ODOBRENA, ODBIJENA |
| ZALBA | NA_RANG_LISTI |
| ODOBRENA | KONACNA |
| ODBIJENA | KONACNA |
| KONACNA | — (završno stanje) |
| POVUCENA | — (završno stanje) |

Direktni prelazi iz PODNESENA i PROVJERENA u DOPUNA_TRAZENA
zadržani su radi kompatibilnosti s postojećim triggerom pregleda dokumenata.
Ovo su strukturna pravila; ovlaštenja, rokovi, obavezni dokumenti i drugi
poslovni preduslovi i dalje se provjeravaju u namjenskim servisima.
Prelaz u POVUCENA ne znači automatsko povlačenje po isteku roka.
DAO odbija nedozvoljene prelaze i koristi očekivani trenutni status u
uslovu UPDATE-a radi zaštite od zastarjelih izmjena. Podnošenje prijave
koristi centralni servis u postojećoj transakciji, uz postojeći audit i
generisanje protokola. Nema izmjena sheme ili SQL triggera; direktni SQL
izvan aplikacije nije obuhvaćen ovom servisnom validacijom.

---

## 5. Arhitektura

Slojevita (MVC + DAO) desktop aplikacija koja direktno koristi MySQL bazu.

```
+---------------------------------------------+
| VIEW        FXML + CSS                      |
+---------------------------------------------+
| CONTROLLER  JavaFX kontroleri               |
+---------------------------------------------+
| SERVICE     bodovanje, rang-liste, statusi  |
+---------------------------------------------+
| DAO         pristup bazi (JDBC)             |
+---------------------------------------------+
| MySQL       baza podataka                   |
+---------------------------------------------+
  UTIL: PDF, konekcija, validacija, backup
```

Pravila:
- Kontroleri ne pristupaju bazi direktno, samo preko servisa i DAO sloja
- Poslovna pravila (bodovanje, statusi, vlasništvo nad prijavom) žive samo u servisnom sloju
- Svi SQL upiti koriste PreparedStatement (zaštita od SQL injectiona)
- Desktop aplikacija šalje nove PDF priloge u Cloudflare R2. U bazi čuva ključ objekta, veličinu, MIME tip, SHA-256 i ostale metapodatke.

**Ograničenje trenutne arhitekture:** desktop aplikacija se spaja direktno na bazu, pa svaka kopija aplikacije ima pristupne podatke. To je prihvatljivo za razvoj i demonstraciju na izmišljenim podacima, ali ne za stvarne studente (pogledati poglavlje 14 i 15).

---

## 6. Model podataka (pregled)

Glavne tabele:
- **users**, **roles**: korisnici i uloge
- **competitions**, **categories**, **criteria**, **required_documents**: konkursi i pravila
- **candidates**, **applications**, **application_documents**: kandidati, prijave i dokumenti
- **household_members**: članovi domaćinstva i primanja
- **deficit_professions**: lista deficitarnih zanimanja po prioritetu
- **score_items**: bodovi po kriteriju (automatski i ručni)
- **application_assignments**: raspodjela prijava članovima komisije
- **appeals**: žalbe
- **contracts**, **payments**: ugovori i evidencija isplata
- **audit_log**: evidencija izmjena

Ključne veze: jedan konkurs ima više kategorija, kriterija i prijava, jedna prijava ima više dokumenata, bodova i žalbi, jedan kandidat može imati samo jednu prijavu po konkursu, a svaka prijava pripada tačno jednom studentu.

Detaljan ER dijagram: `docs/er-dijagram`.

---

## 7. Bodovanje

Pravila bodovanja se ne pišu u kod, nego se čuvaju u bazi (tabela `criteria`) i mijenjaju iz aplikacije, jer se pravilnik mijenja iz godine u godinu.

Tipovi kriterija:
- **FORMULA:** bodovi se računaju iz vrijednosti (npr. prosjek)
- **SKALA:** vrijednosti se mapiraju na bodove (npr. broj članova domaćinstva)
- **DA_NE:** fiksni bodovi ako je uslov ispunjen

Pravila dosljednosti bodovanja (provjeravaju se u servisnom sloju, a dodatno ih čuvaju ograničenja i triggeri u bazi):
- kriterij mora pripadati konkursu i kategoriji prijave koja se boduje
- bodovi po kriteriju ne smiju prelaziti dozvoljeni maksimum
- svaka ručna korekcija bodova zahtijeva obrazloženje i bilježi se u audit log
- kriterij koji je već korišten za bodovanje ne mijenja se, nego se deaktivira

---

## 8. Tehnologije

- **Jezik:** Java 27
- **GUI:** JavaFX (FXML, CSS)
- **Baza:** MySQL 8, JDBC, HikariCP
- **PDF:** iText / PDFBox
- **Sigurnost:** BCrypt
- **Build:** Maven
- **Testiranje:** JUnit 5
- **Version control:** Git + GitHub
- **CI/CD:** GitHub Actions
- **Upravljanje zadacima:** YouTrack
- **Dizajn:** Figma, draw.io / PlantUML

---

## 9. Struktura repozitorija

```
stipvitez/
  src/
    main/
      java/ba/vitez/stipvitez/
        model/        - entiteti
        dao/          - Data Access Object sloj
        service/      - poslovna logika
        controller/   - JavaFX kontroleri
        util/         - PDF, konekcija, validacija, backup
        Main.java
      resources/
        view/         - FXML datoteke
        css/          - teme
        application.example.properties
    test/java/        - JUnit testovi
  db/
    schema.sql        - šema baze
    triggers.sql      - SQL triggeri
    seed.sql          - testni podaci (izmišljeni)
  docs/               - ER, use case, UML, testni plan
  .github/workflows/
    ci.yml
  pom.xml
```

---

## 10. Pokretanje projekta
### Pokretanje JavaFX aplikacije (Maven Wrapper)

Projekat koristi JavaFX, JDK 27 i Maven. Za pokretanje nije potrebno zasebno instalirati Maven jer projekat sadrži Maven Wrapper.

**Postupak:**

1. Klonirati GitHub repozitorij i otvoriti folder projekta u IntelliJ IDEA.
2. U IntelliJ-u podesiti Project SDK na JDK 27.
3. Učitati Maven zavisnosti iz `pom.xml`.
4. Otvoriti terminal u glavnom folderu projekta.

Na Windowsu pokrenuti:

```powershell
.\mvnw.cmd clean javafx:run
```

Na Linuxu i macOS-u:

```bash
./mvnw clean javafx:run
```

Aplikacija će otvoriti JavaFX prozor s naslovom **eStipendija Vitez**.

Za zaustavljanje aplikacije zatvoriti JavaFX prozor ili prekinuti proces u terminalu pomoću `Ctrl + C`.

**Napomena:** Trenutna verzija aplikacije prikazuje samo početni JavaFX prozor. Funkcionalnosti koje zahtijevaju MySQL
bazu bit će dostupne nakon implementacije baze podataka i DAO sloja.
### Preduvjeti

- JDK 27
- Maven Wrapper (uključen u projekat)
- Pristup razvojnom Aiven MySQL servisu
- Lokalno podešene environment varijable
- Aiven CA certifikat i Java PKCS12 truststore

### 1. Baza podataka

Aplikacija koristi MySQL bazu `estipendija` na Aiven Cloud platformi.

SQL skripte nalaze se u folderu `db/`:

- `schema.sql` – struktura baze podataka
- `triggers.sql` – SQL triggeri
- `seed.sql` – početni razvojni i testni podaci

Skripte ne treba ponovo izvršavati na postojećoj zajedničkoj bazi bez prethodnog dogovora s timom. Izmjene šeme radi samo jedan član tima, preko numerisanih migracija u `db/migrations/`, uz pull request.

### 2. Konfiguracija JDBC konekcije

Aplikacija koristi `src/main/resources/application.properties`, koji sadrži reference na environment varijable bez stvarnih lozinki.

Svaki član tima mora lokalno podesiti:

| Varijabla | Opis |
|---|---|
| `DB_HOST` | Puna Host adresa iz Aiven Connection information |
| `DB_PORT` | Port MySQL servisa na Aivenu |
| `DB_USERNAME` | MySQL korisničko ime |
| `DB_PASSWORD` | MySQL lozinka |
| `DB_TRUSTSTORE_PASSWORD` | Lozinka lokalnog Java truststorea |

Na Windowsu se varijable mogu podesiti kroz **Edit environment variables for your account → User variables**.

Nakon izmjene potrebno je ponovno pokrenuti IntelliJ IDEA.

**Sigurnost:** Stvarne lozinke, connection stringovi s kredencijalima, privatni ključevi i lokalni truststore ne smiju se objavljivati na GitHubu. Environment varijable su razvojno rješenje i nisu namjenski šifrirani sef za lozinke.

### 2.1. TLS certifikat i truststore

Aplikacija koristi TLS režim `VERIFY_IDENTITY`, koji provjerava certifikat i identitet Aiven servera.

1. U Aiven konzoli otvoriti MySQL servis i preuzeti njegov CA certifikat (`ca.pem`).
2. Na Windowsu kreirati lokalni folder `~/.estipendija`.
3. Importovati CA certifikat u Java PKCS12 truststore.

Primjer za PowerShell, ako je `ca.pem` u folderu Downloads:

```powershell
New-Item -ItemType Directory -Force "$HOME\.estipendija" | Out-Null

keytool -importcert -trustcacerts -noprompt -alias aiven-mysql-ca -file "$HOME\Downloads\ca.pem" -keystore "$HOME\.estipendija\aiven-truststore.p12" -storetype PKCS12
```

Prilikom kreiranja truststorea postaviti zasebnu lozinku i sačuvati je lokalno kao `DB_TRUSTSTORE_PASSWORD`.

Svaki član tima priprema vlastiti lokalni truststore. Nije potrebno kopirati tuđi truststore ili dijeliti njegovu lozinku.

### 2.2. Testiranje konekcije

Obični JUnit testovi, bez povezivanja na Aiven:

```powershell
.\mvnw.cmd clean test
```

Ručno pokretanje JDBC integracijskog testa:

```powershell
.\mvnw.cmd "-Dtest=DatabaseConnectionTest" "-Dtest.excluded.groups=" test
```

Integracijski test otvara konekciju s bazom i izvršava read-only `SELECT` upit. Za njegovo pokretanje moraju biti dostupne lokalne environment varijable, truststore i Aiven servis.

Integracijski test je isključen iz običnog Maven testiranja kako GitHub CI ne bi zahtijevao lokalne pristupne podatke članova tima.

### 2.3. Pohrana priloga

Za slanje novih PDF-ova u Cloudflare R2 popunite `r2.endpoint`, `r2.bucket`, `r2.access-key` i `r2.secret-key` u lokalnom `application-local.properties`. Za testiranje koristite isključivo izmišljene dokumente.

Pri spremanju nacrta aplikacija provjerava privremenu kopiju PDF-a, računa SHA-256 i šalje tu kopiju pod ključem `r2/prijava-<id>/<UUID>.pdf`. Izvorna datoteka ostaje netaknuta. Nakon uspješnog slanja u `pdf_datoteke` upisuje ključ objekta (`storage_kljuc`), generisani i izvorni naziv, veličinu, MIME tip `application/pdf`, SHA-256 i korisnika. Baza bilježi vrijeme postavljanja.

**VES-54 – Raspodjela prijava:** administrator u zatvorenom konkursu otvara karticu **Komisija** i bira **Raspodijeli prijave**. Dodjeljuju se samo prijave u statusu PODNESENA bez postojeće dodjele; otkazane dodjele se ne obnavljaju automatski. Aktivna imenovanja i korisnički računi u ulozi KOMISIJA jedini su kandidati. Raspodjela uzima u obzir sve postojeće neotkazane dodjele nepovučenih prijava tog konkursa (uključujući završene), ne mijenja ih i nasumično bira između najmanje opterećenih članova. Prijave i njihovi statusi ostaju nepromijenjeni. Upisi i audit po dodjeli su u jednoj transakciji, uz zaključavanje konkursa, članstva i prijava. Kartica Komisija prikazuje agregirane brojeve zaprimljenih prijava (bez nacrta i povučenih), neotkazanih dodjela i prijava dostupnih za raspodjelu te broj dodjela po članu. Posebno upozorava na neraspodjeljive prijave i dodjele nedostupnim članovima; ne mijenja ih. Dugme je dostupno samo za zatvoren konkurs s aktivnom komisijom i novim prijavama. Rezultat prikazuje nove i ukupne dodjele po članu i ponovo dohvata statistiku; ponavljanje bez novih prijava ne stvara zapise. Integracijske testove pokretati samo na zasebnoj testnoj bazi.

Pregled priloga za administratora i komisiju (VES-138): administrator otvara **Listu prijava**, a član komisije **Dodijeljene prijave**. Komisija vidi samo prijave koje su joj dodijeljene, za koje je aktivno imenovana i čija dodjela nije otkazana. Provjere važe i pri direktnom dohvatu detalja, preuzimanju dokumenta i promjeni stranice. U detaljima prijave odaberite red i kliknite **Pregledaj dokument** ili dvaput kliknite na red. Preglednik provjerava veličinu i SHA-256, evidentira preuzimanje u `audit_log` i prikazuje dokument unutar aplikacije bez privremene PDF kopije. Početno zumiranje je 50%, s korakom od 10% i opcijama prilagođavanja širini ili cijeloj stranici. Demonstracijski zapisi bez fizičkog fajla imaju jasnu poruku. Pregled ne odobrava niti odbija dokument. Trenutna baza i upload prihvataju isključivo PDF (uključujući skenirane slike unutar PDF-a); preglednik može renderovati i PNG/JPEG, ali samostalni slikovni prilozi nisu dostupni dok ih sloj pohrane ne podrži. Stari lokalni dokumenti dostupni su samo na računaru s odgovarajućom kopijom.

Odobravanje i odbijanje dokumenata (VES-51): aktivni, dodijeljeni član komisije tokom provjere prijave može odabrati najnoviju verziju dokumenta na čekanju i kliknuti **Odobri dokument** ili **Odbij dokument**. Pri odbijanju je razlog obavezan, pri odobravanju napomena je opcionalna (do 2000 znakova). Odluka se ne može mijenjati nakon spremanja. Postojeći MySQL triggeri evidentiraju vrijeme, korisnika i audit zapis. Administrator zadržava pregled odluke i napomene bez prava odlučivanja. Status cijele prijave se ne mijenja ovom radnjom.

Pri otvaranju nacrta i nakon spremanja aplikacija provjerava veličinu i SHA-256 zadnje verzije svakog priloga. Ranije lokalne priloge `<UUID>.pdf` i `prijava-<id>/<UUID>.pdf` i dalje čita iz `~/.estipendija/documents` ili direktorija zadanog postavkom `app.documents.dir`.

Pri uklanjanju priloga aplikacija zadržava PDF ako ga još koristi drugi dokument, žalba, ugovor ili evidencija backupa. Nakon potvrde transakcije ponovo provjerava ključ u bazi i briše iz R2 samo objekte bez referenci. Zamjena PDF-a zadržava ranije verzije.

Ako upis u bazu ne uspije i baza potvrdi poništavanje transakcije, ista provjera vrijedi samo za nove objekte poslane tokom tog spremanja. Ako ishod transakcije nije poznat, provjera referenci ne uspije ili se zahtjev za brisanje ne može evidentirati, objekti ostaju u R2. Zahtjev i ishod brisanja bilježe se u `audit_log` za entitet `r2_objekti`. Ako brisanje nije potvrđeno, provjerite ključ iz upozorenja i audit zapisa prije ponovnog pokušaja.

### 3. Pokretanje

```
.\mvnw.cmd javafx:run
```

### 4. Testovi i build

Testovi koriste JUnit 5 i Maven Surefire. Potreban je JDK 27.
Početna tri testa provjeravaju dostupnost i JavaFX tip klase `org.example.Main`,
JDK 27 runtime i potpis `main` metode, bez pokretanja JavaFX prozora.

Na Windowsu:

```powershell
.\mvnw.cmd test
.\mvnw.cmd -B clean verify
```

Na Linuxu/macOS-u:

```bash
chmod +x mvnw
./mvnw test
./mvnw -B clean verify
```

Surefire izvještaji nalaze se u `target/surefire-reports/`. CI izvršava iste
testove u zasebnom koraku `Run JUnit tests`; neuspješan test zaustavlja build. Build također
pada ako Surefire ne pronađe nijedan test.

Validacija PDF-a dio je redovnih testova. Zasebno se pokreće naredbom `.\mvnw.cmd "-Dtest=PdfValidationTest" test`.

#### Pokrivenost koda i integracijski testovi (VES-126)

JaCoCo automatski mjeri pokrivenost pri pokretanju `test` i `verify`. Svako pokretanje zamjenjuje prethodne podatke iste grupe. Naredba `clean` briše oba izvještaja.

| Grupa | Maven (Windows) | JaCoCo izvještaj | GitHub Actions artefakt |
| --- | --- | --- | --- |
| Redovni JUnit testovi | `.\mvnw.cmd test` | `target/site/jacoco/index.html` | `jacoco` |
| MySQL integracijski testovi | `.\mvnw.cmd -Pintegration test` | `target/site/jacoco-integration/index.html` | `jacoco-integration` |

Na Linuxu i macOS-u koristite `./mvnw` umjesto `.\mvnw.cmd`. Za pregled na GitHubu preuzmite odgovarajući ZIP iz **Actions → CI → Artifacts**, raspakujte ga i otvorite `index.html`. Odaberite paket pa klasu. Kolona **Missed** uz **Methods** pokazuje broj nepokrivenih metoda. Klik na metodu vodi na izvorni kod. Crveni romb označava da nijedna grana nije izvršena, a žuti da je izvršen samo dio grana. Uz HTML se generišu `jacoco.xml` i `jacoco.csv`.

Profil `integration` pokreće samo testove za DAO, nacrte, uvoz, podnošenje, jedinstvenost prijave i verzije priloga na lokalnom MySQL-u. Za svako pokretanje pripremite **svježu, zasebnu** bazu `estipendija_ves43_test` na `127.0.0.1` s korisnikom `ves43_tester` i demo podacima prema uputama za VES-46 ispod. Postavite `VES43_TEST_PORT` i `VES43_TEST_PASSWORD`. Testovi mijenjaju podatke. Rezultati su u `target/integration-reports/`. Provjere koje zahtijevaju Aiven, R2, JavaFX integracijsko okruženje ili drugačije podatke pokreću se zasebno.

Ako test padne nakon pokretanja agenta, iz sačuvanih podataka možete generisati izvještaj bez ponavljanja testova naredbom `.\mvnw.cmd jacoco:report` ili `.\mvnw.cmd -Pintegration jacoco:report`.

**Uvoz prijava iz CSV-a i Excela (VES-47)**

1. Kao administrator otvorite **Lista prijava → Uvezi prijave**. Odaberite otvoreni konkurs i aktivnu kategoriju za cijelu datoteku.
2. Spremite [Excel predložak](src/main/resources/templates/prijave.xlsx) ili [CSV predložak](src/main/resources/templates/prijave.csv). Oba sadrže ista tri izmišljena kandidata. Za vlastitu probu zamijenite primjere i zadržite zaglavlja i redoslijed kolona.
3. Kliknite **Odaberi datoteku** i pregledajte kandidate, prosjeke i oznake novih i postojećih računa. Tek nakon potvrde **Uvezi nacrte** aplikacija sprema prijave i prikazuje ih u listi.
4. Za pristup novom studentskom računu otvorite **Korisnici → Resetiraj lozinku** i postavite pojedinačnu lozinku. Lozinke se ne unose u tabelu. Student dopunjava kućnu listu, prilaže obavezne dokumente i podnosi prijavu. Broj protokola dobija tek pri podnošenju.

Koristite jednu radnu stranicu u formatu XLSX ili XLS, ili CSV u UTF-8 kodiranju s razdjelnikom `;` ili `,`. Datoteka može imati do 5 MB i 500 prijava. Unesite vrijednosti bez formula. JMBG i telefon u Excelu čuvajte kao tekst zbog početnih nula. Datum rođenja može biti Excel datum, `dd.MM.gggg.` ili `gggg-MM-dd`. Za prosjek koristite decimalni zarez ili tačku.

Za poznati JMBG moraju se podudarati ime, prezime, datum rođenja, korisničko ime i e-mail aktivnog studenta. Aplikacija zadržava postojeći profil i njegove kontakte, a podatke o studiju iz tabele sprema u novi nacrt. Duplikat na istom konkursu ili neispravan red zaustavlja cijeli uvoz. Ispravite označeni red pa ponovo odaberite datoteku.

Testovi čitanja predložaka dio su redovnog builda. Za provjeru upisa koristite samo zasebnu lokalnu bazu sa svježim demo podacima i postavkama opisanim ispod za VES-46. Test sprema probne prijave.

```powershell
.\mvnw.cmd "-Dtest=ApplicationImportIntegrationTest" "-Dtest.excluded.groups=" test
```

**Jedna prijava po JMBG-u i konkursu (VES-46)**

Student može nastaviti uređivati svoj nacrt i promijeniti kategoriju. Nakon podnošenja ne može kreirati drugu prijavu na isti konkurs, čak ni u drugoj kategoriji. Na drugi konkurs može se prijaviti s istim JMBG-om.

Servis provjerava JMBG iz profila prijavljenog studenta. U bazi `uq_studenti_jmbg` veže JMBG za jedan profil, a `uq_prijava_student_konkurs` dozvoljava samo jedan red u tabeli `prijave` za taj profil i konkurs. Oba ograničenja već postoje u `db/schema.sql`.

Za provjeru istovremenog spremanja i podnošenja koristite zasebnu lokalnu MySQL bazu `estipendija_ves43_test` sa svježim demo podacima. Prije učitavanja kopija skripti `schema.sql`, `triggers.sql` i `seed.sql` usmjerite `CREATE DATABASE` i `USE` na tu bazu. Podesite `VES43_TEST_PORT` i `VES43_TEST_PASSWORD` za korisnika `ves43_tester`. Test sprema prijave demo studenata u testnu bazu.

```powershell
.\mvnw.cmd "-Dtest=ApplicationUniquenessIntegrationTest" "-Dtest.excluded.groups=" test
```

JavaFX testovi liste konkursa i kategorija (VES-35 i VES-37) koriste probne podatke i ne pristupaju bazi. Pokreću se naredbom `.\mvnw.cmd "-Dtest=CompetitionsScreenIntegrationTest" "-Dtest.excluded.groups=" test`. Provjere kvota i transakcija (`KonkursCategoryTest`) koriste privremenu H2 bazu u memoriji i dio su redovnih testova.

Za integracioni test uploada zamijenite `naziv-testnog-bucketa` nazivom zasebnog R2 bucketa.
U lokalnom `application-local.properties` podesite `r2.endpoint`, `r2.access-key` i `r2.secret-key`
s pravima za upis, čitanje i brisanje objekata u tom bucketu.

```powershell
.\mvnw.cmd "-Dtest=Ves143R2UploadIntegrationTest" "-Dtest.excluded.groups=" "-Dves143.test.bucket=naziv-testnog-bucketa" test
```

Test šalje generisani PDF pod nasumičnim ključem, provjerava preuzeti sadržaj, MIME tip, veličinu i SHA-256
te na kraju briše svoj probni objekt. Bez `ves143.test.bucket` test se preskače i ne koristi `r2.bucket` aplikacije.

Za zasebnu provjeru priloga na podešenoj Aiven bazi pokrenite sljedeću naredbu. Test kreira izmišljene podatke unutar jedne transakcije, izvršava `ROLLBACK` i provjerava da testni zapisi više ne postoje. MySQL može potrošiti automatski dodijeljene ID-eve i pri poništenju transakcije.

```powershell
.\mvnw.cmd "-Dtest=Ves44DatabaseIntegrationTest" "-Dtest.excluded.groups=" "-Dves44.test.database=aiven" test
```

Za lokalnu provjeru koristite `-Dves44.test.database=local` uz istu zasebnu bazu `estipendija_ves43_test`, korisnika `ves43_tester` i varijable `VES43_TEST_PORT` i `VES43_TEST_PASSWORD` kao u `ApplicationDraftIntegrationTest`.

JavaFX test priloga koristi simulirani izbor datoteka i radi bez povezivanja na bazu.

```powershell
.\mvnw.cmd "-Dtest=DraftAttachmentsIntegrationTest" "-Dtest.excluded.groups=" "-Dves44.test.ui=true" test
```

---

## 11. CI/CD (GitHub Actions)

- **CI:** svaki push na `main`, `feature/**`, `docs/**` i `fix/**` grane te otvaranje, ažuriranje ili ponovno otvaranje pull requesta prema `main` pokreće workflow.
- **Kompajliranje:** korak `Compile application and tests` izvršava `./mvnw -B test-compile`.
- **Testovi:** korak `Run JUnit tests` izvršava `./mvnw -B test`. Ako kompajliranje padne, testovi se preskaču; greška kompajliranja ili pad testa označava CI kao neuspješan.
- **JUnit izvještaj:** `Publish JUnit test report` se izvršava uz `if: always()`, čak i nakon greške. Iz `target/surefire-reports/*.xml` prikazuje broj uspješnih, neuspješnih i preskočenih testova te pojedinačne rezultate u Actions sažetku i PR provjeri `JUnit test results`. Nedostatak XML izvještaja također označava korak neuspješnim, a ne kao prolazak testova.
- **Integracijski testovi** se izvršavaju u zasebnom poslu `MySQL integration tests`. GitHub Actions pokreće privremeni MySQL 8.0, učitava shemu, trigere i demo podatke iz `db/` te izvršava `./mvnw -B -Pintegration test`. Posao ne zahtijeva pristupne podatke za vanjske servise.
- **JaCoCo** u sažetku svakog posla prikazuje pokrivene i nepokrivene linije, metode i grane. Detaljni izvještaji se objavljuju i nakon pada testa ako je agent zapisao podatke. Pad testa i dalje označava posao neuspješnim. Release workflow objavljuje izvještaj redovnih testova kao Actions artefakt.
- **Pakovanje** u poslu `Build and verify` izvršava `./mvnw -B package -DskipTests -Djacoco.skip=true` bez ponavljanja testova i analize. Nastaje `target/VitezeStipendija-*.jar` s manifestom `Main-Class: org.example.Main`.
- **Okruženje:** `ubuntu-26.04`, Temurin JDK 27 i keširanje Maven zavisnosti u oba workflowa.
- **Status:** badge na vrhu README-a prikazuje stanje zadnjeg builda
- **CD:** korak `Upload application JAR` koristi `actions/upload-artifact@v4` i `if: success()` za objavu `target/VitezeStipendija-*.jar` pod nazivom `VitezeStipendija-jar`. Ako kompajliranje, testovi ili drugi prethodni koraci padnu, upload se preskače. Ako JAR nedostaje, upload korak prijavljuje grešku.
- **Release:** push Git taga `v*` pokreće `.github/workflows/release.yml`. Na Temurin JDK-u 27 izvršava se `./mvnw -B clean verify`, zatim se objavljuje GitHub Release s automatskim bilješkama i JAR prilogom. Pad builda ili testova sprečava objavu; nedostatak JAR-a također prijavljuje grešku.

Workflow datoteka: `.github/workflows/ci.yml`

Na GitHubu otvori **Actions → CI → odabrano izvršavanje → Build and verify**
za status svakog koraka, a sažetak izvršavanja za JUnit izvještaj.
U Pull Requestu otvori **Checks → JUnit test results** za detalje testova.
Za spajanje u `main` potrebno je da CI prođe i kolega odobri review.

Za preuzimanje paketa otvori **Actions → CI → uspješno izvršavanje → Artifacts**
i klikni **VitezeStipendija-jar**. Preuzeti ZIP sadrži JAR aplikacije.
JAR ne uključuje JavaFX zavisnosti ni JDK; manifest određuje glavnu klasu,
ali za pokretanje je i dalje potrebno odgovarajuće Java/JavaFX okruženje.
Za lokalno pokretanje iz projekta koristi `./mvnw javafx:run`
(na Windowsu `.\mvnw.cmd javafx:run`).

Objava posebne JUnit provjere koristi `checks: write` dozvolu standardnog
`GITHUB_TOKEN` tokena; nije potreban lični token. Ovaj način objave namijenjen
je timskim granama u istom repozitoriju. Za PR iz forka i Dependabot izvršavanja
preskače se samo objava posebne provjere zbog read-only tokena; Actions sažetak
i status CI posla ostaju dostupni.

### Objavljivanje verzije

Verzije označavamo tagovima `vMAJOR.MINOR.PATCH`: `v0.1.0` je prvi MVP,
a `v1.0.0` je rezervisan za finalnu predaju. Prije označavanja verzije,
promjene moraju biti spojene u `main` putem PR-a, uz review kolege i uspješan CI.

Nakon spajanja release workflowa i uz čisto radno stablo:

```powershell
git switch main
git pull --ff-only origin main
git status
git tag -a v0.1.0 -m "v0.1.0: prvi MVP"
git push origin v0.1.0
```

Tag kreiraj samo ako je prethodno preuzimanje izmjena uspjelo i lokalni `main`
odgovara pregledanoj verziji. Postojeće objavljene tagove ne pomjeramo;
za naredne verzije koristimo novi broj verzije.

Provjeri **Actions → Release**, zatim **Releases → v0.1.0 → Assets**.
Očekivani prilog je `VitezeStipendija-1.0-SNAPSHOT.jar`. Git tag određuje
verziju objave; Maven verzija i naziv JAR-a ostaju `1.0-SNAPSHOT` prema
zahtjevu projekta. Release nije draft niti prerelease. Za objavu se koristi
standardni `GITHUB_TOKEN` uz `contents: write`, bez dodatnog ličnog tokena.

---

## 12. Metodologija razvoja: Kanban

**Zašto Kanban:** tim od 4 člana radi uz fakultetske obaveze, zahtjevi se pojašnjavaju s općinom tokom rada, a obim posla po sedmici varira. Kontinuirani tok zadataka bez fiksnih sprintova nam omogućava da prioritete mijenjamo kad se pojave nove informacije.

**Kako ga primjenjujemo:**

* Kanban tabla u YouTracku s kolonama po fazi zadatka (U pripremi, In progress, Done)
* Svaki zadatak ima nosioca, prioritet (Critical, Major, Normal, Minor) i oznaku VES-n
* Zadaci se uzimaju s vrha liste prema prioritetu, a novi zadaci se dodaju u backlog tokom rada
* Rad ide preko feature grana i pull requesta; spajanje na `main` tek kad je CI zelen
* Verzije se objavljuju kao release-ovi (v0.1.0 do v1.0.0) prema planu milestone-a
* Praćenje: izvještaji Cumulative flow i Zadaci po članovima u YouTracku

**Definition of Done:** kod je prošao pull request, testovi prolaze, CI je zelen, a zadatak je zatvoren u YouTracku.

Dokaz primjene: YouTrack tabla projekta VES, izvještaji (Cumulative flow, zadaci po članovima) i historija release-ova na GitHubu.

---

## 13. Rad s Gitom

- **Grane:** `main` (stabilno), `feature/<opis>` (rad)
- **Pull request** je obavezan za spajanje u `main`, uz barem jedan review
- **Commit poruke** počinju ID-om zadatka iz YouTracka, npr. `VES-42: dodan login ekran`
- **Verzije** se označavaju tagovima (Semantic Versioning)

---

## 14. Sigurnost i zaštita podataka

Aplikacija obrađuje lične podatke (uključujući podatke o domaćinstvu i primanjima), pa se vodi računa o **Zakonu o zaštiti ličnih podataka BiH** (Sl. glasnik BiH 12/25):

- Lozinke se čuvaju isključivo kao BCrypt hash
- Pristup funkcijama ovisi o ulozi korisnika
- Prikupljaju se samo podaci nužni za provođenje konkursa
- Sve bitne izmjene se bilježe u audit log
- Razvoj i testiranje koriste **isključivo izmišljene podatke**
- Konfiguracija i lozinke nikad ne ulaze u repozitorij
- Rokove čuvanja i brisanja podataka određuje općina kao kontrolor

### 14.1. Sigurnost studentskih podataka

Veza između studenta i njegovog zapisa kandidata (`candidates.user_id`) omogućava da se utvrdi vlasnik prijave, ali sama po sebi **ne sprečava neovlašteno čitanje**. Zato:

- servisni sloj provjerava vlasništvo pri svakom čitanju i izmjeni prijave: student pristupa isključivo svojoj prijavi, član komisije samo dodijeljenim prijavama, a administrator svim prijavama
- svaka metoda koja čita ili mijenja prijavu poziva provjeru prava (`Authorization` i provjera pristupa prijavi), a provjere su pokrivene JUnit testovima
- studentima se **ne daju direktni MySQL pristupni podaci**. Studentski pristup se u fazi 2 ostvaruje isključivo kroz backend API, koji provjerava identitet i vlasništvo, a baza se ne izlaže studentskim računarima
- do tada se desktop aplikacija s direktnom vezom na bazu koristi samo za razvoj i demonstraciju s izmišljenim podacima

### Dokumenti u PDF formatu s ličnim podacima

Studenti dokumente šalju kao PDF datoteke, a one sadrže lične podatke (ime i prezime, adresa, podaci iz lične karte, podaci o članovima domaćinstva i primanjima). Zbog toga:

prihvataju se samo PDF datoteke, uz provjeru stvarnog sadržaja (ne samo ekstenzije), ograničenje veličine i sigurno ime datoteke
dokument je vidljiv samo vlasniku prijave, dodijeljenom članu komisije i administratoru, uz provjeru vlasništva na backendu
datoteke se čuvaju izvan javno dostupnog foldera, po mogućnosti šifrirane, a u bazi su samo putanja, hash i metapodaci
veza za prijenos je šifrirana (HTTPS/TLS), a preuzimanje dokumenta se bilježi u audit log
dokumenti se čuvaju samo koliko odredi općina kao kontrolor, nakon čega se brišu
u razvoju i testiranju koriste se isključivo izmišljeni dokumenti.

### 14.3. Dosljednost bodovanja

Sistem mora osigurati da je bodovanje ispravno i ponovljivo:

kriterij bodovanja mora pripadati odgovarajućem konkursu i kategoriji prijave
bodovi po kriteriju ne smiju prelaziti dozvoljeni maksimum
ručne korekcije moraju imati obrazloženje i evidentirani identitet osobe koja ih je izvršila

Ove provjere se rade u servisnom sloju, a dodatno ih čuvaju CHECK ograničenja i triggeri u bazi (triggers.sql), tako da ih ne može zaobići ni neispravan klijent.

---

## 15. Plan razvoja

### Faza 1: desktop aplikacija (predaja na fakultetu)
- [ ] Analiza zahtjeva i dizajn (use case, ER, UML)
- [ ] Baza i DAO sloj
- [ ] Autentifikacija i uloge
- [ ] Konkursi, kriteriji, dokumenti
- [ ] Prijave studenata, raspodjela komisiji i provjera prijava
- [ ] Bodovanje, rang-liste
- [ ] PDF izvještaji i ugovori
- [ ] Analitika, backup, teme
- [ ] Testiranje i CI/CD
- [ ] Dokumentacija i prezentacija

### Faza 2: proširenje (nakon predaje, uz dogovor s općinom)
- [ ] Backend REST API ispred baze (studenti nikad ne dobijaju direktan pristup bazi)
- [ ] Web aplikacija za studente: online prijava, slanje dokumenata, praćenje statusa
- [ ] Email obavijesti
- [ ] Javna stranica s rang-listama

### Planirane izmjene baze i sigurnosti

| Prioritet | Izmjena | Zašto |
|---|---|---|
| Visok | Povezati `users` i `candidates` (`candidates.user_id`) | Da student može pristupati isključivo svojoj prijavi |
| Visok | Dodati socijalne podatke prijave | Nedostaju članovi domaćinstva i primanja |
| Visok | Dodati vrijeme završetka konkursa | Trenutno postoji datum, ali ne i satnica poput 14:00 |
| Srednji | Dodati `broj_protokola` | Automatska evidencija zaprimljene prijave |
| Srednji | Dodati evidenciju verzija rang-lista | Čuvanje preliminarnih i konačnih rezultata |
| Srednji | Provjeriti indekse i validacije | Brže pretrage i manje nekonzistentnih podataka |

Uz izmjene šeme važe i dvije stvari opisane u poglavlju 14: provjera vlasništva nad prijavom u servisu i studentski pristup preko backend API-ja, te dosljednost bodovanja (kriterij pripada konkursu i kategoriji, bodovi unutar maksimuma, obrazloženje za ručne korekcije).

---

## 16. Dokumentacija

U folderu `docs/`:
- Opis aplikacije (cilj, partner, funkcionalnosti, uloge)
- ER dijagram i use case dijagram
- UML dijagram klasa
- [Testni plan i testni slučajevi (PDF)](docs/VES-74-Testni-plan-i-testni-slucajevi.pdf)
- Obrazloženje i opis primjene Scruma
- [Opis implementiranog CI/CD procesa (PDF)](docs/Opis-implementiranog-CI-CD-procesa.pdf)
- YouTrack export (zadaci, statusi, datumi)
- Korisničko i tehničko uputstvo

---

## 17. Tim

- **Kemal Beganović:** *vođa tima*
- **Emir Đelilbašić:** *član*
- **Ramo Kozlić:** *član*
- **Mugdin Krnjić:** *član*

Politehnički fakultet Univerziteta u Zenici, Softversko inženjerstvo, akademska 2026/2027.

---

## 18. Status

U razvoju. Zadnje ažuriranje: 21.11.2026.

## 19. Licenca i vlasništvo

Prava na izvorni kod i uslovi korištenja bit će definisani ugovorom s Općinom Vitez i pravilima studenata.

### Automatska odjava

Korisnički unos u glavnom prozoru, JavaFX formularima, dijalozima i PDF pregledniku osvježava sesiju. Automatska registracija dodatnog prozora ne osvježava sesiju. Zadani rok neaktivnosti je 15 minuta. Za lokalnu provjeru postavite `app.session-timeout-minutes=1` u ignorisanom `application-local.properties`, ponovo pokrenite aplikaciju, koristite formular duže od jedne minute i zatim ostavite aplikaciju bez unosa jednu minutu. Nakon provjere vratite 15 minuta i ponovo pokrenite aplikaciju. Nativni sistemski dijalozi za izbor datoteke nisu JavaFX scene.

JavaFX integracijski test prati unos u zasebnom dijalogu, ponovno otvaranje dijaloga i zamjenu scene; ne zahtijeva bazu:

```powershell
.\mvnw.cmd "-Dtest=SceneActivityTrackerIntegrationTest" "-Dtest.excluded.groups=" "-Destipendija.test.session.ui=true" test
```

### VES-52 – Zahtjev za dopunu dokumentacije

- Imenovani član komisije s aktivnom dodjelom može zatražiti dopunu najnovije verzije stvarnog dokumenta u statusu `NA_CEKANJU`, uz obavezan razlog (do 2000 znakova), samo u dozvoljenom statusu prijave i dok nije istekao definisani rok dopune. Administrator ima pregled, ne i ovu odluku.
- Postojeći MySQL trigger postavlja dokument i prijavu u `DOPUNA_TRAZENA`, evidentira pregled i čuva napomenu. Servis provjerava ishod unutar transakcije; dodatno bilježi stvarnog aktera promjene statusa prijave.
- Student na ekranu **Prijava na konkurs → Zahtjevi za dopunu** vidi samo svoje neriješene zahtjeve, razlog, protokol i rok, i kada je konkurs zatvoren. Može dostaviti zamjenski PDF za konkretan zahtjev do roka. Koriste se postojeća validacija PDF-a, provjera veličine, SHA-256, spremište i čišćenje nakon rollbacka.
- Svaka zamjena dobija novu verziju u statusu `NA_CEKANJU` (historija ostaje nepromijenjena). Kada nema više neriješenih zahtjeva za tu prijavu, status prelazi u `U_PROVJERI`; protokol i datum zaprimanja se ne mijenjaju. Dodjela ostaje istom članu komisije.
- Prilozi iz pomoćnih tabela nacrta (negativni sintetički ID-evi u pregledu) nemaju polja za službeni pregled i nisu obuhvaćeni ovim zadatkom. Nema promjena šeme baze ni triggera; koristi se postojeća ažurirana šema. Obavještenje je u aplikaciji, ne putem emaila.
