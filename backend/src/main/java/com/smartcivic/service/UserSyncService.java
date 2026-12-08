package com.smartcivic.service;

import com.smartcivic.dto.UserResponse;
import com.smartcivic.entity.User;
import com.smartcivic.entity.UserRole;
import com.smartcivic.repository.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

@Service
public class UserSyncService {

    private final UserRepository userRepository;

    public UserSyncService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public void syncIfJwt(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            resolveOrProvisionUser(jwt);
        }
    }

    @Transactional
    public User resolveOrProvisionUser(Jwt jwt) {
        String sub = jwt.getSubject();
        UserRole tokenRole = resolveHighestRole(jwt);

        Optional<User> bySub = userRepository.findByKeycloakSub(sub);
        if (bySub.isPresent()) {
            User existing = bySub.get();
            if (existing.getRole() != tokenRole) {
                existing.setRole(tokenRole);
                return userRepository.save(existing);
            }
            return existing;
        }

        String preferredUsername = trimToLength(
                firstNonBlank(jwt.getClaimAsString("preferred_username"), sub),
                50
        );
        String email = trimToLength(
                firstNonBlank(jwt.getClaimAsString("email"), preferredUsername + "@smartcivic.local"),
                100
        );
        String firstName = trimToLength(
                firstNonBlank(jwt.getClaimAsString("given_name"), preferredUsername),
                50
        );
        String lastName = trimToLength(
                firstNonBlank(jwt.getClaimAsString("family_name"), "User"),
                50
        );

        // Link seeded/existing users on first Keycloak login so officer zones & relations are preserved
        Optional<User> existingByIdentity = userRepository.findByUsername(preferredUsername)
                .or(() -> userRepository.findByEmail(email));

        if (existingByIdentity.isPresent()) {
            User existing = existingByIdentity.get();
            existing.setKeycloakSub(sub);
            existing.setRole(tokenRole);
            return userRepository.save(existing);
        }

        User newUser = User.builder()
                .keycloakSub(sub)
                .username(preferredUsername)
                .email(email)
                .firstName(firstName)
                .lastName(lastName)
                .role(tokenRole)
                .build();

        return userRepository.save(newUser);
    }

    public UserResponse toUserResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .sub(user.getKeycloakSub())
                .username(user.getUsername())
                .email(user.getEmail())
                .role(user.getRole().name())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .phoneNumber(user.getPhoneNumber())
                .build();
    }

    private UserRole resolveHighestRole(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess != null && realmAccess.get("roles") instanceof Collection<?> roles) {
            boolean isAdmin = roles.stream().anyMatch(r -> "ADMIN".equalsIgnoreCase(r.toString()));
            if (isAdmin) return UserRole.ADMIN;

            boolean isOfficer = roles.stream().anyMatch(r -> "OFFICER".equalsIgnoreCase(r.toString()));
            if (isOfficer) return UserRole.OFFICER;
        }
        return UserRole.USER;
    }

    private String firstNonBlank(String primary, String fallback) {
        if (primary != null && !primary.isBlank()) {
            return primary.trim();
        }
        return fallback;
    }

    private String trimToLength(String value, int maxLen) {
        if (value == null) return "";
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
