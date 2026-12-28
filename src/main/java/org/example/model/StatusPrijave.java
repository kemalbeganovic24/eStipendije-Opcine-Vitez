package org.example.model;

import java.util.Map;
import java.util.Set;

public enum StatusPrijave {
    DRAFT,
    PODNESENA,
    U_PROVJERI,
    DOPUNA_TRAZENA,
    PROVJERENA,
    BODOVANA,
    NA_RANG_LISTI,
    ODOBRENA,
    ODBIJENA,
    ZALBA,
    KONACNA,
    POVUCENA;

    // UML lifecycle plus the existing document-review trigger transitions.
    private static final Map<StatusPrijave, Set<StatusPrijave>> TRANSITIONS = Map.ofEntries(
            Map.entry(DRAFT, Set.of(PODNESENA)),
            Map.entry(PODNESENA, Set.of(U_PROVJERI, DOPUNA_TRAZENA, POVUCENA)),
            Map.entry(U_PROVJERI, Set.of(PROVJERENA, DOPUNA_TRAZENA)),
            Map.entry(DOPUNA_TRAZENA, Set.of(U_PROVJERI, POVUCENA)),
            Map.entry(PROVJERENA, Set.of(BODOVANA, DOPUNA_TRAZENA)),
            Map.entry(BODOVANA, Set.of(NA_RANG_LISTI)),
            Map.entry(NA_RANG_LISTI, Set.of(ZALBA, ODOBRENA, ODBIJENA)),
            Map.entry(ZALBA, Set.of(NA_RANG_LISTI)),
            Map.entry(ODOBRENA, Set.of(KONACNA)),
            Map.entry(ODBIJENA, Set.of(KONACNA)),
            Map.entry(KONACNA, Set.of()),
            Map.entry(POVUCENA, Set.of())
    );

    /** Structural transitions only; workflow-specific permissions and conditions still apply. */
    public Set<StatusPrijave> allowedTransitions() {
        return TRANSITIONS.getOrDefault(this, Set.of());
    }

    public boolean canTransitionTo(StatusPrijave target) {
        return target != null && allowedTransitions().contains(target);
    }
}
