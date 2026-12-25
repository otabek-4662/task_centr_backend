package com.taskcenter.service;

import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.FocusTimer;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DataJpaTest(showSql=false)
@ActiveProfiles("test")
@Import({XpService.class,XpShopService.class})
class XpShopServiceTest {
    @Autowired XpService xp;
    @Autowired XpShopService shop;
    @Autowired UserRepository users;
    User owner,admin;
    @BeforeEach void seed(){
        owner=users.saveAndFlush(User.builder().name("shop-owner-"+UUID.randomUUID()).password("x").build());
        admin=users.saveAndFlush(User.builder().name("shop-admin-"+UUID.randomUUID()).password("x").role(User.Role.ADMIN).build());
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    void grant(){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(admin,null,List.of(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))));}
    XpShopService.ItemRequest item(int price,String gate,Integer level){return new XpShopService.ItemRequest("Ramka","AVATAR_FRAME","Kosmetik ramka",price,true,null,gate,level,"test policy");}
    void credit(int amount){xp.bonus(admin,new XpService.BonusRequest(UUID.randomUUID().toString(),owner.getId(),amount,"test bonus"));}
    @Test @Order(1) void unseededCatalogAndNoUnauthorizedConfig(){
        assertThat(shop.catalog(owner.getId()).items()).isEmpty();
        assertThat(shop.catalog(owner.getId()).inventory()).isEmpty();
        assertThatThrownBy(()->shop.configure(admin,"frame",item(7,null,null))).isInstanceOf(ForbiddenException.class);
    }
    @Test @Order(2) void purchaseOnceSpendDoesNotChangeLifetimeOrLevel(){
        grant();xp.configure(admin,new XpService.RuleRequest(null,null,null,List.of(0L,10L),"test levels"));
        credit(10);shop.configure(admin,"frame",item(7,null,null));
        var result=shop.purchase(owner.getId(),"frame");
        assertThat(result.availableXp()).isEqualTo(3);assertThat(result.inventory()).hasSize(1);
        assertThat(xp.summary(owner.getId()).lifetimeXp()).isEqualTo(10);
        assertThat(xp.summary(owner.getId()).level()).isEqualTo(2);
        shop.configure(admin,"frame",item(9,null,null));
        assertThat(shop.purchase(owner.getId(),"frame").availableXp()).isEqualTo(3);
        assertThat(xp.ledger(owner.getId(),PageRequest.of(0,10)).getContent())
            .filteredOn(e->"PURCHASE".equals(e.kind())).singleElement().extracting(XpService.LedgerView::amount).isEqualTo(-7L);
        shop.configure(admin,"other",item(4,null,null));
        assertThatThrownBy(()->shop.purchase(owner.getId(),"other")).isInstanceOf(BadRequestException.class);
        assertThat(shop.catalog(owner.getId()).inventory()).hasSize(1);
    }
    @Test @Order(3) void realAchievementGateAndEquipOwnedOnly(){
        grant();xp.configure(admin,new XpService.RuleRequest(2,25,4,List.of(0L,3L),"test levels"));
        xp.defineAchievement(admin,new XpService.AchievementRequest("focus-gate","Milestone",1,1,"test gate"));
        shop.configure(admin,"frame",item(2,"focus-gate",2));
        assertThat(shop.catalog(owner.getId()).items().get(0).eligible()).isFalse();
        assertThatThrownBy(()->shop.purchase(owner.getId(),"frame")).isInstanceOf(BadRequestException.class);
        var t=LocalDateTime.of(2026,12,25,8,0);
        xp.recordFocusCompletion(FocusTimer.builder().id("shop:"+owner.getId()).userId(owner.getId()).targetMinutes(25).startedAt(t).endedAt(t.plusMinutes(25)).isActive(false).build(),true);
        assertThat(shop.catalog(owner.getId()).items().get(0).eligible()).isTrue();
        shop.purchase(owner.getId(),"frame");
        assertThat(shop.equip(owner.getId(),"AVATAR_FRAME","frame").inventory().get(0).equipped()).isTrue();
        assertThat(shop.equip(owner.getId(),"AVATAR_FRAME",null).inventory().get(0).equipped()).isFalse();
        assertThatThrownBy(()->shop.equip(owner.getId(),"AVATAR_FRAME","not-owned")).isInstanceOf(BadRequestException.class);
    }
    @Test @Order(4) @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void concurrentPurchasesCannotOverspend() throws Exception {
        grant();credit(10);
        String prefix=UUID.randomUUID().toString().substring(0,8);
        shop.configure(admin,prefix+"-a",item(7,null,null));
        shop.configure(admin,prefix+"-b",item(7,null,null));
        var pool=Executors.newFixedThreadPool(2);
        try{
            var barrier=new CyclicBarrier(2);
            Callable<Boolean> a=()->{barrier.await(5,TimeUnit.SECONDS);try{shop.purchase(owner.getId(),prefix+"-a");return true;}catch(BadRequestException expected){return false;}};
            Callable<Boolean> b=()->{barrier.await(5,TimeUnit.SECONDS);try{shop.purchase(owner.getId(),prefix+"-b");return true;}catch(BadRequestException expected){return false;}};
            var first=pool.submit(a);var second=pool.submit(b);
            assertThat(List.of(first.get(15,TimeUnit.SECONDS),second.get(15,TimeUnit.SECONDS))).containsExactlyInAnyOrder(true,false);
            assertThat(shop.catalog(owner.getId()).availableXp()).isEqualTo(3);
            assertThat(shop.catalog(owner.getId()).inventory()).hasSize(1);
        }finally{pool.shutdownNow();}
    }
}
