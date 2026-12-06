package com.photogallery.backend.admin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SuspensionFilterTest {
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void suspendedExistingSessionIsInvalidated() throws Exception {
        var service=mock(AccountStatusService.class);
        when(service.suspended("alice")).thenReturn(true);
        var request=new MockHttpServletRequest(); var session=request.getSession();
        var response=new MockHttpServletResponse(); var chain=new MockFilterChain();
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("alice","",java.util.List.of()));
        new SuspensionFilter(service).doFilter(request,response,chain);
        assertEquals(403,response.getStatus());
        assertTrue(((org.springframework.mock.web.MockHttpSession)session).isInvalid());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNull(chain.getRequest());
    }
}
