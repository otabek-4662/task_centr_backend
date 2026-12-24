package com.taskcenter.audit;

import com.taskcenter.dto.*;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import com.taskcenter.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;
import java.io.ByteArrayOutputStream;
import java.util.zip.GZIPOutputStream;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

// Isolated H2 JPA slice; no real data, no external calls or production mutations.
@DataJpaTest(showSql=false,properties={"logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF","spring.jpa.properties.hibernate.generate_statistics=true"})
@ActiveProfiles("test")
class TaskDependencyQueryRegressionTest {
 @Autowired EntityManager em;
 @Autowired TaskRepository tasks;
 @Autowired ColumnRepository cols;
 @Autowired WorkspaceRepository workspaces;
 @Autowired UserRepository users;
 @Autowired WorkspaceMemberRepository members;
 @Autowired SprintRepository sprints;
 @Autowired LabelRepository labels;
 @Autowired DirectionRepository directions;
 @Autowired TaskDependencyRepository dependencies;
 @Autowired AttachmentRepository attachments;
 @Autowired TaskActivityRepository activities;

 Statistics stats(){return em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();}
 WorkspaceAuthorizationService auth(){return new WorkspaceAuthorizationService(workspaces,members);}
 ColumnService columnService(){return new ColumnService(cols,tasks,auth(),null);}
 TaskService taskService(){return new TaskService(tasks,cols,sprints,auth(),null,null,null,null,null,users,labels,directions,Clock.systemUTC());}
 record Sample<T>(T value,long statements,long ms){}
 <T> Sample<T> count(Supplier<T> fn){
  em.flush();em.clear(); Statistics st=stats();st.setStatisticsEnabled(true);st.clear();
  long start=System.nanoTime();T result=fn.get();
  return new Sample<>(result,st.getPrepareStatementCount(),(System.nanoTime()-start)/1_000_000);
 }
 int bytes(Object obj) throws Exception{return new ObjectMapper().findAndRegisterModules().writeValueAsBytes(obj).length;}
 int gzip(Object obj) throws Exception{
  var buffer=new ByteArrayOutputStream();
  try(var gz=new GZIPOutputStream(buffer)){gz.write(new ObjectMapper().findAndRegisterModules().writeValueAsBytes(obj));}
  return buffer.size();
 }
 User newUser(String name){User u=User.builder().name(name).fullName(name).password("fixture").role(User.Role.USER).build();em.persist(u);return u;}
 record Board(String workspace,User owner,BoardColumn todo,BoardColumn done){}
 Board setupBoard(String id,int n){
  User owner=newUser("fixture-owner-"+id);
  Workspace ws=Workspace.builder().title("fixture-board-"+id).ownerId(owner.getId()).build();em.persist(ws);
  BoardColumn todo=BoardColumn.builder().workspaceId(ws.getId()).title("Todo").order(1).isDone(false).build();
  BoardColumn done=BoardColumn.builder().workspaceId(ws.getId()).title("Done").order(2).isDone(true).build();
  em.persist(todo);em.persist(done);
  Label label=Label.builder().workspaceId(ws.getId()).name("Fixture label").color("#123456").build();em.persist(label);
  Direction direction=Direction.builder().workspaceId(ws.getId()).name("Fixture direction").build();em.persist(direction);
  for(int i=0;i<n;i++){
   Task t=Task.builder().id(UUID.randomUUID().toString()).publicId(id+"-"+i).workspaceId(ws.getId())
    .columnId(i%3==0?done.getId():todo.getId()).title("Synthetic task "+i)
    .description("Synthetic description ".repeat(10)).lexoRank(String.format("%08d",i)).createdBy(owner.getId())
    .assignees(new HashSet<>(Set.of(owner))).watchers(new HashSet<>(Set.of(owner)))
    .labels(new HashSet<>(Set.of(label))).directions(new HashSet<>(Set.of(direction))).dueDate(LocalDate.of(2027,1,1)).build();
   t.getChecklistItems().add(TaskChecklistItem.builder().taskId(t.getId()).title("check "+i).isCompleted(i%2==0).build());
   em.persist(t);
  }
  em.flush();em.clear();
  return new Board(ws.getId(),owner,todo,done);
 }
 @Test void unblockedDependencyGrowth(){
  for(int n:new int[]{1,10,50}){
   Board b=setupBoard("D"+n,0);
   Task blocker=Task.builder().id(UUID.randomUUID().toString()).publicId("BLOCKER-"+n).workspaceId(b.workspace).columnId(b.done.getId()).title("Done").lexoRank("1").build();em.persist(blocker);
   for(int i=0;i<n;i++){
    Task target=Task.builder().id(UUID.randomUUID().toString()).publicId("TARGET-"+n+"-"+i).workspaceId(b.workspace).columnId(b.todo.getId()).title("Target").lexoRank(String.format("%08d",i)).build();em.persist(target);
    em.persist(TaskDependency.builder().taskId(target.getId()).dependsOnTaskId(blocker.getId()).build());
   }
   var sample=count(()->{new TaskDependencyService(dependencies,tasks,cols,auth(),null).notifyUnblockedTasksOnDone(blocker,b.owner);return n;});
   System.out.printf(Locale.ROOT,"AUDIT_UNBLOCKED n=%d statements=%d ms=%d%n",n,sample.statements,sample.ms);
   assertThat(sample.statements).isLessThanOrEqualTo(3);
  }
 }

 @Test void onlyTrulyUnblockedWorkspaceRecipientsReceiveNotification() {
  Board b=setupBoard("notify",0);
  User eligible=users.findById(b.owner.getId()).orElseThrow();
  eligible.setTelegramChatId(101L);
  User outsider=newUser("not-member");outsider.setTelegramChatId(102L);
  User blocked=User.builder().name("blocked-member").fullName("Blocked fixture").password("fixture").role(User.Role.USER).telegramChatId(103L).blocked(true).build();em.persist(blocked);
  em.persist(WorkspaceMember.builder().workspaceId(b.workspace).userId(blocked.getId()).role(WorkspaceRole.MEMBER).build());
  Task completed=Task.builder().publicId("COMPLETE-1").workspaceId(b.workspace).columnId(b.done.getId()).title("Done").lexoRank("1").build();
  Task remaining=Task.builder().publicId("REMAIN-1").workspaceId(b.workspace).columnId(b.todo.getId()).title("Remaining").lexoRank("2").build();
  Task ready=Task.builder().publicId("READY-1").workspaceId(b.workspace).columnId(b.todo.getId()).title("Ready").lexoRank("3").assignees(new HashSet<>(Set.of(eligible, outsider, blocked))).build();
  Task still=Task.builder().publicId("WAIT-1").workspaceId(b.workspace).columnId(b.todo.getId()).title("Still waiting").lexoRank("4").assignees(new HashSet<>(Set.of(eligible))).build();
  for(Task t:List.of(completed,remaining,ready,still)) em.persist(t);
  for(Task t:List.of(ready,still)) em.persist(TaskDependency.builder().taskId(t.getId()).dependsOnTaskId(completed.getId()).build());
  em.persist(TaskDependency.builder().taskId(still.getId()).dependsOnTaskId(remaining.getId()).build());
  em.flush();em.clear();
  TelegramNotificationService noSend=mock(TelegramNotificationService.class);
  new TaskDependencyService(dependencies,tasks,cols,auth(),noSend).notifyUnblockedTasksOnDone(completed,b.owner);
  verify(noSend,times(1)).sendMessage(eq(101L),contains("READY-1"));
  verifyNoMoreInteractions(noSend);
 }
}
