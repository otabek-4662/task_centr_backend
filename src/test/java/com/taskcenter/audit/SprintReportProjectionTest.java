package com.taskcenter.audit;

import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import com.taskcenter.service.*;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql=false,properties={"spring.jpa.properties.hibernate.generate_statistics=true","logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF"})
@ActiveProfiles("test")
class SprintReportProjectionTest {
 @Autowired EntityManager em;
 @Autowired TaskRepository tasks;
 @Autowired WorkspaceRepository workspaces;
 @Autowired WorkspaceMemberRepository members;
 @Autowired ColumnRepository columns;
 @Autowired SprintRepository sprints;

 @Test void sprintSummaryExcludesArchivedAndWrongWorkspaceAndDoesNotHydrateTasks(){
   User owner=User.builder().name("report-fixture").password("fixture").role(User.Role.USER).build();em.persist(owner);
   Workspace ws=Workspace.builder().title("report").ownerId(owner.getId()).build();em.persist(ws);
   Workspace other=Workspace.builder().title("other").ownerId(owner.getId()).build();em.persist(other);
   BoardColumn todo=BoardColumn.builder().workspaceId(ws.getId()).title("Todo").order(1).isDone(false).build();em.persist(todo);
   BoardColumn done=BoardColumn.builder().workspaceId(ws.getId()).title("Done").order(2).isDone(true).build();em.persist(done);
   Sprint sprint=Sprint.builder().workspaceId(ws.getId()).name("Sprint").build();em.persist(sprint);
   for(int i=0;i<20;i++) em.persist(Task.builder().publicId("REPORT-"+i).title("Task").workspaceId(ws.getId()).columnId(i<5?done.getId():todo.getId()).sprintId(sprint.getId()).lexoRank(String.format("%04d",i)).storyPoints(i<5?2:1).build());
   em.persist(Task.builder().publicId("REPORT-ARCH").title("Archived").workspaceId(ws.getId()).columnId(done.getId()).sprintId(sprint.getId()).lexoRank("1000").storyPoints(100).isArchived(true).build());
   em.persist(Task.builder().publicId("REPORT-OTHER").title("Other").workspaceId(other.getId()).columnId(done.getId()).sprintId(sprint.getId()).lexoRank("1001").storyPoints(100).build());
   em.flush();em.clear();
   var stats=em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();stats.setStatisticsEnabled(true);stats.clear();
   var report=new ReportService(tasks,columns,new WorkspaceAuthorizationService(workspaces,members),sprints).getSprintSummary(ws.getId(),sprint.getId(),owner);
   assertThat(report.getTotalTasks()).isEqualTo(20);
   assertThat(report.getCompletedTasks()).isEqualTo(5);
   assertThat(report.getTotalStoryPoints()).isEqualTo(25);
   assertThat(report.getCompletedStoryPoints()).isEqualTo(10);
   assertThat(report.getCompletionPercentage()).isEqualTo(40.0);
   assertThat(stats.getEntityStatistics(Task.class.getName()).getLoadCount()).isZero();
   System.out.println("SPRINT_REPORT_SCOPED statements="+stats.getPrepareStatementCount()+" taskEntities="+stats.getEntityStatistics(Task.class.getName()).getLoadCount());
 }
}
