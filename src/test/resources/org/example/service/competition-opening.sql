CREATE TABLE uloge (id INT PRIMARY KEY, sifra VARCHAR);
CREATE TABLE korisnici (
    id BIGINT PRIMARY KEY, uloga_id INT, ime VARCHAR, prezime VARCHAR, korisnicko_ime VARCHAR,
    email VARCHAR, aktivan BOOLEAN, lozinka_hash VARCHAR DEFAULT 'hash'
);
CREATE TABLE konkursi (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, naziv VARCHAR, akademska_godina VARCHAR, opis VARCHAR,
    ukupan_budzet DECIMAL(14,2), broj_stipendija INT, datum_od TIMESTAMP, datum_do TIMESTAMP,
    rok_dopune TIMESTAMP, rok_zalbi TIMESTAMP, status VARCHAR, kreirao_korisnik_id BIGINT,
    izmijenio_korisnik_id BIGINT, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP
);
CREATE TABLE kategorije_stipendija (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, konkurs_id BIGINT, naziv VARCHAR, opis VARCHAR,
    kvota_stipendija INT, min_prosjek DECIMAL(4,2), aktivna BOOLEAN
);
CREATE TABLE izvori_bodovanja (sifra VARCHAR, naziv VARCHAR, tip_vrijednosti VARCHAR, nacin_dobavljanja VARCHAR);
CREATE TABLE kriteriji_bodovanja (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, konkurs_id BIGINT, kategorija_id BIGINT, naziv VARCHAR, opis VARCHAR,
    tip_kriterija VARCHAR, izvor_sifra VARCHAR, koeficijent DECIMAL(12,4), fiksni_bodovi DECIMAL(8,2),
    max_bodova DECIMAL(8,2), aktivan BOOLEAN, kreiran_at TIMESTAMP, azuriran_at TIMESTAMP
);
CREATE TABLE skale_kriterija (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, kriterij_id BIGINT, od_vrijednost DECIMAL(14,4),
    do_vrijednost DECIMAL(14,4), bodovi DECIMAL(8,2)
);
CREATE TABLE zahtjevi_dokumenata (
    id BIGINT AUTO_INCREMENT PRIMARY KEY, konkurs_id BIGINT, kategorija_id BIGINT, tip_dokumenta_id INT,
    obavezan BOOLEAN, godina_od INT, godina_do INT, ciklus_studija VARCHAR, maksimalno_bajta BIGINT,
    odnosi_se_na VARCHAR, napomena VARCHAR, aktivan BOOLEAN
);
CREATE TABLE clanovi_komisije_konkursa (
    konkurs_id BIGINT, korisnik_id BIGINT, aktivan BOOLEAN, imenovan_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (konkurs_id, korisnik_id)
);
CREATE TABLE audit_log (korisnik_id BIGINT, akcija VARCHAR, entitet VARCHAR, entitet_id BIGINT, opis VARCHAR);

INSERT INTO izvori_bodovanja VALUES ('PROSJEK_OCJENA', 'Prosjek', 'BROJ', 'SISTEM');
INSERT INTO uloge VALUES (1, 'ADMIN'), (2, 'KOMISIJA'), (3, 'STUDENT');
INSERT INTO korisnici (id, uloga_id, ime, prezime, korisnicko_ime, aktivan) VALUES
    (1, 1, 'Test', 'Administrator', 'admin', TRUE),
    (2, 2, 'Ana', 'Anić', 'ana', TRUE),
    (3, 2, 'Dino', 'Delić', 'dino', TRUE),
    (4, 2, 'Iva', 'Ivić', 'iva', FALSE),
    (5, 3, 'Ema', 'Test', 'ema', TRUE);
