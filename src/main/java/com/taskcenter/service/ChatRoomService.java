package com.taskcenter.service;

import com.taskcenter.exception.*;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.UUID;
import static com.taskcenter.model.ChatGroupMember.Role.*;
import static com.taskcenter.model.ChatGroupMember.State.*;

@Service
@RequiredArgsConstructor
public class ChatRoomService {
    public static final int INVITE=1, APPROVE=2, REMOVE=4, DELETE_MESSAGES=8, PIN=16;
    public static final int ALL_ADMIN_RIGHTS=INVITE|APPROVE|REMOVE|DELETE_MESSAGES|PIN;
    private final ChatGroupRepository groups;
    private final ChatGroupMemberRepository members;
    private final WorkspaceRepository workspaces;
    private final WorkspaceMemberRepository workspaceMembers;
    private final UserRepository users;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private org.springframework.jdbc.core.JdbcTemplate db;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatAbuseLimits abuse;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private org.springframework.beans.factory.ObjectProvider<org.springframework.messaging.simp.SimpMessagingTemplate> brokers;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private org.springframework.beans.factory.ObjectProvider<ChatModerationHistory> moderation;

    public record Settings(@NotBlank @Size(max=80) String title,@Size(max=500) String description,
                           boolean publicGroup,boolean approvalRequired,boolean fullHistory,
                           boolean memberWrite,boolean memberFiles,boolean memberReactions,
                           boolean memberInvite,boolean memberPin) {}
    public record GroupView(String id,String ownerId,Settings settings,LocalDateTime createdAt) {}
    public record MemberAccess(boolean owner,int rights,LocalDateTime historyFrom,
                               boolean canWrite,boolean canFiles,boolean canReact,
                               boolean canInvite,boolean canPin) {}
    public record GroupDetails(GroupView group,MemberAccess access) {}
    public record WorkspaceView(String id,String title,String ownerId) {}
    public record MemberView(String userId,String name,String fullName,String role,String state,int rights,LocalDateTime joinedAt) {}

    @Transactional
    public GroupView create(String actor,Settings settings) {
        if(abuse!=null) abuse.check(actor,ChatAbuseLimits.Kind.CREATE);
        if(db!=null) {users.flush();ChatSendIdempotency.lockAccount(db,actor);}
        requireActiveAccount(actor);
        ChatGroup group=new ChatGroup(); group.setId(UUID.randomUUID().toString());
        group.setOwnerId(actor); group.setCreatedAt(AppTime.nowUtc());
        apply(group,settings); groups.save(group);
        var member=newMember(group.getId(),actor); member.setRole(OWNER);
        activate(member); members.save(member);
        changed(group.getId(),actor);
        return view(group);
    }

    @Transactional
    public GroupView configure(String id,String actor,Settings settings) {
        var group=lock(id);
        requireOwner(group,actor);
        apply(group,settings);
        audit(id,actor,"SETTINGS_CHANGED",id);changed(id,actor);
        return view(group);
    }

    @Transactional
    public String requestJoin(String id,String actor) {
        requireActiveAccount(actor);
        var group=lock(id);
        if (!group.isPublicGroup()) throw denied();
        var member=member(id,actor);
        if (member.getState()==REMOVED || member.getState()==INVITED) throw denied();
        if (member.getState()==ACTIVE) return ACTIVE.name();
        if (group.isApprovalRequired()) member.setState(REQUESTED);
        else activate(member);
        members.save(member);changed(id,actor);
        return member.getState().name();
    }

    @Transactional
    public void invite(String id,String actor,String target) {
        if(abuse!=null) abuse.check(actor,ChatAbuseLimits.Kind.INVITE);
        requireActiveAccount(actor);
        var group=lock(id);
        var access=access(group,active(id,actor));
        if (!access.canInvite()) throw denied();
        var locked=ChatBlockService.lockUsers(users,actor,target);
        if(locked.get(actor)==null||!locked.get(actor).canAuthenticate()||locked.get(target)==null||
                !locked.get(target).canAuthenticate()||users.chatBlocked(actor,target))throw denied();
        var member=member(id,target);
        if (member.getState()==ACTIVE || member.getState()==INVITED) return;
        member.setState(INVITED); member.setInvitedById(actor); member.setRole(MEMBER); member.setRights(0); member.setJoinedAt(null);
        members.save(member);
        audit(id,actor,"MEMBER_INVITED",target);changed(id,actor,target);
    }

