package com.bookflow.auth.service.impl;

import com.bookflow.auth.dto.request.LoginRequest;
import com.bookflow.auth.dto.request.RegisterRequest;
import com.bookflow.auth.dto.response.AuthResponse;
import com.bookflow.auth.dto.response.UserResponse;
import com.bookflow.auth.entity.Role;
import com.bookflow.auth.entity.User;
import com.bookflow.auth.entity.UserStatus;
import com.bookflow.auth.repository.RoleRepository;
import com.bookflow.auth.repository.UserRepository;
import com.bookflow.auth.security.JwtTokenProvider;
import com.bookflow.auth.service.AuthService;
import com.bookflow.common.exception.BusinessException;
import com.bookflow.common.exception.ResourceAlreadyExistsException;
import com.bookflow.common.exception.ResourceNotFoundException;
import com.bookflow.company.entity.Company;
import com.bookflow.company.repository.CompanyRepository;
import lombok.RequiredArgsConstructor;
import com.bookflow.auth.security.LoginAttemptService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final CompanyRepository companyRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final LoginAttemptService loginAttemptService;
    private final com.bookflow.employee.repository.EmployeeRepository employeeRepository;

    @Override
    public AuthResponse register(RegisterRequest request) {

        // El login es solo con email, así que el email debe ser único en todo el
        // sistema. Si se repitiera en otra empresa, findByEmail encontraría dos
        // usuarios y ninguno de los dos podría volver a entrar.
        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new ResourceAlreadyExistsException(
                "Ya existe un usuario con ese email."
            );
        }

        User currentUser = org.springframework.security.core.context.SecurityContextHolder
            .getContext().getAuthentication() != null
            ? userRepository.findByEmailWithRole(
                org.springframework.security.core.context.SecurityContextHolder
                    .getContext().getAuthentication().getName()
            ).orElse(null)
            : null;

        if (currentUser != null && currentUser.getRole().getLevel() < 100) {
            if (!currentUser.getCompany().getId().equals(request.getCompanyId())) {
                throw new com.bookflow.common.exception.BusinessException(
                    "Solo puedes crear usuarios en tu propia empresa."
                );
            }
        }

        Company company = companyRepository
            .findById(request.getCompanyId())
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la empresa con id: "
                        + request.getCompanyId()
                )
            );

        Role role = roleRepository.findById(request.getRoleId())
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el rol con id: "
                        + request.getRoleId()
                )
            );

        if (currentUser != null && currentUser.getRole().getLevel() < 100) {
            if (role.getLevel() >= currentUser.getRole().getLevel()) {
                throw new com.bookflow.common.exception.BusinessException(
                    "No puedes asignar un rol con nivel igual o superior al tuyo."
                );
            }
            if (Boolean.TRUE.equals(role.getIsSystem())) {
                if (role.getCompany() != null && !role.getCompany().getId().equals(request.getCompanyId())) {
                    throw new com.bookflow.common.exception.BusinessException(
                        "No puedes asignar un rol del sistema que pertenece a otra empresa."
                    );
                }
            }
        }

        Long employeeId = resolveEmployeeLink(role, company.getId(), request.getEmployeeId(), null);

        User user = User.builder()
            .company(company)
            .employeeId(employeeId)
            .email(request.getEmail())
            .password(
                passwordEncoder.encode(
                    request.getPassword()
                )
            )
            .fullName(request.getFullName())
            .role(role)
            .status(UserStatus.ACTIVE)
            .build();

        user = userRepository.save(user);

        String token = jwtTokenProvider.generateToken(
            user.getEmail()
        );

        return buildAuthResponse(user, token);
    }

    @Override
    public AuthResponse login(LoginRequest request) {

        loginAttemptService.checkAllowed(request.getEmail());

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                    request.getEmail(),
                    request.getPassword()
                )
            );
        } catch (AuthenticationException e) {
            loginAttemptService.loginFailed(request.getEmail());
            throw e;
        }
        loginAttemptService.loginSucceeded(request.getEmail());

        String token =
            jwtTokenProvider.generateToken(authentication);

        User user = userRepository
            .findByEmail(request.getEmail())
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "Usuario no encontrado."
                )
            );

        return buildAuthResponse(user, token);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> findAllByCompany(
        Long companyId
    ) {

        companyRepository.findById(companyId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró la empresa con id: "
                        + companyId
                )
            );

        return userRepository.findByCompanyId(companyId)
            .stream()
            .map(this::toResponse)
            .toList();
    }

    @Override
    public void deactivateUser(Long id) {
        User user = userRepository.findById(id)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el usuario con id: " + id
                )
            );
        user.setStatus(UserStatus.INACTIVE);
        userRepository.save(user);
    }

    @Override
    public void deactivateUser(Long id, Long requestUserId) {
        if (id.equals(requestUserId)) {
            throw new BusinessException("No puedes desactivarte a ti mismo");
        }
        assertCanManageUser(requestUserId, id);
        deactivateUser(id);
    }

    @Override
    public void activateUser(Long id) {
        User user = userRepository.findById(id)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el usuario con id: " + id
                )
            );
        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);
    }

    @Override
    public void activateUser(Long id, Long requestUserId) {
        assertCanManageUser(requestUserId, id);
        activateUser(id);
    }

    /**
     * Un usuario que no es SUPER_ADMIN (nivel < 100) solo puede gestionar
     * usuarios de su propia empresa con un nivel inferior al suyo.
     */
    private void assertCanManageUser(Long requestUserId, Long targetUserId) {
        User requester = userRepository.findById(requestUserId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el usuario con id: " + requestUserId
                )
            );
        if (requester.getRole().getLevel() >= 100) {
            return;
        }
        User target = userRepository.findById(targetUserId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el usuario con id: " + targetUserId
                )
            );
        Long requesterCompany = requester.getCompany() == null ? null : requester.getCompany().getId();
        Long targetCompany = target.getCompany() == null ? null : target.getCompany().getId();
        if (requesterCompany == null || !requesterCompany.equals(targetCompany)) {
            throw new ResourceNotFoundException(
                "No se encontró el usuario con id: " + targetUserId
            );
        }
        if (target.getRole().getLevel() >= requester.getRole().getLevel()) {
            throw new BusinessException(
                "No puedes gestionar un usuario con nivel igual o superior al tuyo."
            );
        }
    }

    @Override
    public void deleteUser(Long id) {
        User user = userRepository.findById(id)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "No se encontró el usuario con id: " + id
                )
            );
        userRepository.deleteById(id);
    }

    @Override
    public void deleteUser(Long id, Long requestUserId) {
        if (id.equals(requestUserId)) {
            throw new BusinessException("No puedes eliminarte a ti mismo");
        }
        assertCanManageUser(requestUserId, id);
        deleteUser(id);
    }

    @Override
    public UserResponse linkEmployee(Long id, Long employeeId, Long requestUserId) {
        assertCanManageUser(requestUserId, id);
        User user = userRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró el usuario con id: " + id));
        Long companyId = user.getCompany() == null ? null : user.getCompany().getId();
        user.setEmployeeId(resolveEmployeeLink(user.getRole(), companyId, employeeId, user.getId()));
        return toResponse(userRepository.save(user));
    }

    /**
     * Un usuario con rol Empleado debe quedar vinculado a una ficha de empleado de
     * su empresa (así solo ve sus citas). Otros roles no se vinculan.
     */
    private Long resolveEmployeeLink(Role role, Long companyId, Long employeeId, Long userId) {
        boolean isEmployeeRole = role != null && EMPLOYEE_ROLE.equals(role.getName());
        if (!isEmployeeRole) {
            if (employeeId != null) {
                throw new BusinessException("Solo los usuarios con rol Empleado se vinculan a un empleado.");
            }
            return null;
        }
        if (employeeId == null) {
            throw new BusinessException(
                "Elige a qué empleado corresponde este usuario: así solo verá sus propias citas."
            );
        }
        employeeRepository.findByIdAndCompanyId(employeeId, companyId)
            .orElseThrow(() -> new ResourceNotFoundException("No se encontró el empleado con id: " + employeeId));
        boolean taken = userId == null
            ? userRepository.existsByEmployeeId(employeeId)
            : userRepository.existsByEmployeeIdAndIdNot(employeeId, userId);
        if (taken) {
            throw new BusinessException("Ese empleado ya tiene un usuario vinculado.");
        }
        return employeeId;
    }

    private static final String EMPLOYEE_ROLE = "EMPLOYEE";

    private AuthResponse buildAuthResponse(User user, String token) {
        return AuthResponse.builder()
            .token(token)
            .tokenType("Bearer")
            .userId(user.getId())
            .email(user.getEmail())
            .fullName(user.getFullName())
            .role(user.getRole().getName())
            .roleLevel(user.getRole().getLevel())
            .companyId(user.getCompany() == null ? null : user.getCompany().getId())
            .companyName(user.getCompany().getBusinessName())
            .permissions(
                user.getRole().getPermissions() != null
                    ? user.getRole().getPermissions().stream()
                        .map(Enum::name)
                        .collect(Collectors.toSet())
                    : java.util.Collections.emptySet()
            )
            .build();
    }

    @Override
    public UserResponse toUserResponse(User user) {
        return toResponse(user);
    }

    private UserResponse toResponse(User user) {
        return UserResponse.builder()
            .id(user.getId())
            .companyId(user.getCompany() == null ? null : user.getCompany().getId())
            .email(user.getEmail())
            .fullName(user.getFullName())
            .role(user.getRole().getName())
            .roleLevel(user.getRole().getLevel())
            .employeeId(user.getEmployeeId())
            .status(user.getStatus())
            .createdAt(user.getCreatedAt())
            .build();
    }
}
