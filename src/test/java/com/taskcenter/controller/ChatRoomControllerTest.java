package com.taskcenter.controller;

import com.jayway.jsonpath.JsonPath;
import com.taskcenter.base.SessionFixture;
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
class ChatRoomControllerTest {
    @Autowired MockMvc mvc;
    @Autowired SessionFixture.TrialLogin login;
    private String bearer(String name) throws Exception {
        return "Bearer "+JsonPath.<String>read(login.login(mvc,name,"password123").getContentAsString(),"$.data.token");
    }
    @Test void publicGroupLifecycleAndNoAnonymousAccess() throws Exception {
        String owner=bearer("elshod"), peer=bearer("xusan");
        mvc.perform(get("/api/chat/rooms/groups/discover")).andExpect(status().isUnauthorized());
        String data=mvc.perform(post("/api/chat/rooms/groups").header("Authorization",owner)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                  {"title":"Design","description":"Room","publicGroup":true,"approvalRequired":false,"fullHistory":false,
                   "memberWrite":true,"memberFiles":true,"memberReactions":true}
                """)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id=JsonPath.read(data,"$.data.id");
        mvc.perform(get("/api/chat/rooms/groups/"+id+"/members").header("Authorization",peer))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/chat/rooms/groups/"+id+"/join").header("Authorization",peer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value("ACTIVE"));
        mvc.perform(get("/api/chat/rooms/groups/"+id+"/members").header("Authorization",peer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].email").doesNotExist());
        mvc.perform(put("/api/chat/rooms/groups/"+id).header("Authorization",peer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Forbidden\"}"))
                .andExpect(status().isForbidden());
    }

    @Test void groupMessageEndpointIsScopedWhileLegacyCannotAccess() throws Exception {
        String owner=bearer("elshod"),peer=bearer("xusan");
        String group=mvc.perform(post("/api/chat/rooms/groups").header("Authorization",owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Message group\",\"publicGroup\":true,\"fullHistory\":true,\"memberWrite\":true}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id=JsonPath.read(group,"$.data.id");
        String endpoint="/api/chat/rooms/GROUP/"+id+"/messages";
        mvc.perform(get(endpoint).header("Authorization",peer)).andExpect(status().isForbidden());
        String result=mvc.perform(post(endpoint).header("Authorization",owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"room-only\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String message=JsonPath.read(result,"$.data.id");
        mvc.perform(get("/api/chat/public").header("Authorization",peer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.content == 'room-only')]").isEmpty());
        mvc.perform(put("/api/chat/messages/"+message).header("Authorization",owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"outside\"}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/chat/rooms/groups/"+id+"/join").header("Authorization",peer)).andExpect(status().isOk());
        mvc.perform(get(endpoint).header("Authorization",peer)).andExpect(status().isOk()).andExpect(jsonPath("$.data.content[0].content").value("room-only"));
    }

    @Test void paginatedPeopleSearchUsesLoginAndNeverReturnsEmail() throws Exception {
        String owner=bearer("elshod");
        mvc.perform(get("/api/chat/users/search").param("query","@xusan").param("size","1").header("Authorization",owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].name").value("xusan"))
            .andExpect(jsonPath("$.data.content[0].email").doesNotExist());
        mvc.perform(get("/api/chat/users/search").param("query","%").header("Authorization",owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.content.length()").value(0));
    }
    @Test void publicModerationCapabilityUsesAuthenticatedAuthorityNotUserRole() throws Exception {
        mvc.perform(get("/api/chat/capabilities")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/chat/capabilities").header("Authorization",bearer("elshod")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.canModeratePublic").value(false));
        mvc.perform(get("/api/chat/capabilities").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("ordinary-admin").roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.canModeratePublic").value(false));
        mvc.perform(get("/api/chat/capabilities").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("authorized-admin").roles("SUPER_ADMIN")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.canModeratePublic").value(true));
    }
    @Test void pointReadUsesRoomMembershipAndHistoryCutoff() throws Exception {
        String owner=bearer("elshod"),peer=bearer("xusan");
        String group=JsonPath.read(mvc.perform(post("/api/chat/rooms/groups").header("Authorization",owner)
            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Point history\",\"publicGroup\":true,\"fullHistory\":false,\"memberWrite\":true}"))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),"$.data.id");
        String endpoint="/api/chat/rooms/GROUP/"+group+"/messages";
        String before=JsonPath.read(mvc.perform(post(endpoint).header("Authorization",owner).contentType(MediaType.APPLICATION_JSON)
            .content("{\"content\":\"old fixture\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),"$.data.id");
        mvc.perform(get(endpoint+"/"+before).header("Authorization",owner)).andExpect(status().isOk());
        mvc.perform(get(endpoint+"/"+before).header("Authorization",peer)).andExpect(status().isForbidden());
        mvc.perform(post("/api/chat/rooms/groups/"+group+"/join").header("Authorization",peer)).andExpect(status().isOk());
        mvc.perform(get(endpoint+"/"+before).header("Authorization",peer)).andExpect(status().isForbidden());
        String after=JsonPath.read(mvc.perform(post(endpoint).header("Authorization",owner).contentType(MediaType.APPLICATION_JSON)
            .content("{\"content\":\"new fixture\",\"replyToId\":\""+before+"\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(),"$.data.id");
        mvc.perform(get(endpoint+"/"+after).header("Authorization",peer)).andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("new fixture")).andExpect(jsonPath("$.data.replyTo").doesNotExist());
        mvc.perform(delete(endpoint+"/"+after).header("Authorization",owner)).andExpect(status().isOk());
        mvc.perform(get(endpoint+"/"+after).header("Authorization",peer)).andExpect(status().isForbidden());
    }
}
