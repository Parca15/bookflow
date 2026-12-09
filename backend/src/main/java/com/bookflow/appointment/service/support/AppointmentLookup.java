package com.bookflow.appointment.service.support;

import com.bookflow.appointment.entity.Appointment;
import com.bookflow.appointment.repository.AppointmentRepository;
import com.bookflow.catalog.entity.Catalog;
import com.bookflow.catalog.repository.CatalogRepository;
import com.bookflow.client.entity.Client;
import com.bookflow.client.repository.ClientRepository;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.employee.entity.Employee;
import com.bookflow.employee.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Busca las entidades que participan en una cita y lanza
 * {@link ResourceNotFoundException} cuando no existen.
 */
@Component
@RequiredArgsConstructor
public class AppointmentLookup {

    private final AppointmentRepository appointmentRepository;
    private final CompanyRepository companyRepository;
    private final ClientRepository clientRepository;
    private final EmployeeRepository employeeRepository;
    private final CatalogRepository catalogRepository;

    public Company findCompany(Long companyId) {
        return companyRepository
            .findById(companyId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "No se encontró la empresa con id: " + companyId
            ));
    }

    public Client findClient(Long clientId) {
        return clientRepository
            .findById(clientId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "No se encontró el cliente con id: " + clientId
            ));
    }

    public Employee findEmployee(Long employeeId) {
        return employeeRepository
            .findById(employeeId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "No se encontró el empleado con id: " + employeeId
            ));
    }

    public Catalog findCatalog(Long catalogId) {
        return catalogRepository
            .findById(catalogId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "No se encontró el servicio con id: " + catalogId
            ));
    }

    /** Busca la cita solo dentro de la empresa indicada (aislamiento entre empresas). */
    public Appointment findAppointment(Long id, Long companyId) {
        return appointmentRepository
            .findByIdAndCompanyId(id, companyId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "No se encontró la cita con id: " + id
            ));
    }
}
