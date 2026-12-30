CREATE TABLE uloge (id INT PRIMARY KEY, sifra VARCHAR);
CREATE TABLE korisnici (
    id BIGINT PRIMARY KEY, uloga_id INT, ime VARCHAR, prezime VARCHAR, korisnicko_ime VARCHAR,
    email VARCHAR, aktivan BOOLEAN, lozinka_hash VARCHAR DEFAULT 'hash'
);
CREATE TABLE studenti (
    id BIGINT PRIMARY KEY, korisnik_id BIGINT, ime_roditelja VARCHAR, jmbg VARCHAR, datum_rodjenja DATE,
    adresa VARCHAR, mjesto VARCHAR, opcina VARCHAR, telefon VARCHAR, naziv_fakulteta VARCHAR,
    naziv_univerziteta VARCHAR, smjer VARCHAR, ciklus_studija VARCHAR, godina_studija INT,
    broj_indeksa VARCHAR, prosjek_ocjena DECIMAL(4,2), broj_racuna VARCHAR, vrsta_racuna VARCHAR,
    naziv_banke VARCHAR, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE konkursi (
    id BIGINT PRIMARY KEY, naziv VARCHAR, akademska_godina VARCHAR, opis VARCHAR,
    ukupan_budzet DECIMAL(14,2), broj_stipendija INT, datum_od TIMESTAMP, datum_do TIMESTAMP,
    rok_dopune TIMESTAMP, rok_zalbi TIMESTAMP, status VARCHAR, kreirao_korisnik_id BIGINT,
    izmijenio_korisnik_id BIGINT, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP
);
CREATE TABLE kategorije_stipendija (
    id BIGINT PRIMARY KEY, konkurs_id BIGINT REFERENCES konkursi(id), naziv VARCHAR, opis VARCHAR,
    kvota_stipendija INT, min_prosjek DECIMAL(4,2), aktivna BOOLEAN
);
CREATE TABLE prijave (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, student_id BIGINT REFERENCES studenti(id),
    konkurs_id BIGINT REFERENCES konkursi(id), kategorija_id BIGINT REFERENCES kategorije_stipendija(id),
    fakultet_snapshot VARCHAR, univerzitet_snapshot VARCHAR, smjer_snapshot VARCHAR, ciklus_studija_snapshot VARCHAR,
    godina_studija_snapshot INT, prosjek_ocjena_snapshot DECIMAL(4,2), broj_protokola VARCHAR,
    vrijeme_zaprimanja TIMESTAMP, status VARCHAR DEFAULT 'DRAFT', napomena VARCHAR,
    kreiran_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, azuriran_at TIMESTAMP(6) DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (student_id, konkurs_id)
);
CREATE TABLE clanovi_domacinstva (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, prijava_id BIGINT REFERENCES prijave(id), ime_prezime VARCHAR,
    srodstvo VARCHAR, godina_rodjenja INT, status_clana VARCHAR, je_podnosilac BOOLEAN
);
CREATE TABLE primanja_clanova (id BIGINT PRIMARY KEY, clan_domacinstva_id BIGINT);
CREATE TABLE tipovi_dokumenata (id INT PRIMARY KEY, sifra VARCHAR, naziv VARCHAR);
CREATE TABLE zahtjevi_dokumenata (
    id BIGINT PRIMARY KEY, konkurs_id BIGINT, kategorija_id BIGINT, tip_dokumenta_id INT, obavezan BOOLEAN,
    godina_od INT, godina_do INT, ciklus_studija VARCHAR, maksimalno_bajta BIGINT, odnosi_se_na VARCHAR,
    napomena VARCHAR, aktivan BOOLEAN
);
CREATE TABLE dodatni_zahtjevi_nacrta (id BIGINT, konkurs_id BIGINT, tip_dokumenta_id INT, obavezan BOOLEAN, napomena VARCHAR);
CREATE TABLE pdf_datoteke (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, originalni_naziv VARCHAR, sigurni_naziv VARCHAR,
    storage_kljuc VARCHAR UNIQUE, velicina_bajta BIGINT, mime_tip VARCHAR, sha256_hash VARCHAR,
    postavio_korisnik_id BIGINT
);
CREATE TABLE dokumenti_prijave (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, prijava_id BIGINT REFERENCES prijave(id), zahtjev_dokumenta_id BIGINT,
    pdf_datoteka_id BIGINT REFERENCES pdf_datoteke(id), clan_domacinstva_id BIGINT,
    subjekt_kljuc BIGINT GENERATED ALWAYS AS (COALESCE(clan_domacinstva_id, 0)),
    redni_broj INT, verzija INT, status VARCHAR DEFAULT 'NA_CEKANJU', kreiran_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE zalbe (prilog_pdf_id BIGINT);
CREATE TABLE ugovori (pdf_datoteka_id BIGINT);
CREATE TABLE backup_evidencija (storage_kljuc VARCHAR);
CREATE TABLE audit_log (korisnik_id BIGINT, akcija VARCHAR, entitet VARCHAR, entitet_id BIGINT, opis VARCHAR);

INSERT INTO uloge VALUES (1, 'STUDENT');
INSERT INTO korisnici (id, uloga_id, ime, prezime, korisnicko_ime, aktivan) VALUES (1, 1, 'Ena', 'Primjer', 'ena', TRUE);
INSERT INTO studenti (id, korisnik_id, jmbg, datum_rodjenja, ime_roditelja, adresa, mjesto, opcina, telefon)
    VALUES (2, 1, '0403004001017', '2004-03-04', 'Aida', 'Ulica 1', 'Vitez', 'Vitez', '061 123 456');
INSERT INTO konkursi (id, naziv, datum_od, datum_do, status) VALUES
    (3, 'Stipendije', CURRENT_DATE - 2, CURRENT_DATE + 2, 'OTVOREN'),
    (4, 'Drugi konkurs', CURRENT_DATE - 2, CURRENT_DATE + 2, 'OTVOREN');
INSERT INTO kategorije_stipendija (id, konkurs_id, naziv, min_prosjek, aktivna) VALUES
    (10, 3, 'Uspjeh', 8.50, TRUE), (11, 3, 'Sport', NULL, TRUE),
    (12, 3, 'Neaktivna', NULL, FALSE), (13, 4, 'Drugi konkurs', NULL, TRUE);
INSERT INTO tipovi_dokumenata VALUES (1, 'OCJENE', 'Ocjene'), (2, 'SPORT', 'Sportski rezultati');
INSERT INTO zahtjevi_dokumenata (id, konkurs_id, kategorija_id, tip_dokumenta_id, obavezan, odnosi_se_na, aktivan)
    VALUES (20, 3, 10, 1, TRUE, 'STUDENT', TRUE), (21, 3, 11, 2, TRUE, 'STUDENT', TRUE);
