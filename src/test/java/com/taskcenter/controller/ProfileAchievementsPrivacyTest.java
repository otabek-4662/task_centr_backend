package com.taskcenter.controller;

import com.jayway.jsonpath.JsonPath;
import com.taskcenter.base.SessionFixture;
import com.taskcenter.model.XpAchievementRule;
import com.taskcenter.model.XpUserAchievement;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.util.AppTime;
import jakarta.persistence.EntityManager;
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
class ProfileAchievementsPrivacyTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired SessionFixture.TrialLogin login;
    @Autowired EntityManager em;
    String bearer(String name) throws Exception {
        return "Bearer "+JsonPath.<String>read(login.login(mvc,name,"password123").getContentAsString(),"$.data.token");
    }
    void award(String user,String code,Integer pin) {
        em.persist(XpAchievementRule.builder().code(code).name(code).focusSessions(1).actorId(user).reason("fixture").createdAt(AppTime.nowUtc()).build());
        em.persist(XpUserAchievement.builder().id(java.util.UUID.randomUUID().toString()).userId(user).code(code)
            .name(code).earnedAt(AppTime.nowUtc()).pinnedPosition(pin).build());
    }
    @Test void visitorReadsOnlyAllowedPinnedBadgesNeverPrivateXp() throws Exception {
        String a=bearer("elshod"), b=bearer("xusan");
        String owner=users.findByName("elshod").orElseThrow().getId();
        String peer=users.findByName("xusan").orElseThrow().getId();
        award(owner,"visible-test",1);award(owner,"unpinned-test",null);em.flush();
        String url="/api/profiles/"+owner+"/achievements";
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header("Authorization",b)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
          .content("{\"visibility\":{\"achievements\":\"ALL\",\"xp\":\"SELF\"}}")).andExpect(status().isOk());
        mvc.perform(get(url).header("Authorization",b)).andExpect(status().isOk())
          .andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].code").value("visible-test"))
          .andExpect(jsonPath("$.data[0].pinnedPosition").value(1)).andExpect(jsonPath("$.data[0].amount").doesNotExist())
          .andExpect(jsonPath("$.data[0].actorId").doesNotExist()).andExpect(jsonPath("$.data[0].lifetimeXp").doesNotExist());
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
          .content("{\"visibility\":{\"achievements\":\"CONTACTS\"}}")).andExpect(status().isOk());
        mvc.perform(get(url).header("Authorization",b)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(put("/api/profiles/"+peer+"/contact").header("Authorization",a)).andExpect(status().isOk());
        mvc.perform(get(url).header("Authorization",b)).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(put("/api/chat/blocks/"+peer).header("Authorization",a)).andExpect(status().isOk());
        mvc.perform(get(url).header("Authorization",b)).andExpect(status().isNotFound());
    }
}