    @Transactional
    public void acceptInvitation(String id,String actor) {
        requireActiveAccount(actor);
        lock(id);
        var member=members.findByGroupIdAndUserId(id,actor).orElseThrow(ChatRoomService::denied);
        if (member.getState()==ACTIVE) return;
        if(member.getState()!=INVITED)throw denied();
        if(member.getInvitedById()!=null){
            ChatBlockService.lockUsers(users,actor,member.getInvitedById());
            if(users.chatBlocked(actor,member.getInvitedById()))throw denied();
        }
        activate(member); members.save(member);changed(id,actor);
    }

    @Transactional
    public void approve(String id,String actor,String target) {
        var group=lock(id);
        requireRight(group,actor,APPROVE); requireActiveAccount(target);
        var member=members.findByGroupIdAndUserId(id,target).orElseThrow(ChatRoomService::denied);
        if (member.getState()==ACTIVE) return;
        if (member.getState()!=REQUESTED) throw denied();
        activate(member); members.save(member);
        audit(id,actor,"MEMBER_APPROVED",target);changed(id,actor,target);
    }

    @Transactional
    public void remove(String id,String actor,String target) {
        var group=lock(id);
        requireRight(group,actor,REMOVE);
        var subject=members.findByGroupIdAndUserId(id,target).orElseThrow(ChatRoomService::denied);
        if (subject.getRole()==OWNER || (subject.getRole()==ADMIN && !group.getOwnerId().equals(actor))) throw denied();
        if(subject.getState()==REMOVED) return;
        subject.setState(REMOVED); subject.setRole(MEMBER);subject.setRights(0);subject.setJoinedAt(null);
        audit(id,actor,"MEMBER_REMOVED",target);changed(id,actor,target);
    }

    @Transactional
    public void leave(String id,String actor) {
        lock(id);
        var subject=members.findByGroupIdAndUserId(id,actor).orElseThrow(ChatRoomService::denied);
        if (subject.getRole()==OWNER || subject.getState()==REMOVED) throw denied();
        subject.setState(LEFT);subject.setRole(MEMBER);subject.setRights(0);subject.setJoinedAt(null);changed(id,actor);
    }

    @Transactional
    public void setAdmin(String id,String actor,String target,int rights) {
        var group=lock(id); requireOwner(group,actor);
        if (rights<0 || (rights & ~ALL_ADMIN_RIGHTS)!=0) throw new BadRequestException("Admin huquqlari yaroqsiz");
        var subject=active(id,target);
        if (subject.getRole()==OWNER) throw denied();
        if(subject.getRights()==rights) return;
        subject.setRole(rights==0?MEMBER:ADMIN);subject.setRights(rights);
        audit(id,actor,"ADMIN_RIGHTS_CHANGED",target);changed(id,actor,target);
    }

    @Transactional
    public void transferOwner(String id,String actor,String target) {
        if(actor.equals(target)) throw new BadRequestException("Yangi egani tanlang");
        // Retirement locks the user before checking groups. Lock prospective owner before group.
        if(db!=null) {users.flush();ChatSendIdempotency.lockAccount(db,target);}
        requireActiveAccount(target);
        var group=lock(id);
        requireOwner(group,actor);
        var previous=active(id,actor);
        var next=active(id,target);
        previous.setRole(MEMBER);previous.setRights(0);
        next.setRole(OWNER);next.setRights(0);
        group.setOwnerId(target);
        audit(id,actor,"OWNER_TRANSFERRED",target);changed(id,actor,target);
    }
    @Transactional(readOnly=true)
    public GroupDetails details(String id,String actor) {
        requireActiveAccount(actor);
        var group=find(id);return new GroupDetails(view(group),access(group,active(id,actor)));
    }
    private void changed(String id,String... users) {
        var broker=brokers==null?null:brokers.getIfAvailable();
        if(broker==null) return;
        var event=com.taskcenter.dto.ChatEvent.of("ROOM_CHANGED",java.util.Map.of("kind","GROUP","roomId",id));
        AfterCommit.publish(()->{
            broker.convertAndSend(com.taskcenter.config.ChatRoomTopic.destination(ChatMessageType.GROUP,id),event);
            for(String user:new java.util.HashSet<>(java.util.List.of(users))) broker.convertAndSendToUser(user,"/queue/chat-events",event);
        });
    }
    private void audit(String id,String actor,String action,String target) {
        var history=moderation==null?null:moderation.getIfAvailable();
        if(history!=null) history.record(ChatMessageType.GROUP,id,actor,action,target,null);
    }
    @Transactional(readOnly=true)
    public boolean canReceive(ChatMessageType kind,String id,String actor) {
        if (kind==ChatMessageType.GROUP) return members.existsByGroupIdAndUserIdAndState(id,actor,ACTIVE);
        if (kind==ChatMessageType.WORKSPACE) return workspaces.canReceive(id,actor);
        return false;
    }

