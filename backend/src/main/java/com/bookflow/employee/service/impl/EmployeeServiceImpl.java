package com.bookflow.employee.service.impl;

import com.bookflow.catalog.entity.Catalog;
import com.bookflow.catalog.repository.CatalogRepository;
import com.bookflow.common.exception.ResourceAlreadyExistsException;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import com.bookflow.employee.dto.request.CreateEmployeeRequest;
import com.bookflow.employee.dto.request.UpdateEmployeeRequest;
import com.bookflow.employee.dto.response.EmployeeResponse;
import com.bookflow.employee.entity.Employee;
import com.bookflow.employee.entity.EmployeeStatus;
import com.bookflow.employee.mapper.EmployeeMapper;
import com.bookflow.employee.repository.EmployeeRepository;
import com.bookflow.employee.service.EmployeeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class EmployeeServiceImpl implements EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final EmployeeMapper employeeMapper;
    private final CompanyRepository companyRepository;
    private final CatalogRepository catalogRepository;

    @Override
    public EmployeeResponse create(
        Long companyId,
        CreateEmployeeRequest request
    ) {

        Company company = companyRepository.findById(companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la empresa con id: " + companyId
                )
            );

        if (request.getDocumentNumber() != null &&
            employeeRepository.existsByCompanyIdAndDocumentNumber(
                companyId,
                request.getDocumentNumber()
            )) {

            throw new ResourceAlreadyExistsException(
                "Ya existe un empleado con ese documento en la empresa."
            );
        }

        Employee employee = employeeMapper.toEntity(request);

        employee.setCompany(company);
        employee.setServices(findServices(companyId, request.getServiceIds()));

        employee = employeeRepository.save(employee);

        return employeeMapper.toResponse(employee);
    }

    @Override
    public EmployeeResponse findById(
        Long companyId,
        Long id
    ) {

        Employee employee = employeeRepository.findByIdAndCompanyId(id, companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el empleado con id: " + id
                )
            );

        return employeeMapper.toResponse(employee);
    }

    @Override
    public EmployeeResponse findByDocument(
        Long companyId,
        String documentNumber
    ) {

        Employee employee = employeeRepository
            .findByCompanyIdAndDocumentNumber(
                companyId,
                documentNumber
            )
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró un empleado con el documento: "
                        + documentNumber
                )
            );

        return employeeMapper.toResponse(employee);
    }

    @Override
    public List<EmployeeResponse> findAllByCompany(Long companyId) {

        companyRepository.findById(companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la empresa con id: " + companyId
                )
            );

        return employeeRepository
            .findAllByCompanyIdAndStatus(
                companyId,
                EmployeeStatus.ACTIVE
            )
            .stream()
            .map(employeeMapper::toResponse)
            .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EmployeeResponse> findAllByCompanyPaged(Long companyId, Pageable pageable) {
        return employeeRepository
            .findAllByCompanyIdAndStatus(companyId, EmployeeStatus.ACTIVE, pageable)
            .map(employeeMapper::toResponse);
    }

    @Override
    public List<EmployeeResponse> findAll() {

        return employeeRepository.findAll()
            .stream()
            .map(employeeMapper::toResponse)
            .toList();
    }

    @Override
    public List<EmployeeResponse> findAllIncludingInactive() {

        return employeeRepository.findAll()
            .stream()
            .map(employeeMapper::toResponse)
            .toList();
    }

    @Override
    public EmployeeResponse update(
        Long companyId,
        Long id,
        UpdateEmployeeRequest request
    ) {

        Employee employee = employeeRepository.findByIdAndCompanyId(id, companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el empleado con id: " + id
                )
            );

        if (request.getDocumentNumber() != null &&
            employeeRepository.existsByCompanyIdAndDocumentNumberAndIdNot(
                companyId,
                request.getDocumentNumber(),
                id
            )) {

            throw new ResourceAlreadyExistsException(
                "Ya existe otro empleado con ese documento en la empresa."
            );
        }

        employeeMapper.updateEntity(request, employee);
        if (request.getServiceIds() != null) {
            employee.getServices().clear();
            employee.getServices().addAll(findServices(companyId, request.getServiceIds()));
        }

        employee = employeeRepository.save(employee);

        return employeeMapper.toResponse(employee);
    }

    @Override
    public void delete(
        Long companyId,
        Long id
    ) {

        Employee employee = employeeRepository.findByIdAndCompanyId(id, companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el empleado con id: " + id
                )
            );

        employee.setStatus(EmployeeStatus.INACTIVE);

        employeeRepository.save(employee);
    }

    @Override
    public void activate(
        Long companyId,
        Long id
    ) {

        Employee employee = employeeRepository.findByIdAndCompanyId(id, companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el empleado con id: " + id
                )
            );

        employee.setStatus(EmployeeStatus.ACTIVE);

        employeeRepository.save(employee);
    }

    /** Servicios del negocio con esos ids; vacío o null = ninguno marcado (hace todos). */
    private Set<Catalog> findServices(Long companyId, List<Long> serviceIds) {
        Set<Catalog> services = new LinkedHashSet<>();
        if (serviceIds == null) {
            return services;
        }
        for (Long id : serviceIds) {
            if (id == null) {
                continue;
            }
            services.add(catalogRepository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                    "No se encontró el servicio con id: " + id
                )));
        }
        return services;
    }
}
