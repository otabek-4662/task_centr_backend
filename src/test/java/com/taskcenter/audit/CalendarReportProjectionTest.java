package com.taskcenter.audit;

import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import com.taskcenter.service.*;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(showSql=false,properties={"logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF","spring.jpa.properties.hibernate.generate_statistics=true"})
@ActiveProfiles("test")
class CalendarReportProjectionTest {
    @Autowired EntityManager em;
    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;
    @Autowired WorkspaceMemberRepository members;
    @Autowired TaskRepository tasks;
    @Autowired ColumnRepository columns;

    Statistics start() {
        em.flush(); em.clear();
        Statistics stats=em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true); stats.clear(); return stats;
    }
    CalendarAndReportService service() {
        return new CalendarAndReportService(users,tasks,workspaces,
            new WorkspaceAuthorizationService(workspaces,members),"https://example.invalid");
    }
    Workspace workspace(User owner,String title) {
        var w=Workspace.builder().title(title).ownerId(owner.getId()).build();em.persist(w);return w;
    }
    BoardColumn column(Workspace w, boolean done, int order) {
        var c=BoardColumn.builder().workspaceId(w.getId()).title("Column "+order).isDone(done).order(order).build();
        em.persist(c);return c;
    }
    Task task(Workspace w, BoardColumn c, String name, LocalDate due, LocalDate recurrence, Boolean archived, User user) {
        var t=Task.builder().publicId(name).title(name+" (title)").description("A;B,C\\D\nE")
            .workspaceId(w.getId()).columnId(c.getId()).lexoRank(name).dueDate(due)
            .nextOccurrenceDate(recurrence).isArchived(archived).build();
        if(user!=null)t.getAssignees().add(user);
        em.persist(t);return t;
    }
    User user(String name, String token) {
        var u=User.builder().name(name).calendarToken(token).password("fixture").role(User.Role.USER).build();
        em.persist(u);return u;
    }
    @Test void boundedPdfPreservesLegacyArchiveAndColumnScope() {
        var owner=user("pdfowner","pdf");
        var w=workspace(owner,"Report");var todo=column(w,false,1);var done=column(w,true,2);
        var other=workspace(owner,"Other");var foreign=column(other,true,1);
        for(int i=0;i<100;i++)task(w,i%2==0?done:todo,"PDF-"+i,LocalDate.of(2027,1,2),null,i%3==0,owner);
        task(w,foreign,"FOREIGN-COL",null,null,false,owner);
        var removed=task(w,done,"DELETED",null,null,false,owner);em.flush();
        em.remove(removed);
        var stats=start();String pdf=new String(service().generateDailyWorkspacePdfReport(w.getId(),owner),StandardCharsets.ISO_8859_1);
        long loads=stats.getEntityLoadCount(), stmts=stats.getPrepareStatementCount();
        System.out.printf("REPORT_PDF entities=%d prepared=%d%n",loads,stmts);
        assertThat(pdf).startsWith("%PDF-1.4").endsWith("%%EOF\n").contains("Jami vazifalar: 101 ta | Bajarildi: 50 ta").doesNotContain("DELETED");
        assertThat(pdf.lines().filter(s->s.startsWith("(- ")).count()).isEqualTo(25);
        assertThat(loads).isLessThanOrEqualTo(3);
        assertThat(stmts).isLessThanOrEqualTo(5);
    }
    @Test void iCalProjectsDatedEventsOnlyPreservingAuthorizationAndEscaping() {
        var owner=user("calowner","calendar");var outsider=user("outsider","out");
        var w=workspace(owner,"Calendar");var c=column(w,false,1);
        var foreign=workspace(outsider,"Foreign");var fc=column(foreign,false,1);
        var due=LocalDate.of(2027,1,2);var next=LocalDate.of(2027,1,3);
        var both=task(w,c,"BOTH",due,next,false,owner);
        var recurrence=task(w,c,"REC",null,next,false,owner);
        task(w,c,"ARCH",due,null,true,owner);
        task(w,c,"UNSPECIFIED",due,null,null,owner);
        task(foreign,fc,"NOACCESS",due,null,false,owner);
        for(int i=0;i<100;i++)task(w,c,"NODATE-"+i,null,null,false,owner);
        var removed=task(w,c,"DELETED",due,null,false,owner);em.flush();em.remove(removed);
        var stats=start();String cal=service().generateIcalFeed("calendar.ics");
        long loads=stats.getEntityLoadCount(),stmts=stats.getPrepareStatementCount();
        System.out.printf("REPORT_ICAL entities=%d prepared=%d%n",loads,stmts);
        assertThat(cal).startsWith("BEGIN:VCALENDAR\r\n").endsWith("END:VCALENDAR\r\n")
            .contains("UID:task-"+both.getId()+"@taskcenter.com\r\n","UID:task-"+recurrence.getId()+"@taskcenter.com\r\n",
                "DTSTART;VALUE=DATE:20270102\r\n","DTSTART;VALUE=DATE:20270103\r\n","DESCRIPTION:A\\;B\\,C\\\\D\\nE\r\n")
            .doesNotContain("ARCH","UNSPECIFIED","NOACCESS","NODATE","DELETED");
        assertThat(cal.lines().filter("BEGIN:VEVENT"::equals).count()).isEqualTo(2);
        assertThat(loads).isEqualTo(1);
        assertThat(stmts).isEqualTo(2);
    }
}
