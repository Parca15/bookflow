package com.bookflow.settings.service;

import com.bookflow.auth.entity.User;
import com.bookflow.auth.service.CurrentUserService;
import com.bookflow.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * La configuración siempre es la de la empresa del usuario que inició sesión: no se
 * recibe un companyId en la URL, así nadie puede tocar la configuración de otro negocio.
 */
@Component
@RequiredArgsConstructor
public class CurrentCompanyResolver {

    private final CurrentUserService currentUserService;

    /** Id de la empresa del usuario (el proxy perezoso da el id sin consultar la base). */
    public Long currentCompanyId() {
        User user = currentUserService.getCurrentUser();
        if (user.getCompany() == null) {
            throw new BusinessException("Tu usuario no pertenece a ningún negocio.");
        }
        return user.getCompany().getId();
    }
}
