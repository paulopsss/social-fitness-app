package com.fitly.app.config;

import com.fitly.app.web.GuestOnlyFilter;
import com.fitly.app.web.Pages;
import com.fitly.app.web.SecurityHeadersFilter;
import com.fitly.app.web.SessionAuthFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers the servlet filters: security headers everywhere, login checks on the pages. */
@Configuration
public class SecurityConfig {

    /**
     * Add every page that requires login to this list.
     * Public pages (index, Login_page, Register_page) stay out of it.
     */
    @Bean
    public FilterRegistrationBean<SessionAuthFilter> sessionAuthFilter() {
        FilterRegistrationBean<SessionAuthFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new SessionAuthFilter());
        registration.addUrlPatterns(Pages.DASHBOARD);
        return registration;
    }

    /** Logged in users skip the login and register pages. */
    @Bean
    public FilterRegistrationBean<GuestOnlyFilter> guestOnlyFilter() {
        FilterRegistrationBean<GuestOnlyFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new GuestOnlyFilter());
        registration.addUrlPatterns(Pages.LOGIN, Pages.REGISTER);
        return registration;
    }

    /** Browser security headers on every response. */
    @Bean
    public FilterRegistrationBean<SecurityHeadersFilter> securityHeadersFilter() {
        FilterRegistrationBean<SecurityHeadersFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new SecurityHeadersFilter());
        registration.addUrlPatterns("/*");
        registration.setOrder(0);
        return registration;
    }
}
