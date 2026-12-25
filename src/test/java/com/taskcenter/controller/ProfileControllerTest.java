package com.taskcenter.controller;
import com.jayway.jsonpath.JsonPath;
import com.taskcenter.base.SessionFixture;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.util.AppTime;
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
class ProfileControllerTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired SessionFixture.TrialLogin login;
    String bearer(String name) throws Exception {return "Bearer "+JsonPath.<String>read(login.login(mvc,name,"password123").getContentAsString(),"$.data.token");}
    String id(String name){return users.findByName(name).orElseThrow().getId();}
    @Test void ownerAndVisitorScopesExcludeSecretsAndHiddenFields() throws Exception {
        String a=bearer("elshod"), b=bearer("xusan"), id=id("elshod");
        mvc.perform(get("/api/profiles/"+id)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content("{\"bio\":\"private bio\",\"city\":\"Toshkent\",\"visibility\":{\"bio\":\"SELF\",\"city\":\"ALL\"}}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.bio").value("private bio"))
            .andExpect(jsonPath("$.data.visibility.bio").value("SELF")).andExpect(jsonPath("$.data.stats.assigned").isNumber());
        mvc.perform(get("/api/profiles/"+id).header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.bio").doesNotExist()).andExpect(jsonPath("$.data.city").value("Toshkent"))
            .andExpect(jsonPath("$.data.email").doesNotExist()).andExpect(jsonPath("$.data.telegramChatId").doesNotExist())
            .andExpect(jsonPath("$.data.visibility").doesNotExist()).andExpect(jsonPath("$.data.stats").doesNotExist());
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON).content("{\"links\":[\"javascript:alert(1)\"]}")).andExpect(status().isBadRequest());
    }
    @Test void privateIdentitySearchAndBlockAreEnforcedAtSource() throws Exception {
        String a=bearer("elshod"), b=bearer("xusan"), id=id("elshod");
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content("{\"visibility\":{\"name\":\"SELF\",\"fullName\":\"SELF\"}}"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/profiles/search").param("q","elshod").header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
        mvc.perform(get("/api/profiles/"+id).header("Authorization",b))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").doesNotExist()).andExpect(jsonPath("$.data.fullName").doesNotExist());
        mvc.perform(put("/api/chat/blocks/"+id).header("Authorization",b)).andExpect(status().isOk());
        mvc.perform(get("/api/profiles/"+id).header("Authorization",b)).andExpect(status().isNotFound());
        mvc.perform(get("/api/profiles/"+id("xusan")).header("Authorization",a)).andExpect(status().isNotFound());
        mvc.perform(put("/api/profiles/"+id+"/follow").header("Authorization",b)).andExpect(status().isNotFound());
    }
    @Test void socialActionsAreIndependentAndOnlyOwnerContactsGrantVisibility() throws Exception {
        String a=bearer("elshod"), b=bearer("xusan"), aid=id("elshod"), bid=id("xusan");
        mvc.perform(patch("/api/profiles/me").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content("{\"bio\":\"contact bio\",\"visibility\":{\"bio\":\"CONTACTS\"}}")).andExpect(status().isOk());
        mvc.perform(put("/api/profiles/"+aid+"/contact").header("Authorization",b)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.relations.contact").value(true)).andExpect(jsonPath("$.data.bio").doesNotExist());
        mvc.perform(put("/api/profiles/"+aid+"/follow").header("Authorization",b)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.relations.following").value(true)).andExpect(jsonPath("$.data.bio").doesNotExist());
        mvc.perform(put("/api/profiles/"+aid+"/follow").header("Authorization",b)).andExpect(status().isOk());
        mvc.perform(post("/api/profiles/"+aid+"/friend-request/request").header("Authorization",b)).andExpect(status().isOk()).andExpect(jsonPath("$.data.relations.friendship").value("OUTGOING"));
        mvc.perform(post("/api/profiles/"+aid+"/friend-request/accept").header("Authorization",b)).andExpect(status().isConflict());
        mvc.perform(post("/api/profiles/"+bid+"/friend-request/accept").header("Authorization",a)).andExpect(status().isOk()).andExpect(jsonPath("$.data.relations.friendship").value("ACCEPTED"));
        mvc.perform(get("/api/profiles/"+aid).header("Authorization",b)).andExpect(status().isOk()).andExpect(jsonPath("$.data.bio").value("contact bio"));
        mvc.perform(post("/api/profiles/"+aid+"/friend-request/remove").header("Authorization",b)).andExpect(status().isOk()).andExpect(jsonPath("$.data.relations.friendship").value("NONE"));
    }
    @Test void statusAudienceAndExpiryAreServerEnforced() throws Exception {
        String a=bearer("elshod"), b=bearer("xusan"), aid=id("elshod");
        mvc.perform(put("/api/profiles/me/status").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content("{\"emoji\":\"☕\",\"text\":\"Fokus\",\"busy\":true,\"audience\":\"SELF\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.data.status.busy").value(true));
        mvc.perform(get("/api/profiles/"+aid).header("Authorization",b)).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").doesNotExist());
        mvc.perform(put("/api/profiles/me/status").header("Authorization",a).contentType(MediaType.APPLICATION_JSON)
            .content("{\"text\":\"old\",\"expiresAt\":\"2000-01-01T00:00:00Z\",\"audience\":\"ALL\"}")).andExpect(status().isBadRequest());
        mvc.perform(delete("/api/profiles/me/status").header("Authorization",a)).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").doesNotExist());
    }
}
