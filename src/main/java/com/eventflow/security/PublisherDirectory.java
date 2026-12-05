package com.eventflow.security;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/publishers")
@Profile("secure")
public class PublisherDirectory {
    private final AuthStore accounts;

    public PublisherDirectory(AuthStore accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public List<PublisherResponse> list(@RequestParam(defaultValue = "0") @Min(0) int offset,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        return accounts.findPublishers(offset, limit).stream()
                .map(account -> new PublisherResponse(account.id(), account.email())).toList();
    }

    public record PublisherResponse(String id, String email) {}
}
