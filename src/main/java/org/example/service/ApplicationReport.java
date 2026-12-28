package org.example.service;

import org.example.dao.CategoryDao;
import org.example.dao.DocumentDao;
import org.example.dao.ReferenceDao;
import org.example.model.*;
import org.example.model.DraftDocument.Slot;
import org.example.service.ApplicationDetailsService.ApplicationDetails;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.*;
import java.util.stream.Collectors;

public record ApplicationReport(ApplicationDetails details, String category, List<String> missing,
                                List<DocumentPreviewEntry> files) {
    static ApplicationReport load(Connection c, ApplicationDetails details, DocumentDao dao) throws SQLException {
        var app = details.application();
        long competition = app.getKonkursId();
        var requirements = new ArrayList<>(dao.findRequirementsByCompetitionId(c, competition));
        requirements.addAll(dao.additionalRequirements(c, competition));
        var types = new ReferenceDao().findDocumentTypes(c).stream()
                .collect(Collectors.toMap(TipDokumenta::id, t -> t));
        String category = app.getKategorijaId() == null ? "Nije odabrana"
                : new CategoryDao().findById(c, app.getKategorijaId()).map(Kategorija::getNaziv).orElse("—");
        return build(details, category, requirements, types);
    }

    static ApplicationReport build(ApplicationDetails details, String category, List<RequiredDocument> requirements,
                                   Map<Integer, TipDokumenta> types) {
        var app = details.application();
        var draft = new ApplicationDraft(details.student(), app, List.of(), details.household(),
                requirements, types, Map.of());
        var studies = new ApplicationDraft.Studies(app.getUniverzitetSnapshot(), app.getFakultetSnapshot(),
                app.getSmjerSnapshot(), app.getCiklusStudijaSnapshot(), app.getGodinaStudijaSnapshot(),
                app.getProsjekOcjenaSnapshot());
        var applicable = draft.applicable(Objects.requireNonNullElse(app.getKategorijaId(), 0L), studies, details.household());
        Map<Slot, DocumentPreviewEntry> latest = new LinkedHashMap<>();
        for (var file : details.documents()) {
            latest.merge(file.slot(), file, (a, b) -> a.version() >= b.version() ? a : b);
        }
        List<String> missing = new ArrayList<>();
        var siblings = ApplicationDraft.studyingSiblings(details.household());
        var members = details.household().stream().collect(Collectors.toMap(HouseholdMember::key, m -> m));
        var present = latest.keySet().stream().map(Slot::first).collect(Collectors.toSet());
        for (var slot : applicable.keySet()) {
            if (present.contains(slot)) continue;
            var requirement = applicable.get(slot);
            var obligation = draft.obligation(slot, requirement, members.get(slot.memberKey()), siblings);
            if (!obligation.required()) continue;
            var type = draft.typeFor(slot, requirement);
            String title = type == null ? "Dokument #" + requirement.getTipDokumentaId() : type.naziv();
            if (obligation.schoolProof()) title += " · " + String.join(", ", siblings);
            String note = requirement.getNapomena();
            missing.add(title + member(details, slot) + (note == null || note.isBlank() ? "" : " · " + note));
        }
        return new ApplicationReport(details, category, List.copyOf(missing), List.copyOf(latest.values()));
    }

    static String member(ApplicationDetails details, Slot slot) {
        if (slot.memberKey() == null) return "";
        return details.household().stream().filter(m -> m.key() == slot.memberKey())
                .map(m -> " · " + m.name()).findFirst().orElse("");
    }
}
