package com.taskcenter.service;

import com.taskcenter.exception.*;
import com.taskcenter.model.*;
import com.taskcenter.repository.PlatformAuditRepository;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.util.AppTime;
import jakarta.persistence.EntityManager;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor
public class XpService {
    private final EntityManager em;
    private final UserRepository users;
    private final PlatformAuditRepository audit;

    public record RuleRequest(@Min(1) @Max(1000000) Integer focusXp,
                              @Min(1) @Max(1440) Integer focusMinimumMinutes,
                              @Min(1) @Max(1440) Integer focusDailyLimit,
                              @Size(max=100) List<@NotNull @PositiveOrZero Long> levelThresholds,
                              @NotBlank @Size(max=500) String reason) {}
    public record RuleView(Long version, Integer focusXp, Integer focusMinimumMinutes,
                           Integer focusDailyLimit, List<Long> levelThresholds) {}
    public record BonusRequest(@NotBlank @Size(max=36) String idempotencyKey,
                               @NotBlank @Size(max=255) String userId,
                               @Min(1) @Max(1000000) int amount,
                               @NotBlank @Size(max=500) String reason) {}
    public record AchievementRequest(@NotBlank @Pattern(regexp="[a-z0-9][a-z0-9_-]{0,39}") String code,
                                     @NotBlank @Size(max=120) String name,
                                     @Min(1) @Max(1000000) int focusSessions,
                                     @Min(1) @Max(1000000) Integer xpBonus,
                                     @NotBlank @Size(max=500) String reason) {}
    public record PinRequest(@NotNull @Size(max=3) List<@NotBlank @Size(max=40) String> codes) {}
    public record AchievementView(String code,String name,LocalDateTime earnedAt,Integer pinnedPosition) {}
    public record Summary(long lifetimeXp,long availableXp,long adminBonusXp,Integer level,
                          boolean enabled,List<AchievementView> achievements) {}
    public record LedgerView(String kind,long amount,LocalDateTime earnedAt,String reason) {}

    private XpRuleVersion latest() {
        return em.createQuery("select r from XpRuleVersion r order by r.id desc",XpRuleVersion.class)
                .setMaxResults(1).getResultStream().findFirst().orElse(null);
    }
    private List<Long> thresholds(XpRuleVersion r) {
        if(r==null||r.getLevelThresholds()==null||r.getLevelThresholds().isBlank())return List.of();
        return Arrays.stream(r.getLevelThresholds().split(",")).map(Long::parseLong).toList();
    }
    private static void bounded(Integer value,int max,String field) {
        if(value!=null&&(value<1||value>max))throw new BadRequestException(field+" noto‘g‘ri");
    }
    private static String required(String value,int max,String field) {
        if(value==null||value.isBlank()||value.length()>max)throw new BadRequestException(field+" noto‘g‘ri");
        return value.trim();
    }
    private void lockUser(String userId) {
        var user=users.findForSecurityChange(userId).orElseThrow(()->new ResourceNotFoundException("Foydalanuvchi topilmadi"));
        if(user.isBlocked())throw new ForbiddenException("Hisob bloklangan");
    }
    private void requireSuperAdmin(User actor) {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(actor==null||auth==null||!auth.isAuthenticated()||!(auth.getPrincipal() instanceof User principal)
                ||!Objects.equals(actor.getId(),principal.getId())
                ||auth.getAuthorities().stream().noneMatch(a->"ROLE_SUPER_ADMIN".equals(a.getAuthority())))
            throw new ForbiddenException("Faqat super admin");
    }
    private RuleView ruleView(XpRuleVersion r) {
        return r==null?null:new RuleView(r.getId(),r.getFocusXp(),r.getFocusMinimumMinutes(),
                r.getFocusDailyLimit(),thresholds(r));
    }

    @Transactional(readOnly=true)
    public RuleView currentRule(User actor) {requireSuperAdmin(actor);return ruleView(latest());}

