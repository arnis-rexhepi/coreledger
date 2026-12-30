package dev.coreledger.ledger.common.web;

import dev.coreledger.ledger.config.CoreLedgerProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.ForwardedHeaderFilter;

/**
 * Registers the request filters that must run before everything else, in a fixed order: first the
 * client IP is worked out from the raw headers, then the proxy's scheme and host headers are applied
 * (so links in the API docs use https behind a hosting provider's proxy).
 */
@Configuration(proxyBeanMethods = false)
class WebFilterConfig {

    @Bean
    FilterRegistrationBean<ClientAddressFilter> clientAddressFilter(CoreLedgerProperties properties) {
        FilterRegistrationBean<ClientAddressFilter> registration = new FilterRegistrationBean<>(
                new ClientAddressFilter(properties.security().proxySecret()));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    @Bean
    FilterRegistrationBean<ForwardedHeaderFilter> forwardedHeaderFilter() {
        // Hosting providers send the "X-Forwarded-*" headers rather than the standard "Forwarded" one.
        FilterRegistrationBean<ForwardedHeaderFilter> registration =
                new FilterRegistrationBean<>(new ForwardedHeaderFilter(false));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        return registration;
    }
}
