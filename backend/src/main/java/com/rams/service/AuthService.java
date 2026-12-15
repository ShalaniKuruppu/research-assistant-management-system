package com.rams.service;

import com.rams.config.SupervisorSetupProperties;
import com.rams.domain.RegistrationStatus;
import com.rams.domain.UserAccount;
import com.rams.domain.UserRole;
import com.rams.repository.UserRepository;
import com.rams.security.JwtService;
import com.rams.security.SupervisorIdentity;
import com.rams.web.ApiException;
import com.rams.web.Text;
import com.rams.web.dto.AuthDtos.AuthResponse;
import com.rams.web.dto.AuthDtos.LoginRequest;
import com.rams.web.dto.AuthDtos.RegisterRequest;
import com.rams.web.dto.AuthDtos.UpdateProfileRequest;
import com.rams.web.dto.AuthDtos.UserResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class AuthService {

    private static final Pattern EMAIL = Pattern.compile("^[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}$");
    private static final Pattern PHONE = Pattern.compile("^[+0-9() .\\-]{7,40}$");

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ProfileImageService images;
    private final SupervisorSetupProperties supervisorSetup;
    private final String dummyHash;

    public AuthService(
            UserRepository users,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            ProfileImageService images,
            SupervisorSetupProperties supervisorSetup
    ) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.images = images;
        this.supervisorSetup = supervisorSetup;
        this.dummyHash = passwordEncoder.encode("dummy-password");
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        UserRole role = SupervisorIdentity.matches(normalizedEmail)
                ? UserRole.SUPERVISOR
                : UserRole.RESEARCH_ASSISTANT;
        UserAccount user = createAccount(
                request.name(),
                normalizedEmail,
                request.password(),
                role,
                null,
                request.setupCode(),
                role == UserRole.SUPERVISOR ? RegistrationStatus.APPROVED : RegistrationStatus.PENDING
        );
        String token = user.getRegistrationStatus() == RegistrationStatus.APPROVED
                ? jwtService.createToken(user)
                : null;
        return new AuthResponse(token, toResponse(user));
    }

    @Transactional
    public UserResponse createResearchAssistant(String name, String email, String password, String phone) {
        UserAccount user = createAccount(
                name,
                email,
                password,
                UserRole.RESEARCH_ASSISTANT,
                phone,
                null,
                RegistrationStatus.APPROVED
        );
        return toResponse(user);
    }

    private UserAccount createAccount(
            String name,
            String email,
            String password,
            UserRole role,
            String phone,
            String setupCode,
            RegistrationStatus registrationStatus
    ) {
        String normalizedEmail = normalizeEmail(email);
        String normalizedName = Text.required(name, 150, "Name");
        if (role == UserRole.SUPERVISOR) {
            if (!SupervisorIdentity.matches(normalizedEmail)) {
                throw ApiException.forbidden("Only the designated supervisor can register as a supervisor");
            }
            verifySupervisorSetupCode(setupCode);
        } else if (SupervisorIdentity.matches(normalizedEmail)) {
            throw ApiException.forbidden("This email address is reserved for the supervisor account");
        }
        if (users.findByEmail(normalizedEmail).isPresent()) {
            throw ApiException.conflict("An account with this email already exists");
        }
        UserAccount user = new UserAccount();
        user.setName(normalizedName);
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(role);
        user.setPhone(phone == null ? null : normalizePhone(phone));
        user.setRegistrationStatus(registrationStatus);
        user.setActive(registrationStatus == RegistrationStatus.APPROVED);
        return users.save(user);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> pendingResearchAssistantRegistrations(UserAccount viewer) {
        requireSupervisor(viewer);
        return users.findByRoleAndRegistrationStatusOrderByCreatedAtAsc(
                        UserRole.RESEARCH_ASSISTANT,
                        RegistrationStatus.PENDING
                ).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public UserResponse reviewResearchAssistantRegistration(UserAccount viewer, Long registrationId, boolean approve) {
        requireSupervisor(viewer);
        UserAccount registration = users.findById(registrationId)
                .filter(user -> user.getRole() == UserRole.RESEARCH_ASSISTANT)
                .orElseThrow(() -> ApiException.notFound("Registration request not found"));
        if (registration.getRegistrationStatus() != RegistrationStatus.PENDING) {
            throw ApiException.conflict("This registration request has already been reviewed");
        }
        registration.setRegistrationStatus(approve ? RegistrationStatus.APPROVED : RegistrationStatus.REJECTED);
        registration.setActive(approve);
        return toResponse(users.save(registration));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        UserAccount user = users.findByEmail(email).orElse(null);
        if (user == null || !user.isActive() || user.getRegistrationStatus() != RegistrationStatus.APPROVED
                || (user.getRole() == UserRole.SUPERVISOR && !SupervisorIdentity.matches(user.getEmail()))) {
            passwordEncoder.matches(request.password(), dummyHash);
            throw ApiException.unauthorized("Invalid email or password");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        return new AuthResponse(jwtService.createToken(user), toResponse(user));
    }

    public UserResponse toResponse(UserAccount user) {
        return new UserResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhone(),
                user.getProfileImageUrl(),
                user.getRole(),
                user.isActive()
        );
    }

    @Transactional
    public UserResponse updateProfile(UserAccount user, UpdateProfileRequest request) {
        if (request.email() != null) {
            String email = normalizeEmail(request.email());
            if (user.getRole() == UserRole.SUPERVISOR && !SupervisorIdentity.matches(email)) {
                throw ApiException.badRequest("The supervisor email address cannot be changed");
            }
            if (user.getRole() != UserRole.SUPERVISOR && SupervisorIdentity.matches(email)) {
                throw ApiException.badRequest("This email address is reserved for the supervisor account");
            }
            if (!email.equals(user.getEmail()) && users.findByEmail(email).isPresent()) {
                throw ApiException.conflict("An account with this email already exists");
            }
            user.setEmail(email);
        }
        if (request.phone() != null) {
            user.setPhone(normalizePhone(request.phone()));
        }
        if (Boolean.TRUE.equals(request.clearProfileImage())) {
            images.deleteIfOwned(user.getProfileImageUrl());
            user.setProfileImageUrl(null);
        }
        users.save(user);
        return toResponse(user);
    }

    @Transactional
    public UserResponse updateProfilePicture(UserAccount user, MultipartFile file) {
        String previous = user.getProfileImageUrl();
        String stored = images.store(user.getId(), file);
        user.setProfileImageUrl(stored);
        users.save(user);
        images.deleteIfOwned(previous);
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listActiveByRole(UserRole role) {
        return users.findByRoleAndActiveTrueOrderByNameAsc(role).stream()
                .filter(user -> role != UserRole.SUPERVISOR || SupervisorIdentity.matches(user.getEmail()))
                .map(this::toResponse)
                .toList();
    }

    private static void requireSupervisor(UserAccount viewer) {
        if (viewer.getRole() != UserRole.SUPERVISOR) {
            throw ApiException.forbidden("Only a supervisor can review research assistant registrations");
        }
    }

    private void verifySupervisorSetupCode(String submittedCode) {
        String configuredCode = supervisorSetup.getSetupCode();
        if (configuredCode == null || configuredCode.isBlank() || configuredCode.length() < 32) {
            throw new ApiException(
                    org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                    "Supervisor setup code must be configured with at least 32 characters"
            );
        }
        if (submittedCode == null || !MessageDigest.isEqual(
                configuredCode.getBytes(StandardCharsets.UTF_8),
                submittedCode.getBytes(StandardCharsets.UTF_8)
        )) {
            throw ApiException.forbidden("Invalid supervisor setup code");
        }
    }

    private static String normalizeEmail(String email) {
        String normalized = email.trim().toLowerCase();
        if (!EMAIL.matcher(normalized).matches()) {
            throw ApiException.badRequest("Enter a valid email address");
        }
        return normalized;
    }

    private static String normalizePhone(String phone) {
        String value = Text.trimToNull(phone);
        if (value == null) {
            return null;
        }
        if (!PHONE.matcher(value).matches()) {
            throw ApiException.badRequest("Enter a valid contact number");
        }
        return value;
    }
}
