package com.bookflow.auth.service;

import com.bookflow.auth.entity.User;
import com.bookflow.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    /**
     * Atributo de la petición donde queda el usuario ya cargado al validar la
     * sesión, para que TenantFilter no lo vuelva a buscar en la base (cada consulta
     * cuesta un viaje de red hasta Neon).
     */
    public static final String CURRENT_USER_ATTRIBUTE = UserDetailsServiceImpl.class.getName() + ".user";

    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email)
        throws UsernameNotFoundException {

        User user = userRepository.findByEmailWithRole(email)
            .orElseThrow(() ->
                new UsernameNotFoundException(
                    "Usuario no encontrado con email: " + email
                )
            );

        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null) {
            request.setAttribute(CURRENT_USER_ATTRIBUTE, user, RequestAttributes.SCOPE_REQUEST);
        }

        List<SimpleGrantedAuthority> authorities = new ArrayList<>();

        authorities.add(
            new SimpleGrantedAuthority(
                "ROLE_" + user.getRole().getName()
            )
        );

        if (user.getRole().getPermissions() != null) {
            user.getRole().getPermissions().forEach(permission ->
                authorities.add(
                    new SimpleGrantedAuthority(
                        "PERM_" + permission.name()
                    )
                )
            );
        }

        return new org.springframework.security.core.userdetails.User(
            user.getEmail(),
            user.getPassword(),
            user.getStatus().name().equals("ACTIVE"),
            true,
            true,
            true,
            authorities
        );
    }
}
