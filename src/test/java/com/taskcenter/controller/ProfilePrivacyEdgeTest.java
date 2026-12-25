package com.taskcenter.controller;
import com.jayway.jsonpath.JsonPath;
import com.taskcenter.base.SessionFixture;
import com.taskcenter.model.FocusTimer;
import com.taskcenter.repository.FocusTimerRepository;
import com.taskcenter.repository.UserRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @Import(SessionFixture.TrialLogin.class) @AutoConfigureMockMvc
@ActiveProfiles("test") @Transactional
class ProfilePrivacyEdgeTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired FocusTimerRepository timers;
    @Autowired SessionFixture.TrialLogin login;
    String bearer(String name) throws Exception {return "Bearer "+JsonPath.<String>read(login.login(mvc,name,"password123").getContentAsString(),"$.data.token");}
    @Test void absentPublicFullNameCannotFallbackToHiddenLogin() throws Exception {
        String a=bearer("elshod"), b=bearer("xusan");
        var u=users.findByName("elshod").orElseThrow();u.setFullName(null);users.saveAndFlush(u);
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
               .content("{\"visibility\":{\"name\":\"SELF\",\"fullName\":\"ALL\"}}")).andExpect(status().isOk());
        mvc.perform(get("/api/profiles/"+u.getId()).header("Authorization",b))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.fullName").doesNotExist());
        mvc.perform(get("/api/profiles/search").param("q","@elshod").header("Authorization",b))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
    }
    @Test void focusCountRequiresFullTargetElapsedAndFinishedState() throws Exception {
        String a=bearer("elshod"), id=users.findByName("elshod").orElseThrow().getId();
        int baseline=JsonPath.read(mvc.perform(get("/api/profiles/me").header("Authorization",a)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(),"$.data.stats.focusSessions");
        LocalDateTime now=LocalDateTime.now();
        timers.save(FocusTimer.builder().userId(id).startedAt(now.minusMinutes(30)).endedAt(now.minusMinutes(29)).targetMinutes(25).isActive(false).build());
        timers.save(FocusTimer.builder().userId(id).startedAt(now.minusMinutes(50)).endedAt(now.minusMinutes(24)).targetMinutes(25).isActive(false).build());
        timers.save(FocusTimer.builder().userId(id).startedAt(now.minusMinutes(30)).endedAt(now).targetMinutes(Integer.MAX_VALUE).isActive(false).build());
        timers.saveAndFlush(FocusTimer.builder().userId(id).startedAt(now.minusMinutes(30)).targetMinutes(25).isActive(true).build());
        mvc.perform(get("/api/profiles/me").header("Authorization",a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stats.focusSessions").value(baseline+1));
    }
}
