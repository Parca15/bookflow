package com.bookflow.payment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class VoidPaymentRequest {

    @NotBlank(message = "Escribe el motivo de la anulación.")
    @Size(max = 500, message = "El motivo no puede superar 500 caracteres.")
    private String reason;
}
