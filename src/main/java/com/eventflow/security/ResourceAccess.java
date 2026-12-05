package com.eventflow.security;

import com.eventflow.exception.TopicNotFoundException;
import com.eventflow.repository.TopicRepository;
import java.security.Principal;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ResourceAccess {
    private final ObjectProvider<AuthStore> accounts;
    private final TopicRepository topics;

    public ResourceAccess(ObjectProvider<AuthStore> accounts, TopicRepository topics) {
        this.accounts = accounts;
        this.topics = topics;
    }

    public void requireSubscriber(Principal principal, String subscriberId) {
        if (accounts.getIfAvailable() != null && !isAdmin(principal) && !identity(principal).equals(subscriberId)) {
            throw forbidden();
        }
    }

    public void requireTopicOwner(Principal principal, String topicId) {
        if (accounts.getIfAvailable() == null || isAdmin(principal)) {
            return;
        }
        var topic = topics.findById(topicId).orElseThrow(() -> new TopicNotFoundException(topicId));
        if (!identity(principal).equals(topic.getOwnerId())) {
            throw forbidden();
        }
    }

    public Account account(Principal principal) {
        AuthStore store = accounts.getIfAvailable();
        return store == null ? null : store.findById(identity(principal)).orElseThrow(ResourceAccess::forbidden);
    }

    public String owner(Principal principal) {
        return accounts.getIfAvailable() == null ? null : identity(principal);
    }

    private String identity(Principal principal) {
        if (principal == null) {
            throw forbidden();
        }
        return principal.getName();
    }

    private boolean isAdmin(Principal principal) {
        return principal instanceof Authentication authentication && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Resource is outside the authenticated account's scope");
    }
}
