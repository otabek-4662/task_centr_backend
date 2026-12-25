package com.taskcenter.service;

import com.github.benmanes.caffeine.cache.*;
import com.taskcenter.exception.RateLimitException;
import org.springframework.stereotype.Component;
import java.time.Duration;

/** Bounded in-process budgets per authenticated account, independent of IP/destination. */
@Component
public class ChatAbuseLimits {
    public enum Kind {
        SEND(90), INVITE(20), CREATE(10), MUTATE(180), READ(240), STOMP(180), TYPING(60), UPLOAD(20);
        final int max;Kind(int max){this.max=max;}
    }
    private record Key(String actor,Kind kind){}
    private record Counter(long window,int count){}
    private final Cache<Key,Counter> buckets=Caffeine.newBuilder().maximumSize(50_000).expireAfterAccess(Duration.ofMinutes(2)).build();
    public void check(String actor,Kind kind) {
        if(actor==null||actor.isBlank()) throw new IllegalArgumentException("Missing actor");
        long now=System.currentTimeMillis();
        var key=new Key(actor,kind);
        buckets.asMap().compute(key,(k,old)->{
            if(old==null||now>=old.window) return new Counter(now+60000,1);
            if(old.count>=kind.max) throw new RateLimitException(Math.max(1,(old.window-now+999)/1000));
            return new Counter(old.window,old.count+1);
        });
    }
}
