package com.taskcenter.controller;

import com.jayway.jsonpath.JsonPath;
import com.taskcenter.base.SessionFixture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Import(SessionFixture.TrialLogin.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UserControllerTasksEndpointTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SessionFixture.TrialLogin trialLogin;

    private String tokenFor(String name) throws Exception {
        var response = trialLogin.login(mvc, name, "password123");
        return JsonPath.read(response.getContentAsString(), "$.data.token");
    }

    private String bearer(String name) throws Exception {
        return "Bearer " + tokenFor(name);
    }

    @Test
    void getMyTasks_ReturnsPaginatedAssignedTasks() throws Exception {
        mvc.perform(get("/api/users/me/tasks")
                        .header("Authorization", bearer("xusan"))
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content").isArray());
    }

    @Test
    void getMyTasks_Unauthenticated_ReturnsUnauthorized() throws Exception {
        mvc.perform(get("/api/users/me/tasks"))
                .andExpect(status().isUnauthorized());
    }
}
