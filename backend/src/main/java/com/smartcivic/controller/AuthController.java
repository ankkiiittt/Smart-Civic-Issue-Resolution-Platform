package com.smartcivic.controller;

import com.smartcivic.dto.ApiResponse;
import com.smartcivic.dto.UserResponse;
import com.smartcivic.entity.User;
import com.smartcivic.exception.ResourceNotFoundException;
import com.smartcivic.repository.UserRepository;
import com.smartcivic.service.UserSyncService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserSyncService userSyncService;
    private final UserRepository userRepository;

    public AuthController(UserSyncService userSyncService, UserRepository userRepository) {
        this.userSyncService = userSyncService;
        this.userRepository = userRepository;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> getCurrentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("Not authenticated"));
        }

        if (authentication.getPrincipal() instanceof Jwt jwt) {
            User syncedUser = userSyncService.resolveOrProvisionUser(jwt);
            return ResponseEntity.ok(ApiResponse.success(userSyncService.toUserResponse(syncedUser)));
        }

        User user = userRepository.findByKeycloakSub(authentication.getName())
                .or(() -> userRepository.findByUsername(authentication.getName()))
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        return ResponseEntity.ok(ApiResponse.success(userSyncService.toUserResponse(user)));
    }
}
