package com.taskcenter.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.dto.*;
import com.taskcenter.exception.ConflictException;
import com.taskcenter.model.*;
import com.taskcenter.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"app.seed.enabled=false", "telegram.bot.enabled=false"})
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named="CHOY_RC3_PG_JDBC",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/choy_rc3_test")
class WriteOperationPostgresTest {
    @DynamicPropertySource static void postgres(DynamicPropertyRegistry registry) {
        TelegramAndroidAttemptPostgresTest.postgresProperties(registry);
    }

    @Autowired UserRepository users;
    @Autowired WorkspaceRepository workspaces;
    @Autowired ColumnRepository columns;
    @Autowired TaskService tasks;
    @Autowired CommentService comments;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    User user;
    String ws, col;

    @BeforeEach void setup() {
        String suffix=UUID.randomUUID().toString().substring(0,8);
        user=users.save(User.builder().name("op_"+suffix).email(suffix+"@example.test")
                .role(User.Role.USER).password("fixture").build());
        ws=workspaces.save(Workspace.builder().ownerId(user.getId()).title("Test")
                .keyPrefix("OP"+suffix.substring(0,6).toUpperCase()).build()).getId();
        col=columns.save(BoardColumn.builder().workspaceId(ws).title("Reja").order(0).isDefault(true).build()).getId();
    }

    TaskCreateRequest task(UUID id) {
        return json.convertValue(Map.of("title","Reja","columnId",col,"operationId",id.toString()),TaskCreateRequest.class);
    }

    String parallel(Callable<String> action) throws Exception {
        var pool=Executors.newFixedThreadPool(20);
        try {
            var start=new CyclicBarrier(20);
            var results=new ArrayList<Future<String>>();
            for(int i=0;i<20;i++) results.add(pool.submit(()->{
                start.await(5,TimeUnit.SECONDS);
                return action.call();
            }));
            Set<String> ids=new HashSet<>();
            for(var result:results) ids.add(result.get(15,TimeUnit.SECONDS));
            assertThat(ids).hasSize(1);
            return ids.iterator().next();
        } finally { pool.shutdownNow(); }
    }

    @Test void parallelCreateAndLostResponsesReturnOneTaskAndActivity() throws Exception {
        UUID id=UUID.randomUUID();
        String created=parallel(()->tasks.createTask(ws,task(id),user).getId());
        assertThat(db.queryForObject("select count(*) from tasks where workspace_id=?",Integer.class,ws)).isOne();
        assertThat(db.queryForObject("select count(*) from task_activities where task_id=?",Integer.class,created)).isOne();
        TaskCreateRequest changed=task(id);
        changed.setTitle("Boshqa");
        assertThatThrownBy(()->tasks.createTask(ws,changed,user)).isInstanceOf(ConflictException.class);
        assertThat(tasks.createTask(ws,task(UUID.randomUUID()),user).getId()).isNotEqualTo(created);
    }

    @Test void invalidCreateRollsBackReservationAndLegacyBodiesRemainIndependent() {
        UUID id=UUID.randomUUID();
        TaskCreateRequest bad=task(id);
        bad.setColumnId("missing");
        assertThatThrownBy(()->tasks.createTask(ws,bad,user)).isInstanceOf(RuntimeException.class);
        assertThat(tasks.createTask(ws,task(id),user).getId()).isNotBlank();
        TaskCreateRequest old=new TaskCreateRequest();
        old.setTitle("Reja");
        old.setColumnId(col);
        assertThat(tasks.createTask(ws,old,user).getId()).isNotEqualTo(tasks.createTask(ws,old,user).getId());
    }

    @Test void independentConcurrentOperationsMayShareATitle() throws Exception {
        var pool=Executors.newFixedThreadPool(2);
        try {
            Callable<String> create=()->tasks.createTask(ws,task(UUID.randomUUID()),user).getId();
            var first=pool.submit(create);
            var second=pool.submit(create);
            assertThat(first.get(10,TimeUnit.SECONDS)).isNotEqualTo(second.get(10,TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
    }

    @Test void mixedLegacyAndAndroidCreatesShareThePublicSequence() throws Exception {
        var pool=Executors.newFixedThreadPool(8);
        try {
            var start=new CyclicBarrier(8);
            var results=new ArrayList<Future<String>>();
            for(int i=0;i<8;i++) {
                var req=task(UUID.randomUUID());
                if(i%2==0) req.setOperationId(null);
                results.add(pool.submit(()->{
                    start.await(5,TimeUnit.SECONDS);
                    return tasks.createTask(ws,req,user).getPublicId();
                }));
            }
            var ids=new HashSet<String>();
            for(var result:results) ids.add(result.get(15,TimeUnit.SECONDS));
            assertThat(ids).hasSize(8);
        } finally { pool.shutdownNow(); }
    }

    @Test void parallelCommentReplayCannotChangeTextOrTarget() throws Exception {
        String task=tasks.createTask(ws,task(UUID.randomUUID()),user).getId();
        UUID id=UUID.randomUUID();
        var req=json.convertValue(Map.of("content","Bir izoh","operationId",id.toString()),CommentCreateRequest.class);
        parallel(()->comments.addComment(task,req,user).getId());
        assertThat(db.queryForObject("select count(*) from comments where task_id=?",Integer.class,task)).isOne();
        String second=tasks.createTask(ws,task(UUID.randomUUID()),user).getId();
        assertThatThrownBy(()->comments.addComment(second,req,user)).isInstanceOf(ConflictException.class);
        req.setContent("Yangi");
        assertThatThrownBy(()->comments.addComment(task,req,user)).isInstanceOf(ConflictException.class);
        var old=CommentCreateRequest.builder().content("Eski").build();
        assertThat(comments.addComment(task,old,user).getId()).isNotEqualTo(comments.addComment(task,old,user).getId());
    }
}
