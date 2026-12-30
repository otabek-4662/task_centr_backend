package com.taskcenter.audit;

import com.taskcenter.dto.CommentCreateRequest;
import com.taskcenter.dto.GitHubPushEventDto;
import com.taskcenter.dto.GitHubPushEventDto.Commit;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import com.taskcenter.service.*;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import java.time.Clock;
import java.util.*;
import java.util.function.Supplier;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql=false,properties={"logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF","spring.jpa.properties.hibernate.generate_statistics=true"})
@ActiveProfiles("test")
class BackendOtherNPlusOneTest {
    @Autowired EntityManager em;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;
    @Autowired WorkspaceMemberRepository members;
    @Autowired TaskRepository tasks;
    @Autowired ColumnRepository columns;
    @Autowired AttachmentRepository attachments;
    @Autowired TaskActivityRepository activities;
    @Autowired CommentRepository comments;
    @Autowired NotificationRepository notifications;

    Statistics start() {
        em.flush(); em.clear();
        Statistics st = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        st.setStatisticsEnabled(true);
        st.clear();
        return st;
    }
    User user(String name, long telegram, boolean blocked) {
        User u = User.builder().name(name).password("fixture").fullName(name).role(User.Role.USER)
                .telegramChatId(telegram).telegramNotifyComments(true).blocked(blocked).build();
        em.persist(u);
        return u;
    }
    Workspace workspace(User owner, String title) {
        Workspace w = Workspace.builder().title(title).ownerId(owner.getId()).build(); em.persist(w); return w;
    }
    void member(Workspace w, User u) {
        em.persist(WorkspaceMember.builder().workspaceId(w.getId()).userId(u.getId()).role(WorkspaceRole.MEMBER).build());
    }
    BoardColumn column(Workspace ws, String title, boolean done, int order) {
        BoardColumn c = BoardColumn.builder().workspaceId(ws.getId()).title(title).isDone(done).order(order).build();
        em.persist(c); return c;
    }
    Task task(Workspace w, BoardColumn c, String publicId) {
        Task t = Task.builder().id(UUID.randomUUID().toString()).publicId(publicId).workspaceId(w.getId()).columnId(c.getId())
                .title(publicId).lexoRank(publicId).build(); em.persist(t); return t;
    }
    AdminServiceImpl admin() {
        return new AdminServiceImpl(users,workspaces,members,tasks,attachments,null,null,null,activities);
    }
    @Test
    void unreadNotificationCountIncludesItemsBeyondTheNewestPageWithoutCountingOtherUsers() {
        User owner = user("notification-owner", 481L, false);
        User other = user("notification-other", 482L, false);
        var startTime = java.time.LocalDateTime.of(2026, 12, 1, 0, 0);
        em.persist(Notification.builder().userId(owner.getId()).title("Earlier unread")
                .message("Check the board").type("TEST").createdAt(startTime).build());
        em.persist(Notification.builder().userId(other.getId()).title("Another user's unread")
                .message("Private notice").type("TEST").createdAt(startTime).build());
        for (int i = 1; i <= 30; i++) {
            em.persist(Notification.builder().userId(owner.getId()).title("Read " + i)
                    .message("Read").type("TEST").read(true).createdAt(startTime.plusMinutes(i)).build());
        }
        em.flush();
        var service = new NotificationService(notifications, users, mock(WebSocketNotifier.class), em);
        Sort newestFirst = Sort.by(Sort.Direction.DESC, "createdAt", "id");
        var newest = service.getUserNotifications(owner, PageRequest.of(0, 30, newestFirst));
        assertThat(newest.getContent()).allMatch(com.taskcenter.dto.NotificationDto::isRead);
        assertThat(newest.getTotalPages()).isEqualTo(2);
        assertThat(service.getUserNotifications(owner, PageRequest.of(1, 30, newestFirst)).getContent())
                .extracting(com.taskcenter.dto.NotificationDto::getTitle).containsExactly("Earlier unread");
        var unread = service.getUnreadNotifications(owner, PageRequest.of(0, 1, newestFirst));
        assertThat(unread.getTotalElements()).isEqualTo(1);
        assertThat(unread.getContent()).extracting(com.taskcenter.dto.NotificationDto::getTitle)
                .containsExactly("Earlier unread");
    }

