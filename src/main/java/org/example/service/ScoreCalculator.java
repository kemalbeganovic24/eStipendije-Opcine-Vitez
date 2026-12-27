package org.example.service;

import org.example.model.Kriterij;
import org.example.model.SkalaInterval;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** VES-56/57: čist izračun bodova jednog kriterija; sva pravila dolaze iz baze. */
public final class ScoreCalculator {
    private ScoreCalculator() {}

    /** Ulaz kriterija: broj ili da/ne; oba mogu biti null kad podatak ne postoji. */
    public record Input(BigDecimal number, Boolean flag) {
        public static final Input NONE = new Input(null, null);

        public static Input of(BigDecimal number) {
            return new Input(number, null);
        }

        public static Input of(boolean flag) {
            return new Input(null, flag);
        }

        boolean truthy() {
            return Boolean.TRUE.equals(flag) || number != null && number.signum() > 0;
        }
    }

    public static BigDecimal points(Kriterij criterion, List<SkalaInterval> bands, Input input) {
        BigDecimal raw = switch (criterion.getTipKriterija()) {
            case FORMULA -> input.number() == null ? BigDecimal.ZERO
                    : input.number().multiply(criterion.getKoeficijent());
            case SKALA -> input.number() == null ? BigDecimal.ZERO : bands.stream()
                    .filter(b -> input.number().compareTo(b.odVrijednost()) >= 0
                            && input.number().compareTo(b.doVrijednost()) <= 0)
                    .map(SkalaInterval::bodovi).findFirst().orElse(BigDecimal.ZERO);
            case DA_NE -> input.truthy() ? criterion.getFiksniBodovi() : BigDecimal.ZERO;
        };
        BigDecimal capped = raw.min(criterion.getMaxBodova()).max(BigDecimal.ZERO);
        return capped.setScale(2, RoundingMode.HALF_UP);
    }
}
