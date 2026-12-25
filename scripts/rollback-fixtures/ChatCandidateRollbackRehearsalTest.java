package com.taskcenter.integration;

import com.taskcenter.BackendApplication;
import com.taskcenter.dto.*;
import com.taskcenter.model.User;
import com.taskcenter.repository.UserRepository;
import com.taskcenter.service.ChatService;
import com.taskcenter.util.AppTime;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.nio.file.Path;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

/** Only disposable loopback PG; old production revision code with actual forward migrations. */
class ChatCandidateRollbackRehearsalTest {
    private static final String URL="jdbc:postgresql://127.0.0.1:55433/postgres";
    private ConfigurableApplicationContext boot() {
        return new SpringApplicationBuilder(BackendApplication.class).profiles("test")
            .run("--server.port=0","--spring.datasource.url="+URL,"--spring.datasource.username=agent",
                "--spring.datasource.password=","--spring.datasource.driver-class-name=org.postgresql.Driver",
                "--spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
                "--spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
                "--spring.jpa.hibernate.ddl-auto=validate","--spring.autoconfigure.exclude=",
                "--spring.flyway.enabled=true","--app.seed.enabled=false","--telegram.bot.enabled=false");
    }
    @Test void oldBuildRestartsAgainstUpgradedDatabaseAndRetainsLegacyHistory() throws Exception {
        String migrations=System.getProperty("chat.candidate.migrations");
        assertThat(migrations).isNotNull();
        // Refuse to boot/migrate an existing database, even at the fixture port.
        try (var conn=java.sql.DriverManager.getConnection(URL,"agent","");
             var stmt=conn.prepareStatement("SELECT count(*) FROM information_schema.tables WHERE table_schema NOT IN ('pg_catalog','information_schema')");
             var rows=stmt.executeQuery()) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getInt(1)).as("fresh disposable database is required").isZero();
        }
        String a,b,publicId,dmId;
        try(var old=boot()) {
            var flyway=old.getBean(Flyway.class);
            assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("73");
            var users=old.getBean(UserRepository.class);
            a=users.saveAndFlush(User.builder().name("rollback-a").password("synthetic").build()).getId();
            b=users.saveAndFlush(User.builder().name("rollback-b").password("synthetic").build()).getId();
            var chat=old.getBean(ChatService.class);
            publicId=chat.sendPublicMessage(a,new SendPublicMessageRequest("legacy public fixture",null,null)).getId();
            dmId=chat.sendDirectMessage(a,new SendDirectMessageRequest(b,"legacy DM fixture",null,null)).getId();
        }
        var upgraded=Flyway.configure().dataSource(URL,"agent","").locations("filesystem:"+Path.of(migrations).toAbsolutePath()).load();
        upgraded.migrate();
        upgraded.validate();
        assertThat(Integer.parseInt(upgraded.info().current().getVersion().getVersion())).isGreaterThanOrEqualTo(78);
        System.out.println("ROLLBACK_REHEARSAL schema upgraded to V"+upgraded.info().current().getVersion());
        try(var old=boot()) {
            var chat=old.getBean(ChatService.class);
            var db=old.getBean(JdbcTemplate.class);
            // Synthetic future-version rows exercise legacy filters without connecting to a real database.
            String room=UUID.randomUUID().toString(),newId=UUID.randomUUID().toString();
            db.update("INSERT INTO chat_groups(id,owner_id,title,description,public_group,approval_required,full_history,member_write,member_files,member_reactions,member_invite,member_pin,created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                room,a,"Future group","",false,false,true,true,true,true,false,false,AppTime.nowUtc());
            db.update("INSERT INTO chat_messages(id,sender_id,content,type,room_id,created_at) VALUES (?,?,?,?,?,?)",
                newId,a,"new private group fixture","GROUP",room,AppTime.nowUtc());
            assertThat(chat.getPublicMessages(PageRequest.of(0,20))).extracting(ChatMessageDto::getId).contains(publicId).doesNotContain(newId);
            assertThat(chat.getDirectMessages(b,a,PageRequest.of(0,20))).extracting(ChatMessageDto::getId).contains(dmId).doesNotContain(newId);
            String after=chat.sendDirectMessage(b,new SendDirectMessageRequest(a,"legacy DM after rollback",null,null)).getId();
            assertThat(chat.getDirectMessages(a,b,PageRequest.of(0,20))).extracting(ChatMessageDto::getId).contains(dmId,after);
            // A code rollback cannot restore new behavioral protections. Confirm the old build does not honor new block records.
            db.update("INSERT INTO chat_blocks(id,blocker_id,blocked_id,created_at) VALUES (?,?,?,?)",UUID.randomUUID().toString(),a,b,AppTime.nowUtc());
            var legacyAfterBlock=chat.sendDirectMessage(b,new SendDirectMessageRequest(a,"old build ignores new block",null,null));
            assertThat(legacyAfterBlock.getId()).isNotBlank();
            System.out.println("ROLLBACK_REHEARSAL old boot/read/write verified; old build ignores new block policy (forward fix required after feature use)");
        }
    }
}
