package com.bookflow.employee.mapper;

import com.bookflow.employee.dto.request.CreateEmployeeRequest;
import com.bookflow.employee.dto.request.UpdateEmployeeRequest;
import com.bookflow.employee.dto.response.EmployeeResponse;
import com.bookflow.employee.entity.Employee;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = "spring")
public interface EmployeeMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "company", ignore = true)
    @Mapping(target = "status", constant = "ACTIVE")
    @Mapping(target = "services", ignore = true)
    Employee toEntity(CreateEmployeeRequest request);

    @Mapping(target = "companyId", source = "company.id")
    @Mapping(
        target = "serviceIds",
        expression = "java(employee.getServiceIds().stream().sorted().toList())"
    )
    EmployeeResponse toResponse(Employee employee);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "company", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "services", ignore = true)
    void updateEntity(
        UpdateEmployeeRequest request,
        @MappingTarget Employee employee
    );
}
