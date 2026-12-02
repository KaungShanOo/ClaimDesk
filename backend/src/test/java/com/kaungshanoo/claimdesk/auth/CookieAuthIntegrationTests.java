package com.kaungshanoo.claimdesk.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kaungshanoo.claimdesk.ApiTestSupport;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class CookieAuthIntegrationTests extends ApiTestSupport {

    private static final String CLAIM = """
            {"type": "AUTO", "incidentDate": "2026-01-01",
             "description": "Rear-ended at a red light, bumper damaged", "amountClaimed": 100}
            """;

    @Test
    void loginSetsAnHttpOnlyCookieScopedToTheApi() throws Exception {
        String setCookie = login(DEMO_ADJUSTER, DEMO_PASSWORD)
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader("Set-Cookie");

        assertThat(setCookie)
                .startsWith(SessionCookie.NAME + "=ey")
                .contains("Path=/api", "Max-Age=3600", "Secure", "HttpOnly", "SameSite=Strict");
    }

    @Test
    void theCookieAloneSignsTheBrowserIn() throws Exception {
        mvc.perform(get("/api/auth/me").cookie(sessionCookie()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(DEMO_ADJUSTER));
    }

    @Test
    void changesWithTheCookieAlsoNeedTheCsrfHeader() throws Exception {
        Cookie customer = new Cookie(SessionCookie.NAME, newCustomerToken());

        // What a forged cross-site form would send: the cookie, but no custom header
        mvc.perform(post("/api/claims").cookie(customer).contentType(MediaType.APPLICATION_JSON).content(CLAIM))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/claims").cookie(customer).header("X-Requested-With", "XMLHttpRequest")
                        .contentType(MediaType.APPLICATION_JSON).content(CLAIM))
                .andExpect(status().isCreated());
    }

    @Test
    void theBearerHeaderStillWorksWithoutTheCsrfHeader() throws Exception {
        postJson("/api/claims", CLAIM, newCustomerToken()).andExpect(status().isCreated());
    }

    @Test
    void logoutDeletesTheCookie() throws Exception {
        String setCookie = mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isNoContent())
                .andReturn().getResponse().getHeader("Set-Cookie");

        assertThat(setCookie).startsWith(SessionCookie.NAME + "=;").contains("Max-Age=0", "Path=/api");
    }

    private Cookie sessionCookie() throws Exception {
        return new Cookie(SessionCookie.NAME, adjusterToken());
    }
}
