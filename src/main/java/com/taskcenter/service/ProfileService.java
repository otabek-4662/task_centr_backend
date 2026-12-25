package com.taskcenter.service;

import com.taskcenter.dto.ProfileDto;
import com.taskcenter.dto.ChatUserDto;
import com.taskcenter.dto.ProfileDto.*;
import com.taskcenter.dto.UserDto;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ConflictException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.*;
import com.taskcenter.model.ProfileFriendship.State;
import com.taskcenter.model.UserProfile.Audience;
import com.taskcenter.repository.*;
import com.taskcenter.util.AppTime;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.*;
import java.util.*;

@Service @RequiredArgsConstructor
public class ProfileService {
    private final EntityManager em;
    private final NamedParameterJdbcTemplate jdbc;
    private final UserRepository users;
    private final UserContactRepository contacts;
    private final TaskRepository tasks;
    private final UserPresenceRepository presence;
    private final ChatAbuseLimits limits;
    private static final Set<String> PUBLIC_FIELDS=Set.of("name","fullName","avatarUrl");
    private static final Set<String> FIELDS=Set.of("name","fullName","avatarUrl","bio","profession","city","links",
          "statusNickname","assigned","done","focusSessions","online","lastSeenAt","focusActive","relations","achievements","xp","activity");
    private record Access(boolean owner,boolean contactOrFriend,boolean sharedWorkspace) {
        boolean visible(Audience value){return owner||value==Audience.ALL||value==Audience.CONTACTS&&contactOrFriend||value==Audience.WORKSPACE&&sharedWorkspace;}
    }
    private static Audience defaultAudience(String field){return PUBLIC_FIELDS.contains(field)?Audience.ALL:Audience.SELF;}
    private static Map<String,Audience> audiences(UserProfile p) {
        Map<String,Audience> result=new TreeMap<>(); for(String f:FIELDS)result.put(f,defaultAudience(f));result.putAll(p.getVisibility());return result;
    }
    private User target(String viewer,String id) {
        if(id==null||id.isBlank()||id.length()>255)throw notFound();
        User u=users.findById(id).filter(User::canAuthenticate).orElseThrow(ProfileService::notFound);
        if(!viewer.equals(id)&&users.chatBlocked(viewer,id))throw notFound();
        return u;
    }
    private static ResourceNotFoundException notFound(){return new ResourceNotFoundException("Foydalanuvchi topilmadi");}
    private UserProfile profile(String id){UserProfile p=em.find(UserProfile.class,id);return p!=null?p:new UserProfile(id);}
    private UserProfile editable(String actor) {
        users.findForSecurityChange(actor).filter(User::canAuthenticate).orElseThrow(ProfileService::notFound);
        UserProfile p=em.find(UserProfile.class,actor);
        if(p==null){p=new UserProfile(actor);em.persist(p);}
        return p;
    }
    private static Map<String,Object> pair(String a,String b){return Map.of("a",a,"b",b);}
    private static String lo(String a,String b){return a.compareTo(b)<0?a:b;}
    private static String hi(String a,String b){return a.compareTo(b)<0?b:a;}
    private Optional<ProfileFriendship> friendship(String a,String b) {
        if(a.equals(b))return Optional.empty();
        return em.createQuery("select f from ProfileFriendship f where f.lowId=:lo and f.highId=:hi",ProfileFriendship.class)
                 .setParameter("lo",lo(a,b)).setParameter("hi",hi(a,b)).getResultStream().findFirst();
    }
    private static String friendState(ProfileFriendship f,String viewer){
        if(f==null)return "NONE";if(f.getState()==State.ACCEPTED)return "ACCEPTED";
        return f.getState()==State.PENDING?(f.getRequesterId().equals(viewer)?"OUTGOING":"INCOMING"):"NONE";
    }
    private boolean workspaceShared(String viewer,String subject){
        return Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM workspaces w WHERE w.deleted_at IS NULL
              AND (w.owner_id=:a OR EXISTS(SELECT 1 FROM workspace_members m WHERE m.workspace_id=w.id AND m.user_id=:a))
              AND (w.owner_id=:b OR EXISTS(SELECT 1 FROM workspace_members m WHERE m.workspace_id=w.id AND m.user_id=:b)))
            """,pair(viewer,subject),Boolean.class));
    }
    /** Shared, bounded authorization check for new profile-owned resources (e.g. pinned achievements). */
    @Transactional(readOnly=true)
    public boolean canView(String viewer,String id,String field) {
        if(!FIELDS.contains(field))throw new BadRequestException("Profil maxfiylik maydoni yaroqsiz");
        target(viewer,id);
        if(viewer.equals(id))return true;
        Audience audience=audiences(profile(id)).get(field);
        return switch(audience){
            case ALL -> true;
            case SELF -> false;
            case CONTACTS -> contacts.existsByUserIdAndContactUserId(id,viewer)||
                friendship(viewer,id).map(f->f.getState()==State.ACCEPTED).orElse(false);
            case WORKSPACE -> workspaceShared(viewer,id);
        };
    }
    @Transactional(readOnly=true)
    public ProfileDto get(String viewer,String id){return render(target(viewer,id),viewer);}
    private ProfileDto render(User user,String viewer) {
        String id=user.getId();boolean owner=viewer.equals(id);UserProfile p=profile(id);
        Map<String,Audience> fields=audiences(p);
        ProfileFriendship friend=friendship(viewer,id).orElse(null);
        boolean accepted=friend!=null&&friend.getState()==State.ACCEPTED;
        Access access=new Access(owner,!owner&&(accepted||contacts.existsByUserIdAndContactUserId(id,viewer)),!owner&&workspaceShared(viewer,id));
        java.util.function.Predicate<String> can=f->access.visible(fields.get(f));
        Long assigned=can.test("assigned")||can.test("statusNickname")?tasks.countAssignedTasksByUserId(id):null;
        Long done=can.test("done")?em.createQuery("""
            select count(t) from Task t join t.assignees a where a.id=:id
              and (t.isArchived=false or t.isArchived is null)
              and exists(select 1 from BoardColumn c where c.id=t.columnId and c.isDone=true)
              and exists(select 1 from Workspace w where w.id=t.workspaceId
                and (w.ownerId=:id or exists(select 1 from WorkspaceMember m where m.workspaceId=w.id and m.userId=:id)))
            """,Long.class).setParameter("id",id).getSingleResult():null;
        Long focus=can.test("focusSessions")?em.createQuery("select count(f) from FocusTimer f where f.userId=:id and f.isActive=false and f.endedAt is not null and f.targetMinutes>0 and timestampdiff(SECOND,f.startedAt,f.endedAt)>=cast(f.targetMinutes as long)*60",Long.class).setParameter("id",id).getSingleResult():null;
        Stats stats=can.test("assigned")||done!=null||focus!=null?new Stats(can.test("assigned")?assigned:null,done,focus):null;
        Boolean online=can.test("online")?presence.findById(id).map(UserPresence::isOnline).orElse(false):null;
        Boolean focusActive=can.test("focusActive")?em.createQuery("select count(f) from FocusTimer f where f.userId=:id and f.isActive=true",Long.class).setParameter("id",id).getSingleResult()>0:null;
        Status status=p.getStatusAudience()!=null&&access.visible(p.getStatusAudience())&&
            (p.getStatusExpiresAt()==null||p.getStatusExpiresAt().isAfter(AppTime.nowUtc()))
            ? new Status(p.getStatusEmoji(),p.getStatusText(),p.isStatusBusy(),instant(p.getStatusExpiresAt()),owner?p.getStatusAudience():null):null;
        boolean counts=can.test("relations");
        Long followers=counts?countRelations(id,"followers"):null, followingCount=counts?countRelations(id,"following"):null, friends=counts?countRelations(id,"friends"):null;
        Relations relations=new Relations(owner?null:contacts.existsByUserIdAndContactUserId(viewer,id),
            owner?null:follows(viewer,id),owner?null:follows(id,viewer),owner?null:friendState(friend,viewer),followers,followingCount,friends);
        return new ProfileDto(id,owner,can.test("name")?user.getName():null,can.test("fullName")?user.getFullName():null,
            null,can.test("bio")?p.getBio():null,can.test("profession")?p.getProfession():null,can.test("city")?p.getCity():null,
            can.test("links")?decodeLinks(p.getLinks()):null,can.test("statusNickname")?UserDto.calculateStatusNickname(assigned):null,online,
            can.test("lastSeenAt")?instant(user.getLastSeenAt()):null,focusActive,status,stats,relations,owner?fields:null);
    }
    private static Instant instant(LocalDateTime t){return t==null?null:t.toInstant(ZoneOffset.UTC);}
    private static List<String> decodeLinks(String s){return s==null||s.isEmpty()?List.of():List.of(s.split("\n"));}
    private static String clean(String s,int max){
        if(s==null)return null;String t=s.strip();if(t.length()>max||t.codePoints().anyMatch(c->Character.isISOControl(c)&&c!='\n'))throw new BadRequestException("Profil matni yaroqsiz");return t.isEmpty()?null:t;
    }
    private static String encodeLinks(List<String> links) {
        if(links.size()>4)throw new BadRequestException("Ko‘pi bilan to‘rtta havola");
        List<String> validated=new ArrayList<>();
        for(String raw:links){
            if(raw==null)throw new BadRequestException("Havola yaroqsiz");
            String s=raw.strip();
            try {URI u=URI.create(s);if(s.length()>400||!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||s.codePoints().anyMatch(Character::isISOControl))
                    throw new IllegalArgumentException();}catch(IllegalArgumentException e){throw new BadRequestException("Faqat HTTPS havola");}
            if(!validated.contains(s))validated.add(s);
        }
        return String.join("\n",validated);
    }
    @Transactional
    public ProfileDto update(String actor,Patch patch){
        limits.check(actor,ChatAbuseLimits.Kind.MUTATE);UserProfile p=editable(actor);
        if(patch.bio()!=null)p.setBio(clean(patch.bio(),160));
        if(patch.profession()!=null)p.setProfession(clean(patch.profession(),60));
        if(patch.city()!=null)p.setCity(clean(patch.city(),60));
        if(patch.links()!=null)p.setLinks(encodeLinks(patch.links()));
        if(patch.visibility()!=null)for(var e:patch.visibility().entrySet()){
            if(!FIELDS.contains(e.getKey())||e.getValue()==null)throw new BadRequestException("Profil maxfiylik maydoni yaroqsiz");
            p.getVisibility().put(e.getKey(),e.getValue());
        }
        em.flush();return render(target(actor,actor),actor);
    }
    @Transactional
    public ProfileDto setStatus(String actor,StatusRequest req){
        limits.check(actor,ChatAbuseLimits.Kind.MUTATE);
        if(req.expiresAt()!=null&&(!req.expiresAt().isAfter(AppTime.instant())||req.expiresAt().isAfter(AppTime.instant().plus(Duration.ofDays(7)).plusSeconds(60))))
            throw new BadRequestException("Status muddati kelajakda, ko‘pi bilan 7 kun");
        String emoji=clean(req.emoji(),32),text=clean(req.text(),80);boolean busy=Boolean.TRUE.equals(req.busy());
        if(emoji==null&&text==null&&!busy)throw new BadRequestException("Status bo‘sh");
        UserProfile p=editable(actor);p.setStatusEmoji(emoji);p.setStatusText(text);p.setStatusBusy(busy);
        p.setStatusExpiresAt(req.expiresAt()==null?null:LocalDateTime.ofInstant(req.expiresAt(),ZoneOffset.UTC));
        p.setStatusAudience(req.audience()==null?Audience.SELF:req.audience());
        em.flush();return render(target(actor,actor),actor);
    }
    @Transactional
    public ProfileDto clearStatus(String actor){limits.check(actor,ChatAbuseLimits.Kind.MUTATE);UserProfile p=editable(actor);
        p.setStatusEmoji(null);p.setStatusText(null);p.setStatusBusy(false);p.setStatusExpiresAt(null);p.setStatusAudience(null);
        em.flush();return render(target(actor,actor),actor);}
    private boolean follows(String a,String b){return em.createQuery("select count(f) from ProfileFollow f where f.followerId=:a and f.followedId=:b",Long.class)
          .setParameter("a",a).setParameter("b",b).getSingleResult()>0;}
    private long countRelations(String id,String kind) {
        String root,peer;
        switch(kind){
            case "followers" -> {root="profile_follows f";peer="f.follower_id";}
            case "following" -> {root="profile_follows f";peer="f.followed_id";}
            case "friends" -> {root="profile_friendships f";peer="case when f.low_id=:id then f.high_id else f.low_id end";}
            default -> throw new IllegalArgumentException();
        }
        String filter=switch(kind){case "followers"->"f.followed_id=:id";case "following"->"f.follower_id=:id";default->"f.state='ACCEPTED' and (f.low_id=:id or f.high_id=:id)";};
        return jdbc.queryForObject("select count(*) from "+root+" join users u on u.id="+peer+" where "+filter+
            " and u.deleted_at is null and u.blocked=false and not exists(select 1 from chat_blocks b where (b.blocker_id=:id and b.blocked_id=u.id) or (b.blocked_id=:id and b.blocker_id=u.id))",Map.of("id",id),Long.class);
    }
    private User lockPair(String actor,String id) {
        if(actor.equals(id))throw new BadRequestException("O‘zingiz bilan bu amalni bajara olmaysiz");
        if(id==null||id.isBlank()||id.length()>255)throw notFound();
        users.findForSecurityChange(lo(actor,id)).filter(User::canAuthenticate).orElseThrow(ProfileService::notFound);
        users.findForSecurityChange(hi(actor,id)).filter(User::canAuthenticate).orElseThrow(ProfileService::notFound);
        return target(actor,id);
    }
    @Transactional
    public ProfileDto contact(String actor,String id,boolean add) {
        limits.check(actor,ChatAbuseLimits.Kind.MUTATE);User u=lockPair(actor,id);
        if(add){if(!contacts.existsByUserIdAndContactUserId(actor,id))contacts.save(UserContact.builder().userId(actor).contactUserId(id).build());}
        else contacts.deleteByUserIdAndContactUserId(actor,id);
        em.flush();return render(u,actor);
    }
    @Transactional
    public ProfileDto follow(String actor,String id,boolean add){
        limits.check(actor,ChatAbuseLimits.Kind.MUTATE);User u=lockPair(actor,id);
        if(add){if(!follows(actor,id))em.persist(new ProfileFollow(actor,id));}
        else em.createQuery("delete from ProfileFollow f where f.followerId=:a and f.followedId=:b").setParameter("a",actor).setParameter("b",id).executeUpdate();
        em.flush();return render(u,actor);
    }
    @Transactional
    public ProfileDto friend(String actor,String id,String action){
        limits.check(actor,"request".equals(action)?ChatAbuseLimits.Kind.INVITE:ChatAbuseLimits.Kind.MUTATE);
        User u=lockPair(actor,id);ProfileFriendship f=friendship(actor,id).orElse(null);LocalDateTime now=AppTime.nowUtc();
        switch(action){
            case "request" -> {
                if(f==null){f=new ProfileFriendship(actor,id,now);em.persist(f);}
                else if(f.getState()==State.PENDING||f.getState()==State.ACCEPTED){/* idempotent, opposite request remains incoming */}
                else {
                    if(f.getState()==State.DECLINED&&f.getUpdatedAt().plusHours(24).isAfter(now)&&f.getRequesterId().equals(actor))
                        throw new ConflictException("So‘rov rad etilgan; keyinroq urinib ko‘ring");
                    f.setRequesterId(actor);f.setState(State.PENDING);f.setUpdatedAt(now);
                }
            }
            case "accept","decline" -> {
                if(f==null||f.getRequesterId().equals(actor))throw new ConflictException("Kiruvchi so‘rov mavjud emas");
                State next="accept".equals(action)?State.ACCEPTED:State.DECLINED;
                if(f.getState()!=next){if(f.getState()!=State.PENDING)throw new ConflictException("So‘rov kutilmoqda emas");f.setState(next);f.setUpdatedAt(now);}
            }
            case "cancel" -> {
                if(f==null||!f.getRequesterId().equals(actor))throw new ConflictException("Chiquvchi so‘rov mavjud emas");
                if(f.getState()!=State.CANCELLED){if(f.getState()!=State.PENDING)throw new ConflictException("So‘rov kutilmoqda emas");f.setState(State.CANCELLED);f.setUpdatedAt(now);}
            }
            case "remove" -> {if(f!=null&&f.getState()==State.ACCEPTED){f.setState(State.REMOVED);f.setUpdatedAt(now);}else if(f!=null&&f.getState()==State.PENDING)throw new ConflictException("Do‘stlik hali tasdiqlanmagan");}
            default -> throw new BadRequestException("Noto‘g‘ri do‘stlik amali");
        }
        em.flush();return render(u,actor);
    }
    // Search is a DB projection: hidden names cannot match queries or affect result counts.
    // Nested derived tables also preserve bind order in H2; avoid parameterized nested CTEs.
    private static final String DIRECTORY_FROM="""
        from (

          select id,
            case when name_audience='ALL' or (name_audience='CONTACTS' and contact_access) or (name_audience='WORKSPACE' and workspace_access) then name end as name,
            case when full_audience='ALL' or (full_audience='CONTACTS' and contact_access) or (full_audience='WORKSPACE' and workspace_access) then full_name end as full_name,
            case when online_audience='ALL' or (online_audience='CONTACTS' and contact_access) or (online_audience='WORKSPACE' and workspace_access) then true else false end as presence_allowed,
            case when online_audience='ALL' or (online_audience='CONTACTS' and contact_access) or (online_audience='WORKSPACE' and workspace_access) then profile_online else false end as profile_online,
            case when seen_audience='ALL' or (seen_audience='CONTACTS' and contact_access) or (seen_audience='WORKSPACE' and workspace_access) then last_seen_at end as seen_at
                    from (

          select u.id,u.name,u.full_name,u.last_seen_at,coalesce(pr.is_online,false) as profile_online,
            coalesce(vo.audience,'SELF') as online_audience,coalesce(vs.audience,'SELF') as seen_audience,
            coalesce(vn.audience,'ALL') as name_audience,coalesce(vf.audience,'ALL') as full_audience,
            (exists(select 1 from user_contacts c where c.user_id=u.id and c.contact_user_id=:actor)
             or exists(select 1 from profile_friendships f where f.state='ACCEPTED' and
               ((f.low_id=u.id and f.high_id=:actor) or (f.high_id=u.id and f.low_id=:actor)))) as contact_access,
            exists(select 1 from workspaces w where w.deleted_at is null
              and (w.owner_id=u.id or exists(select 1 from workspace_members m where m.workspace_id=w.id and m.user_id=u.id))
              and (w.owner_id=:actor or exists(select 1 from workspace_members m where m.workspace_id=w.id and m.user_id=:actor))) as workspace_access
          from users u
          left join profile_visibility vn on vn.user_id=u.id and vn.field_name='name'
          left join profile_visibility vf on vf.user_id=u.id and vf.field_name='fullName'
          left join profile_visibility vo on vo.user_id=u.id and vo.field_name='online'
          left join profile_visibility vs on vs.user_id=u.id and vs.field_name='lastSeenAt'
          left join user_presence pr on pr.user_id=u.id
          where u.id<>:actor and u.deleted_at is null and u.blocked=false and not exists(
            select 1 from chat_blocks b where (b.blocker_id=u.id and b.blocked_id=:actor) or (b.blocker_id=:actor and b.blocked_id=u.id))
                  ) scope
        ) visible
        """;
    private static final String LEGACY_SELECT="select id,name,full_name,profile_online,seen_at ";
    private static final String HAS_VISIBLE_IDENTITY="(name is not null or full_name is not null)";
    private static ChatUserDto directoryRow(java.sql.ResultSet r,int index)throws java.sql.SQLException{
        String name=r.getString("name"),full=r.getString("full_name");
        java.sql.Timestamp seen=r.getTimestamp("seen_at");
        return ChatUserDto.builder().id(r.getString("id")).name(name==null?"":name)
            .fullName(full!=null?full:name==null?"":name).online(r.getBoolean("profile_online"))
            .lastSeenAt(seen==null?null:seen.toLocalDateTime()).build();
    }
    /** Known contacts/conversations retain their established identity, but never bypass activity visibility. */
    public record LegacyPresence(boolean online, LocalDateTime lastSeenAt) {}
    @Transactional(readOnly=true)
    public Map<String,LegacyPresence> legacyPresence(String actor,Collection<String> subjectIds) {
        if(subjectIds.isEmpty()) return Map.of();
        var ids=new ArrayList<>(new LinkedHashSet<>(subjectIds));
        Map<String,LegacyPresence> result=new HashMap<>();
        for(int offset=0;offset<ids.size();offset+=250){
            var batch=ids.subList(offset,Math.min(ids.size(),offset+250));
            jdbc.query("select id,profile_online,seen_at "+DIRECTORY_FROM+" where id in (:ids)",
                Map.of("actor",actor,"ids",batch),r->{
                    var seen=r.getTimestamp("seen_at");
                    result.put(r.getString("id"),new LegacyPresence(r.getBoolean("profile_online"),seen==null?null:seen.toLocalDateTime()));
                });
        }
        return result;
    }
    @Transactional(readOnly=true)
    public Set<String> legacyOnline(String actor) {
        limits.check(actor,ChatAbuseLimits.Kind.READ);
        Set<String> result=new HashSet<>(jdbc.queryForList("select name "+DIRECTORY_FROM+
                " where profile_online=true and name is not null",Map.of("actor",actor),String.class));
        // Preserve the legacy caller's own presence without exposing another account.
        users.findById(actor).filter(User::canAuthenticate).ifPresent(u->{
            if(presence.findById(actor).map(UserPresence::isOnline).orElse(false))result.add(u.getName());
        });
        return result;
    }
    /** Both username and presence must be visible, for online AND offline events. */
    @Transactional(readOnly=true)
    public boolean canReceiveLegacyPresence(String actor,String username){
        if(username==null||username.isBlank()||username.length()>255)return false;
        Long count=jdbc.queryForObject("select count(*) "+DIRECTORY_FROM+
            " where name=:username and presence_allowed=true",Map.of("actor",actor,"username",username),Long.class);
        return count!=null&&count>0;
    }
    /** Original list contract (no paging), but only discoverable profiles and allowed metadata. */
    @Transactional(readOnly=true)
    public List<ChatUserDto> legacyDirectory(String actor){
        limits.check(actor,ChatAbuseLimits.Kind.READ);
        return jdbc.query(LEGACY_SELECT+DIRECTORY_FROM+"where "+HAS_VISIBLE_IDENTITY+" order by coalesce(name,full_name),id",
                Map.of("actor",actor),ProfileService::directoryRow);
    }
    /** Existing paged chat directory with policy applied before search or result counting. */
    @Transactional(readOnly=true)
    public Page<ChatUserDto> legacyDirectorySearch(String actor,String q,Pageable page){
        limits.check(actor,ChatAbuseLimits.Kind.READ);
        if(q==null||q.length()>80)throw new BadRequestException("Qidiruv matni yaroqsiz");
        String term=q.strip().toLowerCase(Locale.ROOT);if(term.startsWith("@"))term=term.substring(1);
        String pattern="%"+term.replace("!","!!").replace("%","!%").replace("_","!_")+"%";
        PageRequest p=PageRequest.of(page.getPageNumber(),Math.min(page.getPageSize(),100));
        Map<String,Object> params=Map.of("actor",actor,"pattern",pattern,"size",p.getPageSize(),"offset",p.getOffset());
        String filter=HAS_VISIBLE_IDENTITY+" and (lower(name) like :pattern escape '!' or lower(full_name) like :pattern escape '!')";
        List<ChatUserDto> result=jdbc.query(LEGACY_SELECT+DIRECTORY_FROM+"where "+filter+
                " order by coalesce(name,full_name),id limit :size offset :offset",params,ProfileService::directoryRow);
        long count=jdbc.queryForObject("select count(*) "+DIRECTORY_FROM+" where "+filter,params,Long.class);
        return new PageImpl<>(result,p,count);
    }
    @Transactional(readOnly=true)
    public Page<Summary> search(String actor,String q,int page,int size) {
        limits.check(actor,ChatAbuseLimits.Kind.READ);
        if(q==null||q.length()>80||page<0||page>1000||size<1||size>50)throw new BadRequestException("Qidiruv parametrlari yaroqsiz");
        String term=q.strip().toLowerCase(Locale.ROOT); boolean exact=term.startsWith("@");if(exact)term=term.substring(1).strip();
        PageRequest p=PageRequest.of(page,size);if(term.isEmpty())return Page.empty(p);
        String filter=exact?"lower(name)=:term":"(lower(name) like :pattern escape '!' or lower(full_name) like :pattern escape '!')";
        String escaped="%"+term.replace("!","!!").replace("%","!%").replace("_","!_")+"%";
        Map<String,Object> params=Map.of("actor",actor,"term",term,"pattern",escaped,"size",size,"offset",p.getOffset());
        List<Summary> data=jdbc.query("select id,name,full_name "+DIRECTORY_FROM+" where "+filter+
            " order by coalesce(name,full_name),id limit :size offset :offset",params,(r,i)->new Summary(r.getString("id"),r.getString("name"),r.getString("full_name"),null));
        long count=jdbc.queryForObject("select count(*) "+DIRECTORY_FROM+" where "+filter,params,Long.class);
        return new PageImpl<>(data,p,count);
    }
}
