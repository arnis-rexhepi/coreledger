package dev.coreledger.ledger.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Works out the real client IP once per request. Anyone can send an X-Forwarded-For header, so it
 * is only believed when the request also carries the secret shared with our own web app. Otherwise
 * the address of the direct connection is used. Rate limits and the audit log rely on this.
 */
public class ClientAddressFilter extends OncePerRequestFilter {

    static final String CLIENT_IP_ATTRIBUTE = ClientAddressFilter.class.getName() + ".clientIp";
    static final String PROXY_SECRET_HEADER = "X-Proxy-Secret";

    private final byte[] proxySecret;

    public ClientAddressFilter(String proxySecret) {
        this.proxySecret = proxySecret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = request.getRemoteAddr();
        if (forwarded != null && !forwarded.isBlank() && fromTrustedProxy(request)) {
            // The first entry is the browser; later entries are proxies the request passed through.
            ip = forwarded.split(",")[0].trim();
        }
        request.setAttribute(CLIENT_IP_ATTRIBUTE, ip);
        chain.doFilter(request, response);
    }

    private boolean fromTrustedProxy(HttpServletRequest request) {
        if (proxySecret.length == 0) {
            return false;
        }
        String sent = request.getHeader(PROXY_SECRET_HEADER);
        return sent != null && MessageDigest.isEqual(proxySecret, sent.getBytes(StandardCharsets.UTF_8));
    }
}
