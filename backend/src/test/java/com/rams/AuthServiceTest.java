package com.rams;

import com.rams.config.SupervisorSetupProperties;
import com.rams.domain.RegistrationStatus;
import com.rams.domain.UserAccount;
import com.rams.domain.UserRole;
import com.rams.repository.UserRepository;
import com.rams.security.JwtService;
import com.rams.service.AuthService;
import com.rams.service.ProfileImageService;
import com.rams.web.ApiException;
import com.rams.web.dto.AuthDtos.AuthResponse;
import com.rams.web.dto.AuthDtos.RegisterRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final ProfileImageService images = mock(ProfileImageService.class);
    private final SupervisorSetupProperties supervisorSetup = new SupervisorSetupProperties();
    private AuthService authService;

    @BeforeEach
    void setUp() {
        supervisorSetup.setSetupCode("test-supervisor-setup-code-123456789");
        when(passwordEncoder.encode(anyString())).thenReturn("hashed-password");
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());
        when(users.save(any(UserAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.createToken(any(UserAccount.class))).thenReturn("test-token");
        authService = new AuthService(users, passwordEncoder, jwtService, images, supervisorSetup);
    }

    @Test
    void registersOtherEmailsAsResearchAssistants() {
        AuthResponse response = authService.register(new RegisterRequest(
                "Research Assistant",
                "assistant@example.com",
                "password123",
                null
        ));

        assertEquals(UserRole.RESEARCH_ASSISTANT, response.user().role());
        assertFalse(response.user().active());
        assertNull(response.token());
        verify(users).save(any(UserAccount.class));
        verify(jwtService, never()).createToken(any(UserAccount.class));
    }

    @Test
    void rejectsSupervisorRegistrationWithoutAValidSetupCode() {
        ApiException error = assertThrows(ApiException.class, () -> authService.register(
                new RegisterRequest(
                        "Chaman",
                        "chaman@apiit.lk",
                        "password123",
                        "incorrect-code"
                )
        ));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        verify(users, never()).save(any(UserAccount.class));
    }

    @Test
    void supervisorCanApprovePendingRegistrationAndRejectedRequestsStayInactive() {
        UserAccount supervisor = new UserAccount();
        supervisor.setRole(UserRole.SUPERVISOR);
        UserAccount pendingAssistant = new UserAccount();
        pendingAssistant.setRole(UserRole.RESEARCH_ASSISTANT);
        pendingAssistant.setRegistrationStatus(RegistrationStatus.PENDING);
        pendingAssistant.setActive(false);
        when(users.findById(1L)).thenReturn(Optional.of(pendingAssistant));

        var approved = authService.reviewResearchAssistantRegistration(supervisor, 1L, true);

        assertTrue(approved.active());
        assertEquals(RegistrationStatus.APPROVED, pendingAssistant.getRegistrationStatus());

        pendingAssistant.setRegistrationStatus(RegistrationStatus.PENDING);
        pendingAssistant.setActive(false);
        var rejected = authService.reviewResearchAssistantRegistration(supervisor, 1L, false);

        assertFalse(rejected.active());
        assertEquals(RegistrationStatus.REJECTED, pendingAssistant.getRegistrationStatus());
    }

    @Test
    void allowsDesignatedSupervisorToSetTheirOwnPassword() {
        AuthResponse response = authService.register(new RegisterRequest(
                "Chaman",
                "CHAMAN@APIIT.LK",
                "chosen-password",
                "test-supervisor-setup-code-123456789"
        ));

        assertEquals("chaman@apiit.lk", response.user().email());
        assertEquals(UserRole.SUPERVISOR, response.user().role());
        assertEquals("test-token", response.token());
        verify(users).save(any(UserAccount.class));
    }

    @Test
    void doesNotAllowResearchAssistantProvisioningToClaimSupervisorEmail() {
        ApiException error = assertThrows(ApiException.class, () -> authService.createResearchAssistant(
                "Chaman",
                "chaman@apiit.lk",
                "password123",
                null
        ));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        verify(users, never()).save(any(UserAccount.class));
    }
}