    @Transactional
    public RuleView configure(User actor,RuleRequest request) {
        requireSuperAdmin(actor);lockUser(actor.getId());
        bounded(request.focusXp(),1000000,"Fokus XP");
        bounded(request.focusMinimumMinutes(),1440,"Fokus davomiyligi");
        bounded(request.focusDailyLimit(),1440,"Fokus limiti");
        if(request.focusXp()!=null&&(request.focusMinimumMinutes()==null||request.focusDailyLimit()==null))
            throw new BadRequestException("XP uchun fokus minimum va kunlik limitni belgilang");
        var input=request.levelThresholds()==null?List.<Long>of():request.levelThresholds();
        if(input.size()>100||(!input.isEmpty()&&!Objects.equals(input.get(0),0L)))
            throw new BadRequestException("Daraja chegarasi noldan boshlanishi kerak");
        long previous=-1;
        for(Long threshold:input){if(threshold==null||threshold<=previous)throw new BadRequestException("Daraja chegaralari o‘suvchi bo‘lishi kerak");previous=threshold;}
        String stored=input.isEmpty()?null:input.stream().map(String::valueOf).collect(Collectors.joining(","));
        var rule=XpRuleVersion.builder().focusXp(request.focusXp()).focusMinimumMinutes(request.focusMinimumMinutes())
                .focusDailyLimit(request.focusDailyLimit()).levelThresholds(stored).actorId(actor.getId())
                .reason(required(request.reason(),500,"Sabab")).createdAt(AppTime.nowUtc()).build();
        em.persist(rule);
        audit.save(new PlatformAuditEntry(actor.getId(),"XP_RULE_CONFIGURED",String.valueOf(rule.getId())));
        return ruleView(rule);
    }

    @Transactional
    public Summary bonus(User actor,BonusRequest request) {
        requireSuperAdmin(actor);
        String userId=required(request.userId(),255,"Foydalanuvchi"),reason=required(request.reason(),500,"Sabab");
        if(request.amount()<1||request.amount()>1000000)throw new BadRequestException("XP miqdori noto‘g‘ri");
        String key;
        try { key="BONUS:"+UUID.fromString(request.idempotencyKey()).toString(); }
        catch(RuntimeException malformed){throw new BadRequestException("Idempotency kaliti UUID bo‘lishi kerak");}
        // Global administrator is serialized, then the recipient is locked. All owner
        // earning/pin operations use this same recipient lock.
        for(String id:new TreeSet<>(List.of(actor.getId(),userId)))lockUser(id);
        var previous=em.find(XpLedgerEntry.class,key);
        if(previous!=null){
            if(!userId.equals(previous.getUserId())||request.amount()!=previous.getAmount()||!reason.equals(previous.getReason())
                    ||!actor.getId().equals(previous.getActorId()))
                throw new ConflictException("Idempotency kaliti boshqa bonusga tegishli");
            return summary(userId);
        }
        persistCredit(key,userId,"ADMIN_BONUS",request.amount(),reason,null,actor.getId());
        audit.save(new PlatformAuditEntry(actor.getId(),"XP_ADMIN_BONUS",userId+":"+key));
        return summary(userId);
    }
    @Transactional
    public void defineAchievement(User actor,AchievementRequest request) {
        requireSuperAdmin(actor);lockUser(actor.getId());
        String code=required(request.code(),40,"Kod");
        if(!code.matches("[a-z0-9][a-z0-9_-]{0,39}")||request.focusSessions()<1||request.focusSessions()>1000000)
            throw new BadRequestException("Yutuq sharti noto‘g‘ri");
        bounded(request.xpBonus(),1000000,"Yutuq XP");
        if(em.find(XpAchievementRule.class,code)!=null)throw new ConflictException("Yutuq kodi mavjud");
        if(em.createQuery("select count(r) from XpAchievementRule r",Long.class).getSingleResult()>=50)
            throw new BadRequestException("Yutuq katalogi limiti");
        em.persist(XpAchievementRule.builder().code(code).name(required(request.name(),120,"Nomi"))
                .focusSessions(request.focusSessions()).xpBonus(request.xpBonus()).actorId(actor.getId())
                .reason(required(request.reason(),500,"Sabab")).createdAt(AppTime.nowUtc()).build());
        audit.save(new PlatformAuditEntry(actor.getId(),"XP_ACHIEVEMENT_DEFINED",code));
    }

