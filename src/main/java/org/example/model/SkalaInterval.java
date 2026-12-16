package org.example.model;
import java.math.BigDecimal;

/** Interval skale kriterija (granice su obostrano uključene). */
public record SkalaInterval(long id, long kriterijId, BigDecimal odVrijednost, BigDecimal doVrijednost,
                            BigDecimal bodovi) {
}