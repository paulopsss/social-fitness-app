package com.fitly.app.web;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Adds browser security headers to every response. The Content Security Policy only allows
 * scripts and styles from this site, so injected markup cannot run code. The H2 console
 * (development only) needs frames and inline scripts, so it is left alone.
 */
public class SecurityHeadersFilter implements Filter {

    static final String CSP = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; "
            + "object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse res = (HttpServletResponse) response;
        if (!req.getRequestURI().startsWith("/h2-console")) {
            res.setHeader("Content-Security-Policy", CSP);
            res.setHeader("X-Content-Type-Options", "nosniff");
            res.setHeader("X-Frame-Options", "DENY");
            res.setHeader("Referrer-Policy", "same-origin");
        }
        String uri = req.getRequestURI();
        if (uri.startsWith("/api/")) {
            res.setHeader("Cache-Control", "no-store");
        } else if ("/".equals(uri) || uri.endsWith(".html")) {
            // Pages must be checked with the server on every visit. Otherwise the browser can
            // show a cached login page to a logged-in user and skip the redirect that
            // GuestOnlyFilter or SessionAuthFilter would send.
            res.setHeader("Cache-Control", "no-cache");
        }
        chain.doFilter(request, response);
    }
}
