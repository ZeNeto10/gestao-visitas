package br.com.zeneto.api.visit.dto;

import br.com.zeneto.api.shared.validation.FourDigitYear;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.validation.OrderedPeriod;
import io.swagger.v3.oas.annotations.Parameter;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;

/** Filtros da listagem de visitas; todos opcionais e combináveis. */
@OrderedPeriod
public record VisitFilter(

        @Parameter(description = "Data inicial, inclusiva (AAAA-MM-DD), no fuso da operação", example = "2026-12-21")
        @DateTimeFormat(pattern = VisitFilter.DATE_PATTERN)
        @FourDigitYear
        LocalDate from,

        @Parameter(description = "Data final, inclusiva (AAAA-MM-DD), no fuso da operação", example = "2026-12-27")
        @DateTimeFormat(pattern = VisitFilter.DATE_PATTERN)
        @FourDigitYear
        LocalDate to,

        @Parameter(description = "Promotor da visita; ignorado para PROMOTER, que só vê as próprias")
        UUID promoterId,

        @Parameter(description = "Loja visitada")
        UUID storeId,

        @Parameter(description = "Situação da visita")
        VisitStatus status) {

    /** Explícito porque o padrão do Spring segue o locale (dd/MM/yy em pt_BR). */
    static final String DATE_PATTERN = "uuuu-MM-dd";
}