    @Test void adminPagesStayBoundedAndPreserveZeroOwnerAndTaskCounts() {
        for (int i=0;i<55;i++) {
            User u = user("adminfixture"+i,10000+i,false);
            Workspace w=workspace(u,"adminfixture"+i);
            if(i%2==0) {
                member(w,u);
                BoardColumn c=column(w,"Todo",false,1);
                task(w,c,"ADM-"+i);
            }
        }
        for(int n:new int[]{1,10,20,50}){
            var pageable=PageRequest.of(0,n,Sort.by("name"));
            Statistics st=start(); var uu=admin().getUsers("adminfixture",pageable);
            long userStatements=st.getPrepareStatementCount();
            assertThat(uu.getContent()).hasSize(n);
            assertThat(uu.getTotalElements()).isEqualTo(55);
            assertThat(uu.getContent()).allSatisfy(u->assertThat(u.getWorkspaceCount()).isEqualTo(Integer.parseInt(u.getName().substring(12))%2==0?1:0));
            st=start(); var ww=admin().getWorkspaces("adminfixture",PageRequest.of(0,n,Sort.by("title")));
            long workspaceStatements=st.getPrepareStatementCount();
            assertThat(ww.getContent()).hasSize(n); assertThat(ww.getTotalElements()).isEqualTo(55);
            assertThat(ww.getContent()).allSatisfy(w->{
                int wanted=Integer.parseInt(w.getName().substring(12))%2==0?1:0;
                assertThat(w.getMemberCount()).isEqualTo(wanted); assertThat(w.getTaskCount()).isEqualTo(wanted);
                assertThat(w.getOwnerName()).isEqualTo(w.getName());
            });
            System.out.printf("FIX_ADMIN n=%d users=%d workspaces=%d%n",n,userStatements,workspaceStatements);
            assertThat(userStatements).isLessThanOrEqualTo(3);
            assertThat(workspaceStatements).isLessThanOrEqualTo(5);
        }
    }
    @Test void commentMentionsOnlyActiveWorkspaceRecipientsWithBoundedLookup() {
        User owner = user("mentionowner",11001,false);
        Workspace w = workspace(owner,"comment fixture");
        User actor = user("mentionactor",11002,false); member(w,actor);
        User outsider = user("mentionoutsider",11003,false);
        User blocked = user("mentionblocked",11004,true); member(w,blocked);
        BoardColumn todo = column(w,"Todo",false,1);
        Task task = task(w,todo,"MNT-1");
        StringBuilder content=new StringBuilder("@mentionactor @mentionowner @mentionowner @mentionoutsider @mentionblocked @nobody");
        Set<String> wanted = new HashSet<>(); wanted.add(owner.getId());
        for(int i=0;i<30;i++){
            User u = user("mp"+i,11100+i,false);member(w,u);
            content.append(" @").append(u.getName());wanted.add(u.getId());
        }
        var wsNotifier=mock(WebSocketNotifier.class);
        var publisher=mock(ApplicationEventPublisher.class); // no actual external Telegram activity
        var ns=new NotificationService(notifications,users,wsNotifier,em);
        var tg=new TelegramNotificationService(publisher,tasks,users,Clock.systemUTC(),"https://example.invalid");
        var svc=new CommentService(comments,tasks,new WorkspaceAuthorizationService(workspaces,members),ns,tg);
        String id=task.getId(), actorId=actor.getId();
        start(); actor=users.findById(actorId).orElseThrow();
        Statistics st=em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();st.clear();
        svc.addComment(id,CommentCreateRequest.builder().content(content.toString()).build(),actor);
        em.flush();
        long lookup=st.getQueryExecutionCount();
        System.out.printf("FIX_MENTIONS rows=%d selectJPQL=%d%n",wanted.size(),lookup);
        var rows=em.createQuery("select n from Notification n where n.referenceId = :id",Notification.class).setParameter("id",id).getResultList();
        assertThat(rows).extracting(Notification::getUserId).containsExactlyInAnyOrderElementsOf(wanted);
        verify(publisher,times(wanted.size())).publishEvent(any(TelegramMessageEvent.class));
        assertThat(lookup).isLessThanOrEqualTo(8);
    }
    @Test void webhookBatchesLookupsButPreservesCommentPerReference() {
        User owner=user("webhookowner",12001,false);
        Workspace w=workspace(owner,"webhook fixture");
        BoardColumn todo=column(w,"Todo",false,1),done=column(w,"Done",true,2);
        List<Commit> commits=new ArrayList<>();
        for(int i=0;i<20;i++){
            task(w,todo,"HOOK-"+i);
            Commit c=new Commit();c.setId("fixture"+i);c.setMessage("fixes HOOK-"+i+" resolves HOOK-"+i);c.setUrl("https://example.invalid/commit/"+i);
            commits.add(c);
        }
        var event=new GitHubPushEventDto();event.setCommits(commits);
        var notifier=mock(WebSocketNotifier.class);
        String workspaceId=w.getId(), doneId=done.getId();
        Statistics st=start();
        new WebhookService(tasks,columns,comments,workspaces,notifier,"fixture-secret").processGitHubPushEvent(event);
        em.flush();
        long queryCount=st.getQueryExecutionCount();
        System.out.printf("FIX_WEBHOOK refs=40 distinct=20 selectJPQL=%d%n",queryCount);
        assertThat(em.createQuery("select t from Task t where t.workspaceId=:id",Task.class).setParameter("id",workspaceId).getResultList())
                .hasSize(20).allSatisfy(t->assertThat(t.getColumnId()).isEqualTo(doneId));
        assertThat(em.createQuery("select count(c) from Comment c",Long.class).getSingleResult()).isEqualTo(40L);
        verify(notifier,times(60)).notifyWorkspace(eq(workspaceId),any());
        assertThat(queryCount).isLessThanOrEqualTo(4);
    }
}
