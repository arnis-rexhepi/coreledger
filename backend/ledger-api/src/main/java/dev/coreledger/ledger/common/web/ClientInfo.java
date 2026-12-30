package dev.coreledger.ledger.common.web;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** The browser behind the current request: its IP address and user agent, as far as we can trust them. */
public final class ClientInfo {

    private static final int MAX_USER_AGENT_LENGTH = 300;

    private ClientInfo() {}

    /** The client's IP address, or null outside a web request (background jobs). */
    public static @Nullable String ip() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        Object resolved = request.getAttribute(ClientAddressFilter.CLIENT_IP_ATTRIBUTE);
        return resolved instanceof String ip ? ip : request.getRemoteAddr();
    }

    /** The browser's user agent, shortened, or null if there is none. */
    public static @Nullable String userAgent() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        String agent = request.getHeader("User-Agent");
        if (agent == null || agent.isBlank()) {
            return null;
        }
        return agent.length() > MAX_USER_AGENT_LENGTH ? agent.substring(0, MAX_USER_AGENT_LENGTH) : agent;
    }

    private static @Nullable HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest()
                : null;
    }
}
