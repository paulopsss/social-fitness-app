package com.fitly.app.web;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/** Sends a user who is already logged in from the login and register pages straight to the dashboard. */
public class GuestOnlyFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        if (LoginSession.isActive(req.getSession(false))) {
            ((HttpServletResponse) response).sendRedirect(Pages.DASHBOARD);
            return;
        }
        chain.doFilter(request, response);
    }
}
