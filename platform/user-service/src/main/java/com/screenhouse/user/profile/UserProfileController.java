package com.screenhouse.user.profile;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users/me")
public class UserProfileController {
    private final UserProfileService profiles;
    public UserProfileController(UserProfileService profiles) { this.profiles = profiles; }

    @GetMapping
    UserProfileService.Profile get(JwtAuthenticationToken authentication) {
        return profiles.getOrProvision(userId(authentication), authentication.getToken().getClaimAsString("email"),
                authentication.getToken().getClaimAsString("name"), authentication.getToken().getClaimAsString("phone"));
    }

    @PutMapping
    UserProfileService.Profile update(JwtAuthenticationToken authentication, @Valid @RequestBody UpdateProfile request) {
        return profiles.update(userId(authentication), authentication.getToken().getClaimAsString("email"),
                authentication.getToken().getClaimAsString("name"), authentication.getToken().getClaimAsString("phone"),
                request.name(), request.phone(), request.expectedVersion());
    }

    private static UUID userId(JwtAuthenticationToken authentication) {
        try { return UUID.fromString(authentication.getToken().getSubject()); }
        catch (RuntimeException e) { throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid user subject"); }
    }

    public record UpdateProfile(@NotBlank @Size(max = 120) String name,
                                @Pattern(regexp = "^\\+?[1-9][0-9 ()-]{6,30}$") String phone,
                                @NotNull @Min(0) Long expectedVersion) { }
}
