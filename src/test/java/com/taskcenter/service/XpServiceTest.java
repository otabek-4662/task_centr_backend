package com.taskcenter.service;

import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ConflictException;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.FocusTimer;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.repository.FocusTimerRepository;
import com.taskcenter.repository.TaskRepository;
import java.time.Clock;
import java.time.ZoneOffset;
import static org.mockito.Mockito.mock;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(showSql=false)
@ActiveProfiles("test")
@Import(XpService.class)
class XpServiceTest {
    @Autowired XpService xp;
    @Autowired UserRepository users;
    @Autowired FocusTimerRepository timers;
    @Autowired TaskRepository tasks;
    User owner, admin;
    @BeforeEach void seed() {
        owner=users.saveAndFlush(User.builder().name("xp-owner").password("x").build());
        admin=users.saveAndFlush(User.builder().name("xp-admin").password("x").role(User.Role.ADMIN).build());
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    void grantAdmin(){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(admin,null,List.of(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))));}
    FocusTimer stopped(String id,int target,int elapsed) {
        return FocusTimer.builder().id(id).userId(owner.getId()).targetMinutes(target)
                .startedAt(LocalDateTime.of(2026,12,25,8,0)).endedAt(LocalDateTime.of(2026,12,25,8,0).plusMinutes(elapsed)).isActive(false).build();
    }
    @Test void noDefaultsAndEarlyStopCannotEarn() {
        assertThat(xp.summary(owner.getId()).enabled()).isFalse();
        assertThat(xp.summary(owner.getId()).level()).isNull();
        xp.recordFocusCompletion(stopped("unconfigured",25,30),true);
        assertThat(xp.summary(owner.getId()).lifetimeXp()).isZero();
        grantAdmin();
        xp.configure(admin,new XpService.RuleRequest(7,25,2,List.of(0L,10L),"test-only configured amounts"));
        xp.recordFocusCompletion(stopped("early",25,24),true);
        xp.recordFocusCompletion(stopped("short",10,25),true);
        assertThat(xp.summary(owner.getId()).lifetimeXp()).isZero();
    }
    @Test void realCompleteEarnedOnceDailyCapAndPinsAreOwnedOnly() {
        grantAdmin();xp.configure(admin,new XpService.RuleRequest(7,25,2,List.of(0L,10L),"test settings"));
        xp.defineAchievement(admin,new XpService.AchievementRequest("focus-one","Focus milestone",1,3,"test definition"));
        xp.recordFocusCompletion(stopped("one",25,25),true);
        xp.recordFocusCompletion(stopped("one",25,25),true);
        xp.recordFocusCompletion(stopped("two",25,30),true);
        xp.recordFocusCompletion(stopped("three",25,30),true);
        var balance=xp.summary(owner.getId());
        assertThat(balance.lifetimeXp()).isEqualTo(17);
        assertThat(balance.availableXp()).isEqualTo(17);
        assertThat(balance.level()).isEqualTo(2);
        assertThat(balance.achievements()).hasSize(1);
        assertThatThrownBy(()->xp.pin(owner.getId(),List.of("not-owned"))).isInstanceOf(BadRequestException.class);
        assertThat(xp.pinned(owner.getId())).isEmpty();
        assertThat(xp.pin(owner.getId(),List.of("focus-one")).achievements().get(0).pinnedPosition()).isEqualTo(1);
        assertThat(xp.pinned(owner.getId())).extracting(XpService.AchievementView::code).containsExactly("focus-one");
        assertThat(xp.pinned(admin.getId())).isEmpty();
        assertThatThrownBy(()->xp.pin(owner.getId(),List.of("focus-one","focus-one"))).isInstanceOf(BadRequestException.class);
    }
    @Test void actualStopTimerHooksXpAndAutoReplaceDoesNotAward() {
        grantAdmin();xp.configure(admin,new XpService.RuleRequest(4,25,8,List.of(),"test policy"));
        var time=LocalDateTime.of(2026,12,25,12,0);
        var service=new FocusTimerService(timers,tasks,mock(WorkspaceAuthorizationService.class),Clock.fixed(time.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        service.setXpService(xp);service.setFocusUsers(users);
        timers.saveAndFlush(FocusTimer.builder().id("old-active").userId(owner.getId()).targetMinutes(25).startedAt(time.minusMinutes(35)).isActive(true).build());
        service.startTimer(null,25,owner); // Previous ended due to replacement: no XP.
        assertThat(xp.summary(owner.getId()).lifetimeXp()).isZero();
        service.stopTimer(owner); // Early stop: no XP.
        assertThat(xp.summary(owner.getId()).lifetimeXp()).isZero();
        timers.saveAndFlush(FocusTimer.builder().id("completed-active").userId(owner.getId()).targetMinutes(25).startedAt(time.minusMinutes(26)).isActive(true).build());
        service.stopTimer(owner);
        assertThat(xp.summary(owner.getId()).lifetimeXp()).isEqualTo(4);
    }
    @Test void onlySuperAdminBonusAndIdempotency() {
        var key=UUID.randomUUID().toString();
        var request=new XpService.BonusRequest(key,owner.getId(),9,"recognized work");
        assertThatThrownBy(()->xp.bonus(admin,request)).isInstanceOf(ForbiddenException.class);
        grantAdmin();xp.bonus(admin,request);xp.bonus(admin,request);
        assertThat(xp.summary(owner.getId()).adminBonusXp()).isEqualTo(9);
        assertThat(xp.summary(owner.getId()).lifetimeXp()).isEqualTo(9);
        assertThatThrownBy(()->xp.bonus(admin,new XpService.BonusRequest(key,owner.getId(),10,"changed"))).isInstanceOf(ConflictException.class);
    }
}
