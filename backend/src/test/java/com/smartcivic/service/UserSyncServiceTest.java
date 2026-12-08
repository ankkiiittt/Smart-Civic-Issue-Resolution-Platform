package com.smartcivic.service;

import com.smartcivic.entity.User;
import com.smartcivic.entity.UserRole;
import com.smartcivic.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class UserSyncServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserSyncService userSyncService;

    @Test
    void resolveOrProvisionUser_NewUser_CreatesWithSubAndRole() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("sub-new-user-1")
                .claim("preferred_username", "newcitizen")
                .claim("email", "new@example.com")
                .claim("given_name", "New")
                .claim("family_name", "Citizen")
                .claim("realm_access", Map.of("roles", List.of("USER")))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        when(userRepository.findByKeycloakSub("sub-new-user-1")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("newcitizen")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        User result = userSyncService.resolveOrProvisionUser(jwt);

        assertEquals("sub-new-user-1", result.getKeycloakSub());
        assertEquals("newcitizen", result.getUsername());
        assertEquals(UserRole.USER, result.getRole());
        verify(userRepository).save(any(User.class));
    }

    @Test
    void resolveOrProvisionUser_SeededOfficer_LinksSubOnFirstLogin() {
        User seededOfficer = User.builder()
                .id(2L)
                .username("officer_sanitation")
                .email("officer.sanitation@smartcivic.gov")
                .role(UserRole.OFFICER)
                .firstName("John")
                .lastName("Sanitation")
                .build();

        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("sub-officer-1")
                .claim("preferred_username", "officer_sanitation")
                .claim("email", "officer.sanitation@smartcivic.gov")
                .claim("realm_access", Map.of("roles", List.of("OFFICER")))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        when(userRepository.findByKeycloakSub("sub-officer-1")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("officer_sanitation")).thenReturn(Optional.of(seededOfficer));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArguments()[0]);

        User result = userSyncService.resolveOrProvisionUser(jwt);

        assertEquals(2L, result.getId());
        assertEquals("sub-officer-1", result.getKeycloakSub());
        assertEquals(UserRole.OFFICER, result.getRole());
    }
}
