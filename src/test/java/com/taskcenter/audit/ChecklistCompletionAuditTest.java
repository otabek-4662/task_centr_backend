package com.taskcenter.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.ChecklistItemUpdateRequest;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import com.taskcenter.service.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import java.time.Clock;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DataJpaTest(showSql=false)
@ActiveProfiles("test")
@Import(ChecklistCompletionAuditTest.Dependencies.class)
class ChecklistCompletionAuditTest {
 @TestConfiguration
 static class Dependencies {
  @Bean WorkspaceAuthorizationService auth(WorkspaceRepository w,WorkspaceMemberRepository m){return new WorkspaceAuthorizationService(w,m);}
  @Bean WebSocketNotifier socket(){return mock(WebSocketNotifier.class);}
  @Bean TaskActivityService activity(){return mock(TaskActivityService.class);}
  @Bean NotificationService notifications(){return mock(NotificationService.class);}
  @Bean TelegramNotificationService telegram(){return mock(TelegramNotificationService.class);}
  @Bean TaskDependencyService dependencies(TaskDependencyRepository d,TaskRepository t,ColumnRepository c,WorkspaceAuthorizationService a,TelegramNotificationService n){return new TaskDependencyService(d,t,c,a,n);}
  @Bean WriteOperations writeOperations(JdbcTemplate jdbc, EntityManager em){return new WriteOperations(jdbc,new ObjectMapper().findAndRegisterModules(),em);}
  @Bean TaskService taskService(TaskRepository t,ColumnRepository c,SprintRepository s,WorkspaceAuthorizationService a,TaskActivityService ac,WebSocketNotifier w,NotificationService n,TelegramReminderLogRepository r,TelegramNotificationService tg,UserRepository u,LabelRepository l,DirectionRepository d){return new TaskService(t,c,s,a,ac,w,n,r,tg,u,l,d,Clock.systemUTC());}
  @Bean TaskChecklistService checklist(TaskChecklistItemRepository i,TaskRepository t,WorkspaceAuthorizationService a,WebSocketNotifier w,ColumnRepository c,TaskService service,TaskDependencyService deps){return new TaskChecklistService(i,t,a,w,c,service,deps);}
 }
 @Autowired EntityManager em;
 @Autowired TaskChecklistService checklist;
 @Autowired TaskRepository taskRepository;
 @Autowired TaskChecklistItemRepository checklistRepo;

 @Test void lastChecklistCanBeCompletedWithoutMovingBlockedTask(){
   User owner=User.builder().name("check-fixture").password("fixture").role(User.Role.USER).build();em.persist(owner);
   Workspace ws=Workspace.builder().title("check").ownerId(owner.getId()).build();em.persist(ws);
   BoardColumn todo=BoardColumn.builder().workspaceId(ws.getId()).title("Todo").order(1).isDone(false).build();em.persist(todo);
   BoardColumn done=BoardColumn.builder().workspaceId(ws.getId()).title("Done").order(2).isDone(true).build();em.persist(done);
   Task blocker=Task.builder().publicId("CHECK-A").title("Blocker").workspaceId(ws.getId()).columnId(todo.getId()).lexoRank("1000000000").build();em.persist(blocker);
   Task task=Task.builder().publicId("CHECK-B").title("Task").workspaceId(ws.getId()).columnId(todo.getId()).lexoRank("2000000000").build();em.persist(task);
   em.persist(TaskDependency.builder().taskId(task.getId()).dependsOnTaskId(blocker.getId()).build());
   TaskChecklistItem item=TaskChecklistItem.builder().title("Last check").taskId(task.getId()).isCompleted(false).build();em.persist(item);
   em.flush();em.clear();
   ChecklistItemUpdateRequest req=new ChecklistItemUpdateRequest();req.setIsCompleted(true);
   checklist.updateItem(ws.getId(),task.getId(),item.getId(),req,owner);
   em.flush();em.clear();
   assertThat(checklistRepo.findById(item.getId()).orElseThrow().getIsCompleted()).isTrue();
   assertThat(taskRepository.findById(task.getId()).orElseThrow().getColumnId()).isEqualTo(todo.getId());
   Task unblocked=taskRepository.findById(blocker.getId()).orElseThrow();unblocked.setColumnId(done.getId());
   em.flush();em.clear();
   checklist.updateItem(ws.getId(),task.getId(),item.getId(),req,owner);
   em.flush();em.clear();
   assertThat(taskRepository.findById(task.getId()).orElseThrow().getColumnId()).isEqualTo(done.getId());
 }
}
