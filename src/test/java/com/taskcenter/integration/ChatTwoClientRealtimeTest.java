package com.taskcenter.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.security.JwtTokenProvider;
import com.taskcenter.util.AppTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Two independently authenticated HTTP/STOMP clients against an actual local server. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "app.seed.enabled=false", "telegram.bot.enabled=false", "app.cors.allowed-origins=http://localhost"
})
@ActiveProfiles("test")
@DirtiesContext
class ChatTwoClientRealtimeTest {
    @LocalServerPort int port;
    @Autowired UserRepository users;
    @Autowired JwtTokenProvider jwt;
    @Autowired TestRestTemplate http;
    @Autowired SimpUserRegistry registry;
    @Autowired com.taskcenter.service.ProfileService profiles;
    @Autowired com.taskcenter.service.ChatService chat;
    @Autowired com.taskcenter.service.ChatBlockService blocks;

    private record Actor(String id, String token) {}
    private Actor actor(String name) {
        User user=users.saveAndFlush(User.builder().name(name+"-"+UUID.randomUUID()).password("synthetic")
            .authTrialExpiresAt(AppTime.nowUtc().plusDays(1)).role(User.Role.USER).build());
        return new Actor(user.getId(),jwt.generateTokenFromUser(user));
    }
    private ResponseEntity<JsonNode> call(Actor actor,HttpMethod method,String path,Object body) {
        HttpHeaders headers=new HttpHeaders();
        headers.setBearerAuth(actor.token());
        if(body!=null) headers.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(path,method,new HttpEntity<>(body,headers),JsonNode.class);
    }
    private JsonNode ok(Actor actor,HttpMethod method,String path,Object body) {
        var result=call(actor,method,path,body);
        assertThat(result.getStatusCode().is2xxSuccessful()).as("%s %s: %s",method,path,result.getBody()).isTrue();
        return result.getBody().path("data");
    }
    private StompSession connect(WebSocketStompClient client,Actor actor) throws Exception {
        var connect=new StompHeaders();connect.add("Authorization","Bearer "+actor.token());
        var headers=new WebSocketHttpHeaders();headers.setOrigin("http://localhost");
        return client.connectAsync("ws://127.0.0.1:"+port+"/ws",headers,connect,new StompSessionHandlerAdapter(){}).get(10,TimeUnit.SECONDS);
    }
    private LinkedBlockingQueue<JsonNode> subscribe(StompSession session,Actor actor,String topic) {
        var received=new LinkedBlockingQueue<JsonNode>();
        session.subscribe(topic,new StompFrameHandler() {
            public Type getPayloadType(StompHeaders headers){return JsonNode.class;}
            public void handleFrame(StompHeaders headers,Object payload){received.add((JsonNode)payload);}
        });
        await().atMost(Duration.ofSeconds(5)).until(()->registry.findSubscriptions(s->s.getDestination().equals(topic)
            && s.getSession().getUser().getName().equals(actor.id())).size()==1);
        return received;
    }
    private void roomHint(LinkedBlockingQueue<JsonNode> inbox,String room) throws Exception {
        var event=inbox.poll(5,TimeUnit.SECONDS);
        assertThat(event).isNotNull();
        assertThat(event.toString()).contains("ROOM_CHANGED",room).doesNotContain("private fixture");
    }
    @Test void globalPresenceChecksLiveVisibilityAndBlocksAtBrokerDelivery() throws Exception {
        Actor subject=actor("presence-subject"), viewer=actor("presence-viewer");
        String name=users.findById(subject.id()).orElseThrow().getName();
        var client=new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new MappingJackson2MessageConverter());client.start();
        StompSession session=null;
        var all=com.taskcenter.model.UserProfile.Audience.ALL;
        var self=com.taskcenter.model.UserProfile.Audience.SELF;
        try {
            session=connect(client,viewer);
            var inbox=subscribe(session,viewer,"/topic/presence");
            chat.broadcastOnlineStatus(name,true);
            assertThat(inbox.poll(1,TimeUnit.SECONDS)).isNull();
            profiles.update(subject.id(),new com.taskcenter.dto.ProfileDto.Patch(null,null,null,null,Map.of("online",all)));
            chat.broadcastOnlineStatus(name,true);
            var event=inbox.poll(5,TimeUnit.SECONDS);
            assertThat(event).isNotNull();
            assertThat(event.at("/data/username").asText()).isEqualTo(name);
            profiles.update(subject.id(),new com.taskcenter.dto.ProfileDto.Patch(null,null,null,null,Map.of("name",self)));
            chat.broadcastOnlineStatus(name,false);
            assertThat(inbox.poll(1,TimeUnit.SECONDS)).isNull();
            profiles.update(subject.id(),new com.taskcenter.dto.ProfileDto.Patch(null,null,null,null,Map.of("name",all)));
            blocks.block(subject.id(),viewer.id());
            chat.broadcastOnlineStatus(name,true);
            assertThat(inbox.poll(1,TimeUnit.SECONDS)).isNull();
        } finally {
            if(session!=null&&session.isConnected())session.disconnect();
            client.stop();
        }
    }

    @Test void groupMessageReconnectAndMembershipRevocation() throws Exception {
        Actor owner=actor("rt-owner"),peer=actor("rt-peer");
        String room=ok(owner,HttpMethod.POST,"/api/chat/rooms/groups",Map.of("title","Closed fixture","description","",
            "publicGroup",false,"approvalRequired",false,"fullHistory",false,"memberWrite",true,
            "memberFiles",true,"memberReactions",true,"memberInvite",false,"memberPin",false)).path("id").asText();
        String groups="/api/chat/rooms/groups/"+room;
        String messages="/api/chat/rooms/GROUP/"+room+"/messages";
        String topic="/topic/chat-room/GROUP/"+room;
        assertThat(call(peer,HttpMethod.GET,messages,null).getStatusCode().is4xxClientError()).isTrue();
        ok(owner,HttpMethod.POST,groups+"/invitations",Map.of("userId",peer.id()));
        ok(peer,HttpMethod.POST,groups+"/accept",null);
        var client=new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new MappingJackson2MessageConverter());client.start();
        StompSession a=null,b=null;
        try {
            a=connect(client,owner);b=connect(client,peer);
            var aEvents=subscribe(a,owner,topic);
            var bEvents=subscribe(b,peer,topic);
            String first=ok(owner,HttpMethod.POST,messages,Map.of("content","private fixture one")).path("id").asText();
            roomHint(aEvents,room);roomHint(bEvents,room);
            var history=ok(peer,HttpMethod.GET,messages,null).path("content");
            assertThat(history.size()).isEqualTo(1);assertThat(history.get(0).path("id").asText()).isEqualTo(first);
            b.disconnect();
            await().atMost(Duration.ofSeconds(5)).until(()->registry.findSubscriptions(s->s.getDestination().equals(topic)
                &&s.getSession().getUser().getName().equals(peer.id())).isEmpty());
            b=connect(client,peer);bEvents=subscribe(b,peer,topic);
            String second=ok(owner,HttpMethod.POST,messages,Map.of("content","private fixture two")).path("id").asText();
            roomHint(aEvents,room);roomHint(bEvents,room);
            history=ok(peer,HttpMethod.GET,messages,null).path("content");
            assertThat(history.size()).isEqualTo(2);assertThat(history.get(0).path("id").asText()).isEqualTo(second);
            assertThat(history.get(1).path("id").asText()).isEqualTo(first);
            ok(owner,HttpMethod.DELETE,groups+"/members/"+peer.id(),null);
            // Removal can emit a safe invalidation, but the next message must not reach the old topic subscriber.
            aEvents.clear();bEvents.clear();
            ok(owner,HttpMethod.POST,messages,Map.of("content","private fixture after removal"));
            roomHint(aEvents,room);
            assertThat(bEvents.poll(2,TimeUnit.SECONDS)).isNull();
            assertThat(call(peer,HttpMethod.GET,messages,null).getStatusCode().is4xxClientError()).isTrue();
            assertThat(call(peer,HttpMethod.POST,messages,Map.of("content","not a member")).getStatusCode().is4xxClientError()).isTrue();
        } finally {
            if(b!=null && b.isConnected()) b.disconnect();
            if(a!=null && a.isConnected()) a.disconnect();
            client.stop();
        }
    }
}
