package com.smartcivic.security;

import com.smartcivic.controller.AnalyticsController;
import com.smartcivic.controller.AuthController;
import com.smartcivic.controller.IssueController;
import com.smartcivic.dto.AnalyticsResponse;
import com.smartcivic.dto.IssueResponse;
import com.smartcivic.repository.UserRepository;
import com.smartcivic.service.AnalyticsService;
import com.smartcivic.service.IssueService;
import com.smartcivic.service.UserSyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {IssueController.class, AnalyticsController.class, AuthController.class})
@Import({SecurityConfig.class, KeycloakJwtAuthenticationConverter.class, JwtAuthenticationEntryPoint.class})
public class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IssueService issueService;

    @MockBean
    private AnalyticsService analyticsService;

    @MockBean
    private UserSyncService userSyncService;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private JwtDecoder jwtDecoder;

    @Test
    void unauthenticatedRequestToProtectedEndpoint_Returns401() throws Exception {
        mockMvc.perform(get("/api/analytics"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(multipart("/api/issues")
                        .param("title", "Pothole")
                        .param("description", "Deep pothole")
                        .param("categoryId", "1")
                        .param("latitude", "12.9716")
                        .param("longitude", "77.5946"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongRoleRequest_Returns403() throws Exception {
        // USER cannot access officer/admin analytics
        mockMvc.perform(get("/api/analytics")
                        .with(jwt().jwt(j -> j.subject("user-sub-1")
                                        .claim("realm_access", Map.of("roles", List.of("USER"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());

        // USER cannot update issue status
        mockMvc.perform(multipart("/api/issues/1/status")
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        })
                        .param("status", "IN_PROGRESS")
                        .with(jwt().jwt(j -> j.subject("user-sub-1")
                                        .claim("realm_access", Map.of("roles", List.of("USER"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());

        // OFFICER cannot assign issues (ADMIN only)
        mockMvc.perform(put("/api/issues/1/assign")
                        .param("officerId", "2")
                        .with(jwt().jwt(j -> j.subject("officer-sub-1")
                                        .claim("realm_access", Map.of("roles", List.of("OFFICER"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_OFFICER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void validRoleRequest_Succeeds() throws Exception {
        IssueResponse created = IssueResponse.builder()
                .id(42L)
                .title("Broken Streetlight")
                .status("REPORTED")
                .reporterSub("user-sub-123")
                .build();

        when(issueService.reportIssue(any(), any(), eq("user-sub-123"))).thenReturn(created);

        mockMvc.perform(multipart("/api/issues")
                        .param("title", "Broken Streetlight")
                        .param("description", "Dark street corner")
                        .param("categoryId", "2")
                        .param("latitude", "12.9716")
                        .param("longitude", "77.5946")
                        .with(jwt().jwt(j -> j.subject("user-sub-123")
                                        .claim("preferred_username", "citizen_test")
                                        .claim("realm_access", Map.of("roles", List.of("USER"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(42))
                .andExpect(jsonPath("$.data.reporterSub").value("user-sub-123"));

        verify(issueService).reportIssue(any(), any(), eq("user-sub-123"));

        // OFFICER can update issue status
        IssueResponse updated = IssueResponse.builder().id(42L).status("IN_PROGRESS").build();
        when(issueService.updateIssueStatus(eq(42L), any(), any(), eq("officer-sub-1"))).thenReturn(updated);

        mockMvc.perform(multipart("/api/issues/42/status")
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        })
                        .param("status", "IN_PROGRESS")
                        .param("comments", "Crew dispatched")
                        .with(jwt().jwt(j -> j.subject("officer-sub-1")
                                        .claim("realm_access", Map.of("roles", List.of("OFFICER"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_OFFICER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        // ADMIN can view analytics
        AnalyticsResponse analytics = AnalyticsResponse.builder().totalIssues(10).resolvedIssues(6).pendingIssues(4).build();
        when(analyticsService.getSystemAnalytics()).thenReturn(analytics);

        mockMvc.perform(get("/api/analytics")
                        .with(jwt().jwt(j -> j.subject("admin-sub-1")
                                        .claim("realm_access", Map.of("roles", List.of("ADMIN"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalIssues").value(10));
    }

    @Test
    void publicGetIssuesEndpoint_WithoutAuth_Succeeds() throws Exception {
        when(issueService.getAllIssues(isNull(), isNull(), isNull(), isNull(), any(Pageable.class), isNull()))
                .thenReturn(new PageImpl<>(Collections.emptyList()));

        mockMvc.perform(get("/api/issues"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