    @Transactional(readOnly=true)
    public MemberAccess requireGroupMember(String id,String actor) {
        requireActiveAccount(actor);
        return access(find(id),active(id,actor));
    }

    @Transactional
    public MemberAccess lockGroupMember(String id,String actor) {
        lock(id);
        return requireGroupMember(id,actor);
    }

    @Transactional
    public MemberAccess lockWorkspaceMember(String id,String actor) {
        var ws=workspaces.lockForMutation(id).orElseThrow(ChatRoomService::denied);
        if(!actor.equals(ws.getOwnerId())) workspaceMembers.lockForChat(id,actor).orElseThrow(ChatRoomService::denied);
        return requireWorkspaceMember(id,actor);
    }

    @Transactional(readOnly=true)
    public MemberAccess requireWorkspaceMember(String id,String actor) {
        requireActiveAccount(actor);
        var ws=workspaces.findById(id).orElseThrow(ChatRoomService::denied);
        boolean owner=actor.equals(ws.getOwnerId());
        if (!owner && !workspaces.canReceive(id,actor)) throw denied();
        return new MemberAccess(owner,owner?ALL_ADMIN_RIGHTS:0,null,true,true,true,false,owner);
    }

    @Transactional(readOnly=true)
    public Page<WorkspaceView> workspaceRooms(String actor,Pageable page) {
        requireActiveAccount(actor);
        return workspaces.findByOwnerIdOrMemberUserIdPaginated(actor,bounded(page))
                .map(w->new WorkspaceView(w.getId(),w.getTitle(),w.getOwnerId()));
    }

    @Transactional(readOnly=true)
    public Page<GroupView> invitations(String actor,Pageable page) {
        requireActiveAccount(actor);
        return groups.invitations(actor,bounded(page)).map(ChatRoomService::view);
    }

    @Transactional(readOnly=true)
    public Page<GroupView> mine(String actor,Pageable page) {
        requireActiveAccount(actor);
        return groups.mine(actor,bounded(page)).map(ChatRoomService::view);
    }

    @Transactional(readOnly=true)
    public Page<GroupView> discover(String actor,String query,Pageable page) {
        requireActiveAccount(actor);
        if (query==null || query.length()>80) throw new BadRequestException("Qidiruv matni yaroqsiz");
        return groups.discover(query.trim(),bounded(page)).map(ChatRoomService::view);
    }

    @Transactional(readOnly=true)
    public Page<MemberView> roster(String id,String actor,Pageable page) {
        requireGroupMember(id,actor);
        return memberViews(members.findByGroupIdAndState(id,ACTIVE,PageRequest.of(page.getPageNumber(),Math.min(100,page.getPageSize()),Sort.by("id"))));
    }

    @Transactional(readOnly=true)
    public Page<MemberView> pending(String id,String actor,Pageable page) {
        var group=find(id);requireRight(group,actor,APPROVE);
        return memberViews(members.findByGroupIdAndState(id,REQUESTED,PageRequest.of(page.getPageNumber(),Math.min(100,page.getPageSize()),Sort.by("id"))));
    }

