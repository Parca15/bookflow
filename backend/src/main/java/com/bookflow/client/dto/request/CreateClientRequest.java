package com.bookflow.client.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateClientRequest {

    @NotBlank
    @Size(max = 100)
    private String firstName;

    @NotBlank
    @Size(max = 100)
    private String lastName;

    @NotBlank
    @Size(max = 20)
    @Pattern(regexp = "^(CC|CE|NIT|PASSPORT|TI|RUT)$", message = "Tipo de documento no válido.")
    private String documentType;

    @Size(max = 30)
    private String documentNumber;

    @Size(max = 30)
    @Pattern(regexp = "^$|^[0-9+()\\-\\s]{7,30}$", message = "El teléfono solo puede tener números, espacios, +, - y paréntesis.")
    private String phone;

    @Email
    @Size(max = 120)
    private String email;

    @Size(max = 250)
    private String address;

}
