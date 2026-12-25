package com.taskcenter.controller;
import com.jayway.jsonpath.JsonPath;
import com.taskcenter.base.SessionFixture;
import com.taskcenter.repository.UserRepository;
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
class ProfileDirectoryPrivacyTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired com.taskcenter.service.ProfileService profiles;
    @Autowired SessionFixture.TrialLogin login;
    String bearer(String name) throws Exception {return "Bearer "+JsonPath.<String>read(login.login(mvc,name,"password123").getContentAsString(),"$.data.token");}
    @Test void legacyDirectoryDoesNotMatchHiddenLoginOrFallbackFromNullName() throws Exception {
        String a=bearer("elshod"), b=bearer("xusan");
        var u=users.findByName("elshod").orElseThrow();
        mvc.perform(post("/api/contacts").header("Authorization",b).contentType(MediaType.APPLICATION_JSON)
           .content("{\"usernameOrEmail\":\"elshod\"}")).andExpect(status().isOk());
        u.setFullName(null);users.saveAndFlush(u);em.clear(); // separate HTTP-request persistence context
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":{\"name\":\"SELF\",\"fullName\":\"ALL\"}}")).andExpect(status().isOk());
        mvc.perform(get("/api/chat/users/search").param("query","@elshod").header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
        mvc.perform(get("/api/chat/users").header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[?(@.id == '"+u.getId()+"')]").isEmpty());
        mvc.perform(get("/api/contacts").header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data[?(@.id == '"+u.getId()+"')]").isNotEmpty());
    }
    @Test void legacySearchReturnsVisiblePublicNameAndNotPrivateLoginOrPresence() throws Exception {
        String a=bearer("elshod"), b=bearer("xusan");
        var u=users.findByName("elshod").orElseThrow();u.setFullName("Public Display");users.saveAndFlush(u);
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":{\"name\":\"SELF\",\"fullName\":\"ALL\",\"online\":\"SELF\",\"lastSeenAt\":\"SELF\"}}")).andExpect(status().isOk());
        mvc.perform(get("/api/chat/users/search").param("query","Public Display").header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].fullName").value("Public Display"))
            .andExpect(jsonPath("$.data.content[0].name").value(""))
            .andExpect(jsonPath("$.data.content[0].online").value(false))
            .andExpect(jsonPath("$.data.content[0].lastSeenAt").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].email").doesNotExist());
        mvc.perform(get("/api/profiles/search").param("q","Public Display").header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].fullName").value("Public Display"))
            .andExpect(jsonPath("$.data.content[0].name").doesNotExist());
    }
    @Test void pinnedAchievementVisibilityGuardHonorsOwnerAndVisitorPolicy() throws Exception {
        String a=bearer("elshod"), aid=users.findByName("elshod").orElseThrow().getId();
        String bid=users.findByName("xusan").orElseThrow().getId();
        org.junit.jupiter.api.Assertions.assertTrue(profiles.canView(aid,aid,"achievements"));
        org.junit.jupiter.api.Assertions.assertFalse(profiles.canView(bid,aid,"achievements"));
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":{\"achievements\":\"ALL\"}}")).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertTrue(profiles.canView(bid,aid,"achievements"));
        mvc.perform(put("/api/chat/blocks/"+bid).header("Authorization",a)).andExpect(status().isOk());
        org.junit.jupiter.api.Assertions.assertThrows(com.taskcenter.exception.ResourceNotFoundException.class,
            ()->profiles.canView(bid,aid,"achievements"));
    }
}
