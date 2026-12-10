package com.rams.web.dto;

import com.rams.domain.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotNull UserRole role,
            @Size(max = 256) String setupCode
    ) {
    }

    public record LoginRequest(
            @NotBlank @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password
    ) {
    }

    public record UserResponse(
            Long id,
            String name,
            String email,
            String phone,
            String profileImageUrl,
            UserRole role,
            boolean active
    ) {
    }

    public record UpdateProfileRequest(
            @Size(max = 254) String email,
            @Size(max = 40) String phone,
            Boolean clearProfileImage
    ) {
    }

    public record AuthResponse(String token, UserResponse user) {
    }
}
