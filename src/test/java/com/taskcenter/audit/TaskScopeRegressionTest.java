package com.taskcenter.audit;

import com.taskcenter.dto.*;
import com.taskcenter.exception.ForbiddenException;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import com.taskcenter.service.*;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import java.time.Clock;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.taskcenter.exception.BadRequestException;

@DataJpaTest(showSql=false,properties={"logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF","spring.jpa.properties.hibernate.generate_statistics=true"})
@ActiveProfiles("test")
@Import(TaskScopeRegressionTest.Config.class)
class TaskScopeRegressionTest {
 @TestConfiguration @EnableCaching
 static class Config {
  @Bean CacheManager cacheManager(){return new ConcurrentMapCacheManager("labels");}
  @Bean WorkspaceAuthorizationService workspaceAuthorizationService(WorkspaceRepository w,WorkspaceMemberRepository m){return new WorkspaceAuthorizationService(w,m);}
  @Bean LabelService labelService(LabelRepository l,WorkspaceAuthorizationService a,CacheManager cache){return new LabelService(l,a,cache);}
 }
 @Autowired EntityManager em;
 @Autowired TaskRepository tasks;
 @Autowired ColumnRepository cols;
 @Autowired WorkspaceRepository workspaces;
 @Autowired UserRepository users;
 @Autowired WorkspaceMemberRepository members;
 @Autowired SprintRepository sprints;
 @Autowired LabelRepository labels;
 @Autowired DirectionRepository directions;
 @Autowired WorkspaceAuthorizationService auth;
 @Autowired LabelService labelService;
 @Autowired CacheManager cacheManager;
 User user(String name){User u=User.builder().name(name).fullName(name).password("fixture").role(User.Role.USER).build();em.persist(u);return u;}
 Workspace workspace(User owner,String name){Workspace w=Workspace.builder().ownerId(owner.getId()).title(name).build();em.persist(w);return w;}
 BoardColumn col(String ws,int i){BoardColumn c=BoardColumn.builder().workspaceId(ws).title("Synthetic column "+i).order(i+1).isDone(false).build();em.persist(c);return c;}
 @Test void columnReorderGrowth(){
  for(int n:new int[]{2,10,30}){
   User owner=user("reorder-owner-"+n);Workspace w=workspace(owner,"reorder-"+n);
   List<String> ids=new ArrayList<>();
   for(int i=0;i<n;i++){
    BoardColumn c=col(w.getId(),i);ids.add(c.getId());
    Task t=Task.builder().publicId("COL-"+n+"-"+i).workspaceId(w.getId()).columnId(c.getId()).title("Synthetic").lexoRank("1").build();em.persist(t);
   }
   em.flush();em.clear();
   Collections.reverse(ids);
   var stats=em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();stats.clear();
   WebSocketNotifier noExternal=new WebSocketNotifier(null){@Override public void notifyWorkspace(String ws,WebSocketEvent<?> e){}};
   ColumnService service=new ColumnService(cols,tasks,auth,noExternal);
   List<ColumnDto> changed=service.reorderColumnsByIds(w.getId(),ids,owner);
   em.flush();
   assertThat(changed).hasSize(n);
   assertThat(changed.stream().map(ColumnDto::getId).toList()).isEqualTo(ids);
   System.out.printf(Locale.ROOT,"AUDIT_COLUMN_REORDER columns=%d prepared_statements=%d entity_updates=%d collection_fetches=%d%n",n,stats.getPrepareStatementCount(),stats.getEntityUpdateCount(),stats.getCollectionFetchCount());
   assertThat(changed).allSatisfy(c -> assertThat(c.getTasks()).hasSize(1));
   assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(15);
  }
 }
 @Test void cachedLabelsMustNotBypassWorkspaceScope(){
  User owner=user("label-owner");User outsider=user("label-outsider");Workspace ws=workspace(owner,"private labels");
  em.persist(Label.builder().workspaceId(ws.getId()).name("fixture only").color("#123456").build());em.flush();em.clear();
  cacheManager.getCache("labels").clear();
  assertThatThrownBy(()->labelService.getLabels(ws.getId(),outsider)).isInstanceOf(ForbiddenException.class);
  assertThat(labelService.getLabels(ws.getId(),owner)).hasSize(1);
  assertThat(cacheManager.getCache("labels").get(ws.getId())).isNotNull();
  assertThatThrownBy(()->labelService.getLabels(ws.getId(),outsider)).isInstanceOf(ForbiddenException.class);
  System.out.println("FIX_LABEL_CACHE_SCOPE cold_denied=true warm_denied=true");
 }
 @Test void removedMemberIsExcludedFromMyTasksAndCount(){
  User owner=user("task-owner");User removed=user("removed-user");Workspace w=workspace(owner,"private task");
  BoardColumn c=col(w.getId(),0);
  var m=WorkspaceMember.builder().workspaceId(w.getId()).userId(removed.getId()).role(WorkspaceRole.MEMBER).build();em.persist(m);
  Task t=Task.builder().publicId("REMOVED-1").workspaceId(w.getId()).columnId(c.getId()).title("Synthetic private task").lexoRank("1").assignees(new HashSet<>(Set.of(removed))).build();em.persist(t);
  em.flush();em.remove(m);em.flush();em.clear();
  assertThatThrownBy(()->auth.checkAccess(w.getId(),removed)).isInstanceOf(ForbiddenException.class);
  TaskService service=new TaskService(tasks,cols,sprints,auth,null,null,null,null,null,users,labels,directions,Clock.systemUTC());
  var result=service.getMyTasks(removed,new TaskFilterRequest(),PageRequest.of(0,1));
  assertThat(result.getContent()).isEmpty();
  assertThat(result.getTotalElements()).isZero();
  assertThat(tasks.countAssignedTasksByUserId(removed.getId())).isZero();
  Workspace allowed=workspace(removed,"owned task");
  BoardColumn allowedColumn=col(allowed.getId(),0);
  em.persist(Task.builder().publicId("ALLOWED-1").workspaceId(allowed.getId()).columnId(allowedColumn.getId())
      .title("Allowed").lexoRank("1").assignees(new HashSet<>(Set.of(removed))).build());
  em.persist(Task.builder().publicId("ARCHIVED-1").workspaceId(allowed.getId()).columnId(allowedColumn.getId())
      .title("Archived").lexoRank("2").isArchived(true).assignees(new HashSet<>(Set.of(removed))).build());
  em.flush(); em.clear();
  var page=service.getMyTasks(removed,new TaskFilterRequest(),PageRequest.of(0,1));
  assertThat(page.getContent()).hasSize(1);
  assertThat(page.getContent().get(0).getTitle()).isEqualTo("Allowed");
  assertThat(page.getTotalElements()).isEqualTo(1);
  assertThat(tasks.countAssignedTasksByUserId(removed.getId())).isEqualTo(1);

  System.out.println("FIX_REMOVED_MEMBER_SCOPE workspace_denied=true task_list_empty=true");
 }

