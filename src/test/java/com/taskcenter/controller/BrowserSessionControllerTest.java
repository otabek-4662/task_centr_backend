package com.taskcenter.controller;

import com.taskcenter.dto.TokenRefreshResponse;
import com.taskcenter.security.JwtTokenProvider;
import com.taskcenter.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class BrowserSessionControllerTest {
    private final AuthService auth = mock(AuthService.class);
    private final JwtTokenProvider jwt = mock(JwtTokenProvider.class);
    private final BrowserSessionController browser = new BrowserSessionController(auth, jwt);

    private MockHttpServletRequest request(String origin) {
        var request = new MockHttpServletRequest("POST", "/api/auth/browser/resume");
        request.setScheme("https");
        request.setServerPort(443);
        request.setServerName("app.example");
        request.addHeader("Origin", origin);
        request.addHeader("X-TC-Browser", "1");
        return request;
    }

    @Test
    void refuseForeignOriginBeforeTouchingRefreshToken() {
        assertThatThrownBy(() -> browser.logout(request("https://other.example"), "secret"))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(auth);
    }

    @Test
    void rotatesOnlyWhenExpiredAndClearsBothCookiesOnLogout() {
        when(jwt.validateToken("valid")).thenReturn(true);
        var request = request("https://app.example");
        browser.resume(request, "valid", "secret");
        verifyNoInteractions(auth);
        when(auth.refresh(any())).thenReturn(new TokenRefreshResponse("signed", "rotated"));
        when(jwt.browserAccess("signed")).thenReturn("short");
        var result = browser.resume(request, null, "secret");
        assertThat(result.getBody().getData().token()).isEqualTo("short");
        assertThat(result.getHeaders().get("Set-Cookie")).hasSize(2)
                .allSatisfy(c -> assertThat(c).contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/auth/browser"));
        assertThat(browser.logout(request, "rotated").getHeaders().get("Set-Cookie"))
                .hasSize(2).allSatisfy(c -> assertThat(c).contains("Max-Age=0"));
        verify(auth).logout("rotated");
    }
}
