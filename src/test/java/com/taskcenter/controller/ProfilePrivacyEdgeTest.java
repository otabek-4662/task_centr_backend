package com.taskcenter.controller;
import com.jayway.jsonpath.JsonPath;
import com.taskcenter.base.SessionFixture;
import com.taskcenter.model.FocusTimer;
import com.taskcenter.model.UserPresence;
import com.taskcenter.repository.UserPresenceRepository;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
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
    @Autowired UserPresenceRepository presence;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired com.taskcenter.service.ProfileService profiles;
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
    @Test void hiddenPresenceCannotLeakThroughLegacyContactsConversationsOrOnlineList() throws Exception {
        String subject=bearer("elshod"), viewer=bearer("xusan");
        var u=users.findByName("elshod").orElseThrow();
        u.setLastSeenAt(LocalDateTime.now().minusMinutes(2));users.saveAndFlush(u);
        var p=presence.findById(u.getId()).orElseGet(()->UserPresence.builder().user(u).build());
        p.setOnline(true);p.setLastSeenAt(u.getLastSeenAt());presence.saveAndFlush(p);
        mvc.perform(post("/api/contacts").header("Authorization",viewer).contentType(MediaType.APPLICATION_JSON)
            .content("{\"usernameOrEmail\":\"elshod\"}")).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.online").value(false)).andExpect(jsonPath("$.data.lastSeenAt").doesNotExist());
        // MockMvc calls share this outer test transaction; simulate the request boundary.
        em.flush();em.clear();
        mvc.perform(post("/api/chat/direct").header("Authorization",viewer).contentType(MediaType.APPLICATION_JSON)
            .content("{\"recipientId\":\""+u.getId()+"\",\"content\":\"Privacy fixture\"}")).andExpect(status().isCreated());
        mvc.perform(get("/api/contacts").header("Authorization",viewer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].online").value(false)).andExpect(jsonPath("$.data[0].lastSeenAt").doesNotExist());
        mvc.perform(get("/api/chat/conversations").header("Authorization",viewer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].user.online").value(false)).andExpect(jsonPath("$.data[0].user.lastSeenAt").doesNotExist());
        String hidden=mvc.perform(get("/api/chat/online").header("Authorization",viewer)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(hidden,"$.data")).doesNotContain("elshod");
        String viewerId=users.findByName("xusan").orElseThrow().getId();
        assertThat(profiles.canReceiveLegacyPresence(viewerId,"elshod")).isFalse();
        mvc.perform(patch("/api/profiles/me").header("Authorization",subject).contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":{\"online\":\"ALL\",\"lastSeenAt\":\"ALL\"}}")).andExpect(status().isOk());
        mvc.perform(get("/api/contacts").header("Authorization",viewer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].online").value(true)).andExpect(jsonPath("$.data[0].lastSeenAt").exists());
        mvc.perform(get("/api/chat/conversations").header("Authorization",viewer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].user.online").value(true)).andExpect(jsonPath("$.data[0].user.lastSeenAt").exists());
        String visible=mvc.perform(get("/api/chat/online").header("Authorization",viewer)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(visible,"$.data")).contains("elshod");
        assertThat(profiles.canReceiveLegacyPresence(viewerId,"elshod")).isTrue();
        mvc.perform(patch("/api/profiles/me").header("Authorization",subject).contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":{\"name\":\"SELF\"}}")).andExpect(status().isOk());
        assertThat(profiles.canReceiveLegacyPresence(viewerId,"elshod")).isFalse();
        String hiddenName=mvc.perform(get("/api/chat/online").header("Authorization",viewer)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(hiddenName,"$.data")).doesNotContain("elshod");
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
