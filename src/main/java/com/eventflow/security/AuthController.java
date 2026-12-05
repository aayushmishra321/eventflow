package com.eventflow.security;

import com.eventflow.service.SubscriberService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Profile("secure")
public class AuthController {
    private final AuthService auth;
    private final SubscriberService subscribers;
    private final SocketTickets tickets;

    public AuthController(AuthService auth, SubscriberService subscribers, SocketTickets tickets) {
        this.auth = auth;
        this.subscribers = subscribers;
        this.tickets = tickets;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Registration register(@Valid @RequestBody RegistrationRequest request) {
        Account account = auth.register(request.email(), request.password(), request.role());
        return new Registration(account.id(), account.role());
    }

    @PostMapping("/login")
    public AuthService.Tokens login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return auth.login(request.email(), request.password());
    }

    @PostMapping("/refresh")
    public AuthService.Tokens refresh(@Valid @RequestBody RefreshRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return auth.rotate(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        auth.revoke(request.refreshToken());
    }

    @PostMapping("/socket-ticket")
    public SocketTicket socketTicket(Principal principal, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        subscribers.getSubscriber(principal.getName());
        return new SocketTicket(tickets.issue(principal.getName()));
    }

    public record RegistrationRequest(@NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 72) String password, @NotNull Account.Role role) {}
    public record LoginRequest(@NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password) {}
    public record RefreshRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String refreshToken) {}
    public record Registration(String id, Account.Role role) {}
    public record SocketTicket(String ticket) {}
}