    /**
     * Only called inside the existing stopTimer transaction, after the server-owned
     * timer has ended. No client API awards XP or submits elapsed seconds.
     */
    @Transactional(propagation=Propagation.MANDATORY)
    public void recordFocusCompletion(FocusTimer timer,boolean taskEditable) {
        if(timer==null||timer.getId()==null||timer.getUserId()==null||!Boolean.FALSE.equals(timer.getIsActive())
                ||timer.getStartedAt()==null||timer.getEndedAt()==null||timer.getTargetMinutes()==null
                ||timer.getTargetMinutes()<1||timer.getTargetMinutes()>1440
                ||(timer.getTaskId()!=null&&!taskEditable))return;
        long elapsed=Duration.between(timer.getStartedAt(),timer.getEndedAt()).getSeconds();
        if(elapsed<timer.getTargetMinutes()*60L)return;
        // The user lock makes duplicate timer receipts, daily cap, and awards atomic.
        var account=users.findForSecurityChange(timer.getUserId()).orElse(null);
        if(account==null||account.isBlocked())return;
        if(em.find(XpFocusReceipt.class,timer.getId())!=null)return;
        var rule=latest();
        LocalDate day=timer.getEndedAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(AppTime.USER_ZONE).toLocalDate();
        boolean qualified=rule!=null&&rule.getFocusMinimumMinutes()!=null&&timer.getTargetMinutes()>=rule.getFocusMinimumMinutes();
        boolean rewarded=false;
        if(qualified&&rule.getFocusXp()!=null&&rule.getFocusDailyLimit()!=null) {
            long count=em.createQuery("select count(f) from XpFocusReceipt f where f.userId=:user and f.rewardDay=:day and f.rewarded=true",Long.class)
                    .setParameter("user",timer.getUserId()).setParameter("day",day).getSingleResult();
            if(count<rule.getFocusDailyLimit()){
                persistCredit("FOCUS:"+timer.getId(),timer.getUserId(),"FOCUS",rule.getFocusXp(),"To‘liq fokus seansi",rule.getId(),null);
                rewarded=true;
            }
        }
        em.persist(XpFocusReceipt.builder().timerId(timer.getId()).userId(timer.getUserId())
                .rewardDay(day).qualified(qualified).rewarded(rewarded).ruleVersion(rule==null?null:rule.getId()).build());
        if(qualified)awardAchievements(timer.getUserId(),rule.getId());
    }
    private void awardAchievements(String userId,Long ruleVersion) {
        long complete=em.createQuery("select count(f) from XpFocusReceipt f where f.userId=:user and f.qualified=true",Long.class)
                .setParameter("user",userId).getSingleResult();
        var unawarded=em.createQuery("""
                select r from XpAchievementRule r where r.focusSessions<=:complete
                and not exists(select a from XpUserAchievement a where a.userId=:user and a.code=r.code)
                order by r.code
                """,XpAchievementRule.class).setParameter("complete",complete).setParameter("user",userId).setMaxResults(50).getResultList();
        for(var def:unawarded){
            var award=XpUserAchievement.builder().id(UUID.randomUUID().toString()).userId(userId).code(def.getCode())
                    .name(def.getName()).earnedAt(AppTime.nowUtc()).build();
            em.persist(award);
            if(def.getXpBonus()!=null)persistCredit("ACH:"+award.getId(),userId,"ACHIEVEMENT",def.getXpBonus(),
                    "Yutuq: "+def.getName(),ruleVersion,def.getActorId());
        }
    }
    private void persistCredit(String id,String userId,String kind,long amount,String reason,Long version,String actorId){
        em.persist(XpLedgerEntry.builder().id(id).userId(userId).kind(kind).amount(amount)
                .reason(reason).ruleVersion(version).actorId(actorId).earnedAt(AppTime.nowUtc()).build());
    }

