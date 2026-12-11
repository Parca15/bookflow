package com.bookflow.auth.dto.request;

import lombok.Data;

/** Vincula (o desvincula, con null) un usuario a su ficha de empleado. */
@Data
public class LinkEmployeeRequest {
    private Long employeeId;
}
