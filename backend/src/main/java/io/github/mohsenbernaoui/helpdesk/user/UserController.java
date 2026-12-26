package io.github.mohsenbernaoui.helpdesk.user;

import io.github.mohsenbernaoui.helpdesk.config.SecurityConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class UserController {

    record LoginRequest(@NotBlank @Size(max = 50) String username, @NotBlank @Size(max = 100) String password) {
    }

    record LoginResponse(String token, Instant expiresAt, UserViews.Me user) {
    }

    record Availability(@NotNull Boolean available) {
    }

    private final AuthenticationManager authentication;
    private final UserRepository users;
    private final JwtEncoder encoder;
    private final Clock clock;
    private final Duration ttl;

    UserController(AuthenticationManager authentication, UserRepository users, JwtEncoder encoder, Clock clock,
            @Value("${helpdesk.jwt.ttl}") Duration ttl) {
        this.authentication = authentication;
        this.users = users;
        this.encoder = encoder;
        this.clock = clock;
        this.ttl = ttl;
    }

    @PostMapping("/api/auth/login")
    @Transactional(readOnly = true)
    LoginResponse login(@Valid @RequestBody LoginRequest request) {
        authentication.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()));
        UserAccount user = users.findByUsername(request.username()).orElseThrow();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(ttl);
        var claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.ISSUER)
                .subject(user.getUsername())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("role", user.getRole().name())
                .claim("name", user.getDisplayName())
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, expiresAt, UserViews.Me.of(user));
    }

    @GetMapping("/api/me")
    @Transactional(readOnly = true)
    UserViews.Me me(@AuthenticationPrincipal Jwt jwt) {
        return UserViews.Me.of(users.findByUsername(jwt.getSubject()).orElseThrow());
    }

    @PutMapping("/api/me/availability")
    @Transactional
    UserViews.Me availability(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Availability request) {
        UserAccount user = users.findByUsername(jwt.getSubject()).orElseThrow();
        user.setAvailable(request.available());
        return UserViews.Me.of(user);
    }

    @GetMapping("/api/users/agents")
    @Transactional(readOnly = true)
    List<UserViews.Agent> agents() {
        return users.findByTeamIsNotNullOrderByDisplayName().stream()
                .map(u -> new UserViews.Agent(u.getId(), u.getDisplayName(), u.getTeam().getId(), u.isAvailable()))
                .toList();
    }
}
