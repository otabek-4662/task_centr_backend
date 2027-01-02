package com.taskcenter.audit;

import com.taskcenter.service.ColumnBoardReader;
import com.taskcenter.repository.TaskChecklistItemRepository;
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

// Isolated H2 JPA slice; no real data, no external calls or production mutations.
@DataJpaTest(showSql=false,properties={"logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF","spring.jpa.properties.hibernate.generate_statistics=true"})
@ActiveProfiles("test")
class TaskBoardBudgetRegressionTest {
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
 @Autowired TaskChecklistItemRepository checklists;
 ColumnBoardReader columnReader(){return new ColumnBoardReader(cols,tasks,checklists,auth(),em);}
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
 @Test void boardAndColumnsBatchGrowth() throws Exception {
  for(int n:new int[]{1,20,100,101,200,500}){
   Board b=setupBoard("N"+n,n);
   Sample<List<ColumnDto>> column=count(()->{
    var snapshot=columnReader().read(b.workspace,b.owner);
    em.clear();
    return snapshot.toColumns();
   });
   var columnTasks=column.value.stream().flatMap(c->c.getTasks().stream()).toList();
   assertThat(columnTasks).hasSize(n).allSatisfy(task->{
    assertThat(task.getTotalChecklistItems()).isEqualTo(1);
    assertThat(task.getLabels()).hasSize(1);
    assertThat(task.getDirections()).hasSize(1);
    assertThat(task.getAssignees()).hasSize(1);
    assertThat(task.getWatchers()).hasSize(1);
   });
   assertThat(columnTasks.stream().mapToInt(TaskDto::getCompletedChecklistItems).sum()).isEqualTo((n+1)/2);
   Sample<List<ColumnWithCardsDto>> board=count(()->taskService().getBoard(b.workspace,null,b.owner));
   assertThat(board.value.stream().mapToInt(c->c.getTasks().size()).sum()).isEqualTo(n);
   Sample<List<BoardInitColumnDto>> init=count(()->taskService().getBoardInit(b.workspace,null,b.owner));
   assertThat(init.value.stream().mapToInt(c->c.getCards().size()).sum()).isEqualTo(n);
   Sample<List<ColumnWithCardsDto>> limited=count(()->taskService().getBoard(b.workspace,null,1,b.owner));
   int expected=n-(n+2)/3+1;
   assertThat(limited.value.stream().mapToInt(c->c.getTasks().size()).sum()).isEqualTo(expected);
   System.out.printf(Locale.ROOT,"AUDIT_COLUMNS n=%d statements=%d ms=%d json=%d gzip=%d%n",n,column.statements,column.ms,bytes(column.value),gzip(column.value));
   System.out.printf(Locale.ROOT,"AUDIT_BOARD n=%d statements=%d ms=%d json=%d gzip=%d%n",n,board.statements,board.ms,bytes(board.value),gzip(board.value));
   System.out.printf(Locale.ROOT,"AUDIT_INIT n=%d statements=%d ms=%d json=%d gzip=%d%n",n,init.statements,init.ms,bytes(init.value),gzip(init.value));
   System.out.printf(Locale.ROOT,"AUDIT_DONE_LIMIT n=%d returned=%d statements=%d ms=%d%n",n,expected,limited.statements,limited.ms);
   assertThat(column.statements).isLessThanOrEqualTo(8); // Workspace-scoped fetch keeps the budget flat for up to 500 cards.
  }
 }
 @Test void pagedTasksAndDoneLimitLoadBudget() {
  Board b=setupBoard("PAGES",200);
  for(int n:new int[]{1,20,50,100}){
   var p=PageRequest.of(0,n,Sort.by("id"));
   var ws=count(()->taskService().getTasksByWorkspace(b.workspace,b.owner,new TaskFilterRequest(),p));
   assertThat(ws.value.getContent()).hasSize(n);
   var my=count(()->taskService().getMyTasks(b.owner,new TaskFilterRequest(),p));
   assertThat(my.value.getContent()).hasSize(n);
   System.out.printf(Locale.ROOT,"AUDIT_TASK_PAGE n=%d statements=%d my_statements=%d%n",n,ws.statements,my.statements);
  }
  var all=count(()->taskService().getBoard(b.workspace,null,b.owner));
  long allLoaded=stats().getEntityStatistics(Task.class.getName()).getLoadCount();
  var limited=count(()->taskService().getBoard(b.workspace,null,1,b.owner));
  long limitedLoaded=stats().getEntityStatistics(Task.class.getName()).getLoadCount();
  int allReturned=all.value.stream().mapToInt(c->c.getTasks().size()).sum();
  int limitedReturned=limited.value.stream().mapToInt(c->c.getTasks().size()).sum();
  assertThat(allLoaded).isEqualTo(200);
  assertThat(limitedLoaded).isEqualTo(limitedReturned);
  System.out.printf(Locale.ROOT,"AUDIT_DONE_LIMIT_LOAD all_returned=%d all_loaded=%d limited_returned=%d limited_loaded=%d%n",allReturned,allLoaded,limitedReturned,limitedLoaded);
 }
}
