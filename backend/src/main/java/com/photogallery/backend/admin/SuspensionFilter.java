package com.photogallery.backend.admin;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Explicitly install in the Spring Security filter chain after loading the security context. */
public class SuspensionFilter extends OncePerRequestFilter {
    private final AccountStatusService status;
    public SuspensionFilter(AccountStatusService status) { this.status=status; }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws ServletException,IOException {
        Authentication auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth!=null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken) && status.suspended(auth.getName())) {
            if(req.getSession(false)!=null) req.getSession(false).invalidate();
            SecurityContextHolder.clearContext(); res.sendError(HttpServletResponse.SC_FORBIDDEN,"Account suspended"); return;
        }
        chain.doFilter(req,res);
    }
}
