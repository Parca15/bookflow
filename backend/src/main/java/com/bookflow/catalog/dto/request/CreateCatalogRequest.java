package com.bookflow.catalog.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class CreateCatalogRequest {

    @NotBlank
    @Size(max = 150)
    private String name;

    @NotNull
    @DecimalMin(value = "0.0", inclusive = false)
    @DecimalMax(value = "9999999999.99", message = "El precio es demasiado alto.")
    private BigDecimal price;

    @NotNull
    @Positive
    @Max(value = 720, message = "La duración no puede superar 12 horas.")
    private Integer durationMinutes;

    /** Exige abono al agendar. Si viene vacío se toma como false. */
    private Boolean depositRequired;

    /** Valor del abono; obligatorio si depositRequired es true y no puede superar el precio. */
    @DecimalMin(value = "0.0", inclusive = false, message = "El abono debe ser mayor que cero.")
    private BigDecimal depositAmount;
}
