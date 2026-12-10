package com.bookflow.employee.entity;

import com.bookflow.catalog.entity.Catalog;
import com.bookflow.company.entity.Company;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Table(
    name = "employees",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_employee_company_document",
            columnNames = {"company_id", "document_number"}
        )
    }
)
@Getter
@Setter
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "company_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_employee_company")
    )
    private Company company;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "document_number", length = 30)
    private String documentNumber;

    @Column(length = 120)
    private String email;

    @Column(length = 30)
    private String phone;

    @Column(nullable = false, length = 100)
    private String position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EmployeeStatus status;

    /**
     * Servicios que ofrece. Vacío = puede hacer todos los servicios del negocio
     * (así funcionaban los negocios antes de poder marcarlos).
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "employee_services",
        joinColumns = @JoinColumn(name = "employee_id"),
        inverseJoinColumns = @JoinColumn(name = "catalog_id")
    )
    private Set<Catalog> services = new HashSet<>();

    public Set<Long> getServiceIds() {
        return services.stream().map(Catalog::getId).collect(Collectors.toSet());
    }

    /** true si puede hacer todos esos servicios (o si no tiene ninguno marcado). */
    public boolean offersAll(Collection<Long> catalogIds) {
        return services.isEmpty() || getServiceIds().containsAll(catalogIds);
    }
}
