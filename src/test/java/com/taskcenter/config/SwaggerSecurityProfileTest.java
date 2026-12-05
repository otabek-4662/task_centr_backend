package com.taskcenter.config;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SwaggerSecurityProfileTest {

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles({"test", "prod"})
    class ProdDefault {

        @Autowired
        private MockMvc mockMvc;

        @Test
        void deniesAnonymousSwaggerUiAndApiDocs() throws Exception {
            mockMvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/v3/api-docs/app")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles({"test", "prod"})
    @TestPropertySource(properties = "SWAGGER_ENABLED=true")
    class ProdExplicitlyEnabled {

        @Autowired
        private MockMvc mockMvc;

        @Test
        void allowsAnonymousSwaggerUiAndApiDocs() throws Exception {
            assertSwaggerIsPublic(mockMvc);
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles({"test", "dev"})
    class DevDefault {

        @Autowired
        private MockMvc mockMvc;

        @Test
        void allowsAnonymousSwaggerUiAndApiDocs() throws Exception {
            assertSwaggerIsPublic(mockMvc);
        }
    }

    private static void assertSwaggerIsPublic(MockMvc mockMvc) throws Exception {
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().isFound());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs/app")).andExpect(status().isOk());
    }
}