    private List<XpUserAchievement> owned(String userId){
        return em.createQuery("select a from XpUserAchievement a where a.userId=:user order by a.earnedAt desc,a.code",XpUserAchievement.class)
                .setParameter("user",userId).setMaxResults(50).getResultList();
    }
    @Transactional(readOnly=true)
    public Summary summary(String userId){
        var totals=em.createQuery("""
                select coalesce(sum(case when e.amount>0 then e.amount else 0 end),0),coalesce(sum(e.amount),0),coalesce(sum(case when e.kind='ADMIN_BONUS' then e.amount else 0 end),0)
                from XpLedgerEntry e where e.userId=:user
                """,Object[].class).setParameter("user",userId).getSingleResult();
        long earned=((Number)totals[0]).longValue(),available=((Number)totals[1]).longValue(),admin=((Number)totals[2]).longValue();
        var rule=latest();var levels=thresholds(rule);
        Integer level=levels.isEmpty()?null:Math.toIntExact(levels.stream().filter(n->n<=earned).count());
        var achievements=owned(userId).stream().map(a->new AchievementView(a.getCode(),a.getName(),a.getEarnedAt(),a.getPinnedPosition())).toList();
        boolean enabled=rule!=null&&(rule.getFocusXp()!=null||rule.getFocusMinimumMinutes()!=null||!levels.isEmpty());
        // Purchases affect only spendable XP. Lifetime credits (and level) remain earned.
        return new Summary(earned,available,admin,level,enabled,achievements);
    }

    /** Caller must first enforce profile visibility and block policy. No balance,
     * ledger, or unpinned earned records are included in this projection. */
    @Transactional(readOnly=true)
    public List<AchievementView> pinned(String userId) {
        return em.createQuery("""
                select a from XpUserAchievement a where a.userId=:user and a.pinnedPosition is not null
                order by a.pinnedPosition
                """,XpUserAchievement.class).setParameter("user",userId).setMaxResults(3)
                .getResultList().stream().map(a->new AchievementView(a.getCode(),a.getName(),a.getEarnedAt(),a.getPinnedPosition())).toList();
    }

    @Transactional(readOnly=true)
    public Page<LedgerView> ledger(String userId,Pageable input){
        var page=PageRequest.of(Math.min(input.getPageNumber(),100000),Math.max(1,Math.min(input.getPageSize(),100)));
        long total=em.createQuery("select count(e) from XpLedgerEntry e where e.userId=:user",Long.class).setParameter("user",userId).getSingleResult();
        var rows=em.createQuery("select e from XpLedgerEntry e where e.userId=:user order by e.earnedAt desc,e.id desc",XpLedgerEntry.class)
                .setParameter("user",userId).setFirstResult(Math.toIntExact(page.getOffset())).setMaxResults(page.getPageSize())
                .getResultList().stream().map(e->new LedgerView(e.getKind(),e.getAmount(),e.getEarnedAt(),e.getReason())).toList();
        return new PageImpl<>(rows,page,total);
    }
    @Transactional
    public Summary pin(String userId,List<String> codes){
        if(codes==null||codes.size()>3||codes.stream().anyMatch(Objects::isNull)||new HashSet<>(codes).size()!=codes.size())
            throw new BadRequestException("Maksimal 3 ta turli yutuq");
        lockUser(userId);
        var owned=owned(userId);
        var byCode=owned.stream().collect(Collectors.toMap(XpUserAchievement::getCode,a->a));
        if(!byCode.keySet().containsAll(codes))throw new BadRequestException("Faqat olingan yutuqni qadash mumkin");
        owned.forEach(a->a.setPinnedPosition(null));em.flush();
        for(int i=0;i<codes.size();i++)byCode.get(codes.get(i)).setPinnedPosition(i+1);
        return summary(userId);
    }
}
