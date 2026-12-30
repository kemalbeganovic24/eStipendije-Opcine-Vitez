CREATE TABLE konkursi (id BIGINT PRIMARY KEY, naziv VARCHAR NOT NULL);
CREATE TABLE kategorije_stipendija (
    id BIGINT PRIMARY KEY, konkurs_id BIGINT REFERENCES konkursi(id), naziv VARCHAR NOT NULL,
    UNIQUE (id, konkurs_id)
);
CREATE TABLE pravila_izjednacenja (
    konkurs_id BIGINT NOT NULL REFERENCES konkursi(id), kategorija_id BIGINT,
    prioritet INT NOT NULL, pravilo VARCHAR NOT NULL,
    FOREIGN KEY (kategorija_id, konkurs_id) REFERENCES kategorije_stipendija(id, konkurs_id)
);

INSERT INTO konkursi VALUES (1, 'Općinske stipendije'), (3, 'Bez pravila'), (2, 'Drugi konkurs');
INSERT INTO kategorije_stipendija VALUES
    (10, 1, 'Uspjeh'), (11, 1, 'Sport'), (12, 1, 'Deficitarna zanimanja'),
    (20, 2, 'Uspjeh'), (21, 2, 'Sport'), (30, 3, 'Uspjeh');

-- Redoslijed upisa se razlikuje od redoslijeda kategorija i prioriteta.
INSERT INTO pravila_izjednacenja VALUES
    (1, 10, 10, 'VISI_PROSJEK'),
    (2, 20, 1, 'VISA_GODINA_STUDIJA'),
    (1, NULL, 3, 'RANIJE_VRIJEME_PRIJAVE'),
    (1, 11, 2, 'NIZI_PRIHOD_PO_CLANU'),
    (1, 10, 2, 'RANIJE_VRIJEME_PRIJAVE'),
    (1, NULL, 1, 'NIZI_PRIHOD_PO_CLANU'),
    (1, 11, 1, 'VISA_GODINA_STUDIJA');