 TaskService taskService() {
  return new TaskService(tasks,cols,sprints,auth,mock(TaskActivityService.class),mock(WebSocketNotifier.class),
   mock(NotificationService.class),null,mock(TelegramNotificationService.class),users,labels,directions,Clock.systemUTC());
 }
 @Test void canonicalCreateRejectsForeignAssigneeAndRelations() {
  User owner=user("assignment-owner");User outsider=user("assignment-outsider");
  Workspace w=workspace(owner,"assignment");Workspace other=workspace(outsider,"other");
  BoardColumn c=col(w.getId(),0);
  Label foreignLabel=Label.builder().workspaceId(other.getId()).name("Foreign label").color("#123456").build();
  Direction foreignDir=Direction.builder().workspaceId(other.getId()).name("Foreign direction").build();
  em.persist(foreignLabel);em.persist(foreignDir);em.flush();em.clear();
  TaskService svc=taskService();
  TaskCreateRequest req=new TaskCreateRequest();req.setTitle("invalid assignment");req.setColumnId(c.getId());
  req.setAssigneeIds(Set.of(outsider.getId()));
  assertThatThrownBy(()->svc.createTask(w.getId(),req,owner)).isInstanceOf(BadRequestException.class);
  req.setAssigneeIds(Set.of());req.setDirectionIds(Set.of(foreignDir.getId()));
  assertThatThrownBy(()->svc.createTask(w.getId(),req,owner)).isInstanceOf(BadRequestException.class);
  req.setDirectionIds(Set.of());req.setLabelIds(Set.of(foreignLabel.getId()));
  assertThatThrownBy(()->svc.createTask(w.getId(),req,owner)).isInstanceOf(BadRequestException.class);
 }
 @Test void legacyNameResolutionRemainsScopedAndOwnerCanBeAssigned() {
  User owner=user("legacy-owner");User member=user("legacy-member");
  Workspace w=workspace(owner,"legacy");Workspace other=workspace(member,"other");
  BoardColumn c=col(w.getId(),0);
  em.persist(WorkspaceMember.builder().workspaceId(w.getId()).userId(member.getId()).role(WorkspaceRole.MEMBER).build());
  Direction local=Direction.builder().workspaceId(w.getId()).name("Backend").build();
  Direction foreign=Direction.builder().workspaceId(other.getId()).name("Backend").build();
  em.persist(local);em.persist(foreign);em.flush();em.clear();
  TaskCreateRequest req=new TaskCreateRequest();req.setTitle("legacy valid");req.setColumnId(c.getId());
  req.setUsers(Set.of("@legacy-member","legacy-owner"));req.setDirection(Set.of("backend","Ops"));
  TaskDto dto=taskService().createTask(w.getId(),req,owner);
  assertThat(dto.getAssignees().stream().map(UserDto::getId)).containsExactlyInAnyOrder(owner.getId(),member.getId());
  assertThat(dto.getDirections().stream().map(DirectionDto::getName)).containsExactlyInAnyOrder("Backend","Ops");
  assertThat(dto.getDirections().stream().map(DirectionDto::getId)).contains(local.getId()).doesNotContain(foreign.getId());
 }
 @Test void canonicalUpdateRejectsForeignLabelDirectionAndAssignee() {
  User owner=user("update-owner");User outsider=user("update-outsider");
  Workspace w=workspace(owner,"valid update");Workspace other=workspace(outsider,"other");
  BoardColumn c=col(w.getId(),0);
  Label foreignLabel=Label.builder().workspaceId(other.getId()).name("Foreign label").color("#123456").build();
  Direction foreignDir=Direction.builder().workspaceId(other.getId()).name("Foreign direction").build();
  em.persist(foreignLabel);em.persist(foreignDir);
  Task t=Task.builder().workspaceId(w.getId()).columnId(c.getId()).title("Task").publicId("UPDATE-1").lexoRank("1").assignees(new HashSet<>(Set.of(owner))).build();
  em.persist(t);em.flush();em.clear();
  TaskService svc=taskService();
  TaskUpdateRequest req=new TaskUpdateRequest();req.setLabelIds(Set.of(foreignLabel.getId()));
  assertThatThrownBy(()->svc.updateTask(w.getId(),t.getId(),req,owner)).isInstanceOf(BadRequestException.class);
  req.setLabelIds(null);req.setDirectionIds(Set.of(foreignDir.getId()));
  assertThatThrownBy(()->svc.updateTask(w.getId(),t.getId(),req,owner)).isInstanceOf(BadRequestException.class);
  req.setDirectionIds(null);req.setAssigneeIds(Set.of(outsider.getId()));
  assertThatThrownBy(()->svc.updateTask(w.getId(),t.getId(),req,owner)).isInstanceOf(BadRequestException.class);
  assertThatThrownBy(()->svc.toggleAssignee(w.getId(),t.getId(),outsider.getId(),owner)).isInstanceOf(BadRequestException.class);
 }
 @Test void columnDeleteRejectsActiveTasks() { assertNonEmptyColumnSurvives(false); }
 @Test void columnDeleteRejectsArchivedTasks() { assertNonEmptyColumnSurvives(true); }
 void assertNonEmptyColumnSurvives(boolean archived) {
  User owner=user("column-delete-owner-"+archived); Workspace w=workspace(owner,"column-delete-"+archived);
  BoardColumn c=col(w.getId(),0);
  Task t=Task.builder().publicId("COLUMN-DELETE-"+archived).workspaceId(w.getId()).columnId(c.getId())
      .title("Must survive").lexoRank("1").isArchived(archived).build();em.persist(t);em.flush();em.clear();
  WebSocketNotifier noExternal=mock(WebSocketNotifier.class);
  ColumnService service=new ColumnService(cols,tasks,auth,noExternal);
  assertThatThrownBy(()->service.deleteColumn(w.getId(),c.getId(),owner)).isInstanceOf(BadRequestException.class);
  em.flush();em.clear();
  assertThat(cols.findById(c.getId())).isPresent(); assertThat(tasks.findById(t.getId())).isPresent();
  verifyNoInteractions(noExternal);
 }
 @Test void emptyColumnDeleteStillSoftDeletesAndNotifies() {
  User owner=user("empty-delete-owner"); Workspace w=workspace(owner,"empty-delete"); BoardColumn c=col(w.getId(),0);
  em.flush();em.clear();
  WebSocketNotifier noExternal=mock(WebSocketNotifier.class);
  new ColumnService(cols,tasks,auth,noExternal).deleteColumn(w.getId(),c.getId(),owner);
  em.flush();em.clear();
  assertThat(cols.findById(c.getId())).isEmpty();
  assertThat(((Number)em.createNativeQuery("SELECT COUNT(*) FROM board_columns WHERE id=:id AND deleted_at IS NOT NULL")
      .setParameter("id",c.getId()).getSingleResult()).intValue()).isEqualTo(1);
  verify(noExternal).notifyWorkspace(eq(w.getId()),any());
 }
}
