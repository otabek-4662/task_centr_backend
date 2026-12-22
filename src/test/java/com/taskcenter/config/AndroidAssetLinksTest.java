package com.taskcenter.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AndroidAssetLinksTest {
    private static final String PATH = "/.well-known/assetlinks.json";
    private static final String FINGERPRINT =
            "24:CB:48:CD:E1:31:9C:40:1A:13:65:B4:00:76:64:9E:DB:9D:76:53:4C:22:63:90:F3:60:1E:69:91:EF:89:40";

    @Autowired
    MockMvc mvc;

    @Test
    void assetLinksIsPublicJsonForOwnerSignedApplicationOnly() throws Exception {
        mvc.perform(get(PATH))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].relation.length()").value(1))
                .andExpect(jsonPath("$[0].relation[0]").value("delegate_permission/common.handle_all_urls"))
                .andExpect(jsonPath("$[0].target.namespace").value("android_app"))
                .andExpect(jsonPath("$[0].target.package_name").value("uz.choylashamiz.app"))
                .andExpect(jsonPath("$[0].target.sha256_cert_fingerprints.length()").value(1))
                .andExpect(jsonPath("$[0].target.sha256_cert_fingerprints[0]").value(FINGERPRINT));
    }

    @Test
    void headCanVerifyTheSamePublicResource() throws Exception {
        mvc.perform(head(PATH))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().doesNotExist("Location"));
    }

    @Test
    void unrelatedWellKnownPathsAndWritesRemainProtected() throws Exception {
        mvc.perform(get("/.well-known/other.json")).andExpect(status().isUnauthorized());
        mvc.perform(head("/.well-known/other.json")).andExpect(status().isUnauthorized());
        mvc.perform(get(PATH + "/extra")).andExpect(status().isUnauthorized());
        mvc.perform(post(PATH)).andExpect(status().isUnauthorized());
    }
}