    private Page<MemberView> memberViews(Page<ChatGroupMember> page) {
        var ids=page.stream().map(ChatGroupMember::getUserId).collect(java.util.stream.Collectors.toSet());
        var people=ids.isEmpty()?java.util.Map.<String,User>of():users.findByIdIn(ids).stream().collect(java.util.stream.Collectors.toMap(User::getId,u->u));
        return page.map(m->{var u=people.get(m.getUserId());
            return new MemberView(m.getUserId(),u==null?User.DELETED_NAME:u.getName(),u==null?User.DELETED_NAME:u.getFullName(),
                    m.getRole().name(),m.getState().name(),m.getRights(),m.getJoinedAt());});
    }
    private void requireActiveAccount(String id) {
        if (id==null || users.findById(id).filter(User::canAuthenticate).isEmpty()) throw denied();
    }
    private ChatGroup lock(String id) { return groups.lock(id).orElseThrow(ChatRoomService::denied); }
    private ChatGroup find(String id) { return groups.findById(id).orElseThrow(ChatRoomService::denied); }
    private ChatGroupMember active(String id,String userId) {
        return members.findByGroupIdAndUserId(id,userId).filter(m->m.getState()==ACTIVE).orElseThrow(ChatRoomService::denied);
    }
    private ChatGroupMember member(String id,String target) {
        return members.findByGroupIdAndUserId(id,target).orElseGet(()->newMember(id,target));
    }
    private static ChatGroupMember newMember(String id,String userId) {
        var member=new ChatGroupMember();member.setId(UUID.randomUUID().toString());member.setGroupId(id);
        member.setUserId(userId);member.setRole(MEMBER);member.setRights(0);
        return member;
    }
    private static void activate(ChatGroupMember m) {
        m.setState(ACTIVE);m.setJoinedAt(AppTime.nowUtc());m.setInvitedById(null);
    }
    private void requireOwner(ChatGroup group,String actor) {
        requireActiveAccount(actor);
        if (!group.getOwnerId().equals(actor) || active(group.getId(),actor).getRole()!=OWNER) throw denied();
    }
    private void requireRight(ChatGroup group,String actor,int right) {
        requireActiveAccount(actor);
        var member=active(group.getId(),actor);
        if (member.getRole()!=OWNER && (member.getRights() & right)==0) throw denied();
    }
    private static MemberAccess access(ChatGroup group,ChatGroupMember member) {
        boolean owner=member.getRole()==OWNER;
        int rights=owner?ALL_ADMIN_RIGHTS:member.getRights();
        boolean elevated=owner || member.getRole()==ADMIN;
        return new MemberAccess(owner,rights,(owner||group.isFullHistory())?null:member.getJoinedAt(),
                elevated||group.isMemberWrite(),elevated||group.isMemberFiles(),elevated||group.isMemberReactions(),
                owner||(rights&INVITE)!=0||group.isMemberInvite(),owner||(rights&PIN)!=0||group.isMemberPin());
    }
    private static void apply(ChatGroup g,Settings s) {
        if (s==null || s.title()==null || s.title().isBlank() || s.title().length()>80 || (s.description()!=null&&s.description().length()>500))
            throw new BadRequestException("Guruh nomi yoki tavsifi yaroqsiz");
        g.setTitle(s.title().trim());g.setDescription(s.description()==null?"":s.description().trim());
        g.setPublicGroup(s.publicGroup());g.setApprovalRequired(s.approvalRequired());g.setFullHistory(s.fullHistory());
        g.setMemberWrite(s.memberWrite());g.setMemberFiles(s.memberFiles());g.setMemberReactions(s.memberReactions());
        g.setMemberInvite(s.memberInvite());g.setMemberPin(s.memberPin());
    }
    private static GroupView view(ChatGroup g) {
        return new GroupView(g.getId(),g.getOwnerId(),new Settings(g.getTitle(),g.getDescription(),g.isPublicGroup(),
                g.isApprovalRequired(),g.isFullHistory(),g.isMemberWrite(),g.isMemberFiles(),g.isMemberReactions(),g.isMemberInvite(),g.isMemberPin()),g.getCreatedAt());
    }
    private static Pageable bounded(Pageable page) {
        return PageRequest.of(page.getPageNumber(),Math.min(100,page.getPageSize()));
    }
    private static ForbiddenException denied() { return new ForbiddenException("Bu chat uchun ruxsat yo‘q"); }
}
