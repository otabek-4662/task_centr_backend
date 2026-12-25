package com.taskcenter.service;

import com.taskcenter.dto.SendDirectMessageRequest;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.UUID;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@org.springframework.test.annotation.DirtiesContext
class ChatBlockRaceTest {
    @Autowired UserRepository users;
    @Autowired ChatBlockService blocks;
    @Autowired ChatService chat;
    @Autowired PlatformTransactionManager transactions;

    @Test void directSendSerializesAgainstAnInFlightBlock() throws Exception {
        String a=users.saveAndFlush(User.builder().name("race-a-"+UUID.randomUUID()).password("synthetic").build()).getId();
        String b=users.saveAndFlush(User.builder().name("race-b-"+UUID.randomUUID()).password("synthetic").build()).getId();
        assertBlockWins(blocks,chat,transactions,a,b);
    }
    static void assertBlockWins(ChatBlockService blocks,ChatService chat,PlatformTransactionManager transactions,String a,String b) throws Exception {
        var entered=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var sendStarted=new CountDownLatch(1);
        var executor=Executors.newFixedThreadPool(2);
        try {
            var block=executor.submit(()->new TransactionTemplate(transactions).executeWithoutResult(status->{
                blocks.block(a,b);
                entered.countDown();
                try { if(!release.await(10,TimeUnit.SECONDS))throw new IllegalStateException("test release timed out"); }
                catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IllegalStateException(ex);}
            }));
            assertTrue(entered.await(10,TimeUnit.SECONDS));
            var send=executor.submit(()->{
                sendStarted.countDown();
                return chat.sendDirectMessage(b,new SendDirectMessageRequest(a,"synthetic race fixture",null,null));
            });
            assertTrue(sendStarted.await(5,TimeUnit.SECONDS));
            try {assertThrows(TimeoutException.class,()->send.get(300,TimeUnit.MILLISECONDS));}
            finally{release.countDown();}
            block.get(10,TimeUnit.SECONDS);
            assertThatThrownBy(()->send.get(10,TimeUnit.SECONDS)).hasCauseInstanceOf(ForbiddenException.class);
        } finally {release.countDown();executor.shutdownNow();}
    }
}
