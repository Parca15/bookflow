package com.bookflow.auth.controller;

import com.bookflow.auth.dto.request.LoginRequest;
import com.bookflow.auth.dto.request.RegisterRequest;
import com.bookflow.auth.dto.response.AuthResponse;
import com.bookflow.auth.dto.response.UserResponse;
import com.bookflow.auth.entity.User;
import com.bookflow.auth.service.AuthService;
import com.bookflow.auth.security.SessionCookie;
import com.bookflow.auth.service.CurrentUserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final CurrentUserService currentUserService;
    private final SessionCookie sessionCookie;
    private final com.bookflow.auth.security.JwtTokenProvider jwtTokenProvider;
    private final com.bookflow.auth.security.RevokedTokens revokedTokens;

    /**
     * Mientras sea false (lo normal), el JWT solo viaja en la cookie HttpOnly y no
     * aparece en el cuerpo de las respuestas. AUTH_EXPOSE_TOKEN=true lo devuelve
     * también en el cuerpo, solo para clientes antiguos que usan Authorization: Bearer.
     */
    @Value("${auth.expose-token:false}")
    private boolean exposeToken;

    @PostMapping("/register")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public ResponseEntity<AuthResponse> register(
        @Valid @RequestBody RegisterRequest request
    ) {

        // El token del usuario recién creado nunca se devuelve: quien lo crea no
        // debe poder actuar en su nombre.
        AuthResponse response = authService.register(request);
        response.setToken(null);
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
        @Valid @RequestBody LoginRequest request
    ) {

        AuthResponse response = authService.login(request);
        String cookie = sessionCookie.create(response.getToken());
        if (!exposeToken) {
            response.setToken(null);
        }
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookie)
            .body(response);
    }

    /** Cierra la sesión borrando la cookie. Es pública: sin sesión no hace nada. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(jakarta.servlet.http.HttpServletRequest request) {
        // La cookie copiada antes de cerrar sesión deja de servir.
        String token = SessionCookie.read(request);
        if (token != null && jwtTokenProvider.validateToken(token)) {
            revokedTokens.revoke(token, jwtTokenProvider.getExpirationMillis(token));
        }
        return ResponseEntity.noContent()
            .header(HttpHeaders.SET_COOKIE, sessionCookie.clear())
            .build();
    }

    @GetMapping(
        "/companies/{companyId}/users"
    )
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN') or hasRole('MANAGER')")
    public ResponseEntity<List<UserResponse>>
    findAllByCompany(
        @PathVariable Long companyId
    ) {

        // Esta ruta no empieza por /api/v1/companies, así que TenantFilter no la
        // revisa: solo el SUPER_ADMIN puede ver los usuarios de otra empresa.
        User current = currentUserService.getCurrentUser();
        boolean superAdmin = current.getRole() != null && current.getRole().getLevel() >= 100;
        Long ownCompanyId = current.getCompany() == null ? null : current.getCompany().getId();
        if (!superAdmin && !companyId.equals(ownCompanyId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                "No tienes acceso a los usuarios de esta empresa"
            );
        }

        return ResponseEntity.ok(
            authService.findAllByCompany(companyId)
        );
    }

    /** Usuario autenticado actual: lo usa el frontend para validar la sesión al recargar. */
    @GetMapping("/me")
    public ResponseEntity<UserResponse> me() {
        return ResponseEntity.ok(
            authService.toUserResponse(currentUserService.getCurrentUser())
        );
    }

    @PatchMapping("/users/{id}/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public void deactivateUser(
        @PathVariable Long id
    ) {
        User user = currentUserService.getCurrentUser();
        authService.deactivateUser(id, user.getId());
    }

    @PatchMapping("/users/{id}/activate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public void activateUser(@PathVariable Long id) {
        User user = currentUserService.getCurrentUser();
        authService.activateUser(id, user.getId());
    }

    @PatchMapping("/users/{id}/employee")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public ResponseEntity<UserResponse> linkEmployee(
        @PathVariable Long id,
        @RequestBody com.bookflow.auth.dto.request.LinkEmployeeRequest request
    ) {
        User user = currentUserService.getCurrentUser();
        return ResponseEntity.ok(authService.linkEmployee(id, request.getEmployeeId(), user.getId()));
    }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    public void deleteUser(
        @PathVariable Long id
    ) {
        User user = currentUserService.getCurrentUser();
        authService.deleteUser(id, user.getId());
    }
}
