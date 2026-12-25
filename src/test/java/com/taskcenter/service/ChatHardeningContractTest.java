package com.taskcenter.service;

import com.taskcenter.dto.*;
import com.taskcenter.exception.*;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.PageRequest;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatHardeningContractTest {
    @Test void fingerprintIncludesScopeAndPayloadButNotCosmeticWhitespace() {
        var a=ChatSendIdempotency.fingerprint(ChatMessageType.PUBLIC,"global"," hello ",null,null);
        assertThat(a).isEqualTo(ChatSendIdempotency.fingerprint(ChatMessageType.PUBLIC,"global","hello","",java.util.List.of()));
        assertThat(a).isNotEqualTo(ChatSendIdempotency.fingerprint(ChatMessageType.DIRECT,"peer","hello",null,null));
        assertThat(a).isNotEqualTo(ChatSendIdempotency.fingerprint(ChatMessageType.PUBLIC,"global","hello","reply",null));
    }
    @Test void perAccountBudgetAcrossDestinations() {
        var budget=new ChatAbuseLimits();
        for(int i=0;i<20;i++) budget.check("alice",ChatAbuseLimits.Kind.INVITE);
        assertThatThrownBy(()->budget.check("alice",ChatAbuseLimits.Kind.INVITE)).isInstanceOf(RateLimitException.class);
        budget.check("bob",ChatAbuseLimits.Kind.INVITE);
        budget.check("alice",ChatAbuseLimits.Kind.SEND);
    }
}
