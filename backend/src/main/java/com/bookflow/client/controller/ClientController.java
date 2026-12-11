package com.bookflow.client.controller;

import com.bookflow.client.dto.request.CreateClientRequest;
import com.bookflow.client.dto.request.UpdateClientRequest;
import com.bookflow.client.dto.response.ClientResponse;
import com.bookflow.client.repository.ClientRepository;
import com.bookflow.client.service.ClientService;
import com.bookflow.common.config.SecurityConstants;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.common.security.EmployeeScope;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ClientController {

    private final ClientService clientService;
    private final ClientRepository clientRepository;
    private final EmployeeScope employeeScope;

    @PostMapping("/companies/{companyId}/clients")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(SecurityConstants.RECEPTIONIST_AND_ABOVE)
    public ClientResponse create(
        @PathVariable Long companyId,
        @Valid @RequestBody CreateClientRequest request
    ) {
        return clientService.create(companyId, request);
    }

    @GetMapping("/companies/{companyId}/clients/{id}")
    @PreAuthorize(SecurityConstants.ALL_AUTHENTICATED)
    public ClientResponse findById(
        @PathVariable Long companyId,
        @PathVariable Long id
    ) {
        Set<Long> visible = visibleClientIds(companyId);
        if (visible != null && !visible.contains(id)) {
            throw new ResourceNotFoundException("No se encontró el cliente con id: " + id);
        }
        return clientService.findById(companyId, id);
    }

    @GetMapping("/companies/{companyId}/clients/document/{documentNumber}")
    @PreAuthorize(SecurityConstants.RECEPTIONIST_AND_ABOVE)
    public ClientResponse findByDocument(
        @PathVariable Long companyId,
        @PathVariable String documentNumber
    ) {
        return clientService.findByDocument(companyId, documentNumber);
    }

    @GetMapping("/companies/{companyId}/clients")
    @PreAuthorize(SecurityConstants.ALL_AUTHENTICATED)
    public List<ClientResponse> findAllByCompany(
        @PathVariable Long companyId
    ) {
        return onlyVisible(companyId, clientService.findAllByCompany(companyId));
    }

    @GetMapping("/companies/{companyId}/clients/paged")
    @PreAuthorize(SecurityConstants.ALL_AUTHENTICATED)
    public Page<ClientResponse> findAllByCompanyPaged(
        @PathVariable Long companyId,
        @PageableDefault(size = 20) Pageable pageable
    ) {
        Set<Long> visible = visibleClientIds(companyId);
        if (visible == null) {
            return clientService.findAllByCompanyPaged(companyId, pageable);
        }
        // Un empleado tiene pocos clientes: se pagina sobre su lista ya filtrada.
        List<ClientResponse> mine = clientService.findAllByCompany(companyId).stream()
            .filter(c -> visible.contains(c.getId()))
            .toList();
        int from = (int) Math.min(pageable.getOffset(), mine.size());
        int to = Math.min(from + pageable.getPageSize(), mine.size());
        return new PageImpl<>(mine.subList(from, to), pageable, mine.size());
    }

    @GetMapping("/clients")
    @PreAuthorize(SecurityConstants.SUPER_ADMIN_ONLY)
    public List<ClientResponse> findAll() {
        return clientService.findAll();
    }

    @GetMapping("/clients/all")
    @PreAuthorize(SecurityConstants.SUPER_ADMIN_ONLY)
    public List<ClientResponse> findAllCompanies() {
        return clientService.findAllCompanies();
    }

    @PutMapping("/companies/{companyId}/clients/{id}")
    @PreAuthorize(SecurityConstants.RECEPTIONIST_AND_ABOVE)
    public ClientResponse update(
        @PathVariable Long companyId,
        @PathVariable Long id,
        @Valid @RequestBody UpdateClientRequest request
    ) {
        return clientService.update(companyId, id, request);
    }

    @DeleteMapping("/companies/{companyId}/clients/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SecurityConstants.MANAGER_AND_ABOVE)
    public void delete(
        @PathVariable Long companyId,
        @PathVariable Long id
    ) {
        clientService.delete(companyId, id);
    }

    @DeleteMapping("/companies/{companyId}/clients/{id}/permanent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SecurityConstants.ADMIN_AND_ABOVE)
    public void deletePermanently(
        @PathVariable Long companyId,
        @PathVariable Long id
    ) {
        clientService.deletePermanently(companyId, id);
    }

    @PatchMapping("/companies/{companyId}/clients/{id}/activate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(SecurityConstants.MANAGER_AND_ABOVE)
    public void activate(
        @PathVariable Long companyId,
        @PathVariable Long id
    ) {
        clientService.activate(companyId, id);
    }

    /** Clientes que puede ver un empleado (los de sus citas), o null si no hay restricción. */
    private Set<Long> visibleClientIds(Long companyId) {
        Long onlyEmployee = employeeScope.restrictedEmployeeId();
        if (onlyEmployee == null) {
            return null;
        }
        return new HashSet<>(clientRepository.findClientIdsWithAppointmentsOf(companyId, onlyEmployee));
    }

    private List<ClientResponse> onlyVisible(Long companyId, List<ClientResponse> clients) {
        Set<Long> visible = visibleClientIds(companyId);
        if (visible == null) {
            return clients;
        }
        return clients.stream().filter(c -> visible.contains(c.getId())).toList();
    }
}
