package com.taskcenter.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.taskcenter.model.EmailJob;
import com.taskcenter.model.EmailJobStatus;
import com.taskcenter.repository.EmailJobRepository;
import com.taskcenter.util.AppTime;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestTemplate;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.thymeleaf.TemplateEngine;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static com.taskcenter.service.GmailChallengeService.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@Testcontainers
@EnabledIf("dockerAvailable")
class GmailChallengePostgresTest {
    @Container static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:15-alpine");
    static JdbcTemplate db;
    static TransactionTemplate tx;
    static boolean dockerAvailable() { return DockerClientFactory.instance().isDockerAvailable(); }

    @BeforeAll static void migrate() {
        var source = new DriverManagerDataSource(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
        Flyway.configure().dataSource(source).load().migrate();
        db = new JdbcTemplate(source);
        tx = new TransactionTemplate(new DataSourceTransactionManager(source));
    }

    final GmailChallengeCrypto crypto = new GmailChallengeCrypto(Base64.getEncoder().encodeToString(new byte[32]));
    final EmailJobRepository jobs = mock(EmailJobRepository.class);
    final List<EmailJob> queued = Collections.synchronizedList(new ArrayList<>());
    final GmailChallengeService service = new GmailChallengeService(db, jobs, crypto, mock(TelegramNotificationService.class));
    final GmailChallengeDelivery delivery = new GmailChallengeDelivery(db, crypto, "https://example.invalid");
    final Instant start = Instant.parse("2026-01-01T00:00:00Z");

    @BeforeEach void setup() {
        at(0);
        when(jobs.save(any(EmailJob.class))).thenAnswer(inv -> {
            EmailJob job = inv.getArgument(0);
            queued.add(job);
            return job;
        });
    }
    @AfterEach void resetClock() { AppTime.resetClock(); }
    void at(int minutes) { AppTime.setClock(Clock.fixed(start.plusSeconds(minutes*60L), ZoneOffset.UTC)); }
    Result issue(UUID flow, String email, Method method) {
        return tx.execute(s -> service.issue(flow,email,Purpose.REGISTER,null,method));
    }
    Result verify(UUID flow, String proof) {
        return tx.execute(s -> service.verify(flow,Purpose.REGISTER,null,proof));
    }
    String proof(EmailJob job) {
        String[] parts = job.getTemplateData().split(":",2);
        return crypto.decrypt(UUID.fromString(parts[0]),parts[1]);
    }

    @Test void successfulProofResetsPriorFailuresForTheNextFlow() {
        UUID flow = UUID.randomUUID();
        String email = "reset.attempts@gmail.com";
        assertThat(issue(flow, email, Method.CODE).status()).isEqualTo(Status.QUEUED);
        assertThat(verify(flow, "wrong").status()).isEqualTo(Status.INVALID);
        assertThat(verify(flow, "wrong").status()).isEqualTo(Status.INVALID);
        assertThat(verify(flow, proof(queued.get(0))).status()).isEqualTo(Status.VERIFIED);
        at(4);
        UUID next = UUID.randomUUID();
        assertThat(issue(next, email, Method.CODE).status()).isEqualTo(Status.QUEUED);
        assertThat(verify(next, "wrong").status()).isEqualTo(Status.INVALID);
        assertThat(verify(next, proof(queued.get(1))).status()).isEqualTo(Status.VERIFIED);
    }

    @Test void codeExpiresExactlyAtTenMinutesAndOnlyWorksOnce() {
        UUID flow = UUID.randomUUID();
        assertThat(issue(flow,"code.test@gmail.com",Method.CODE).status()).isEqualTo(Status.QUEUED);
        EmailJob job = queued.get(0);
        String code = proof(job);
        assertThat(code).matches("[0-9]{6}");
        assertThat(job.getTemplateData()).doesNotContain(":"+code);
        assertThat(delivery.prepare(job).html()).contains(code);
        at(9);
        assertThat(verify(flow,code).status()).isEqualTo(Status.VERIFIED);
        assertThat(verify(flow,code).status()).isEqualTo(Status.USED);
        assertThat(delivery.prepare(job)).isNull();
        UUID expiry = UUID.randomUUID();
        assertThat(issue(expiry,"expire.test@gmail.com",Method.CODE).status()).isEqualTo(Status.QUEUED);
        at(19);
        assertThat(verify(expiry,proof(queued.get(1))).status()).isEqualTo(Status.EXPIRED);
        assertThat(delivery.prepare(queued.get(1))).isNull();
    }

    @Test void resetLinkRoutesToTheCorrectFlowWithoutPuttingProofInTheQuery() {
        UUID flow = UUID.randomUUID();
        tx.execute(s -> service.issue(flow, "route@gmail.com", Purpose.RESET_PASSWORD, null, Method.LINK));
        EmailJob link = queued.get(0);
        assertThat(delivery.prepare(link).html()).contains("/auth/verify#flow=" + flow
                + "&amp;proof=" + proof(link) + "&amp;purpose=RESET_PASSWORD");
    }

    @Test void aliasesShareCooldownAndRollingHourAndResendRevokesOldProof() {
        UUID flow = UUID.randomUUID();
        assertThat(issue(flow,"Alias.Test+first@gmail.com",Method.CODE).status()).isEqualTo(Status.QUEUED);
        EmailJob old = queued.get(0);
        at(2);
        assertThat(issue(flow,"aliastest@gmail.com",Method.LINK).status()).isEqualTo(Status.COOLDOWN);
        at(3);
        assertThat(issue(flow,"aliastest+second@gmail.com",Method.LINK).status()).isEqualTo(Status.QUEUED);
        EmailJob link = queued.get(1);
        assertThat(delivery.prepare(old)).isNull();
        assertThat(delivery.prepare(link).html()).contains("#flow="+flow).contains(proof(link));
        assertThat(verify(flow,proof(old)).status()).isEqualTo(Status.INVALID);
        at(6);
        assertThat(issue(UUID.randomUUID(),"aliastest@gmail.com",Method.CODE).status()).isEqualTo(Status.HOURLY_LIMIT);
        at(60);
        assertThat(issue(UUID.randomUUID(),"aliastest@gmail.com",Method.CODE).status()).isEqualTo(Status.QUEUED);
    }

    @Test void failuresAcrossResendsBlockBothMethodsAndContextCannotBeChanged() {
        UUID flow = UUID.randomUUID();
        issue(flow,"blocked.test@gmail.com",Method.CODE);
        assertThat(verify(flow,"wrong").status()).isEqualTo(Status.INVALID);
        assertThat(verify(flow,"wrong").status()).isEqualTo(Status.INVALID);
        at(3);
        issue(flow,"blockedtest@gmail.com",Method.LINK);
        assertThat(verify(flow,"wrong").status()).isEqualTo(Status.BLOCKED);
        assertThat(delivery.prepare(queued.get(1))).isNull();
        at(17);
        assertThat(issue(UUID.randomUUID(),"blockedtest@gmail.com",Method.LINK).status()).isEqualTo(Status.BLOCKED);
        at(18);
        assertThat(issue(UUID.randomUUID(),"blockedtest@gmail.com",Method.CODE).status()).isEqualTo(Status.HOURLY_LIMIT);
        assertThat(issue(flow,"different@gmail.com",Method.CODE).status()).isEqualTo(Status.CONTEXT_MISMATCH);
        at(60);
        assertThat(issue(flow,"blockedtest@gmail.com",Method.CODE).status()).isEqualTo(Status.QUEUED);
    }

    @Test void simultaneousAliasesCannotExceedQuota() throws Exception {
        var pool = Executors.newFixedThreadPool(6);
        var barrier = new CyclicBarrier(6);
        try {
            List<Future<Status>> futures = new ArrayList<>();
            for (int i=0;i<6;i++) {
                int n=i;
                futures.add(pool.submit(() -> {
                    barrier.await(10,TimeUnit.SECONDS);
                    return issue(UUID.randomUUID(),"race.test+"+n+"@gmail.com",Method.CODE).status();
                }));
            }
            List<Status> statuses = new ArrayList<>();
            for (var future:futures) statuses.add(future.get(20,TimeUnit.SECONDS));
            assertThat(statuses).containsOnly(Status.QUEUED,Status.COOLDOWN);
            assertThat(queued).hasSize(1);
        } finally { pool.shutdownNow(); }
    }

    @Test void brevoIsMockedAndOnlyConfirmedDeliveryIsSent() {
        UUID flow = UUID.randomUUID();
        issue(flow,"mock.test@gmail.com",Method.CODE);
        EmailJob job = queued.get(0);
        var mail = new EmailService(mock(TemplateEngine.class),jobs,new ObjectMapper());
        var http = mock(RestTemplate.class);
        ReflectionTestUtils.setField(mail,"gmailChallengeDelivery",delivery);
        ReflectionTestUtils.setField(mail,"restTemplate",http);
        ReflectionTestUtils.setField(mail,"brevoApiKey","fake");
        ReflectionTestUtils.setField(mail,"brevoSenderEmail","sender@example.invalid");
        when(http.postForEntity(eq("https://api.brevo.com/v3/smtp/email"),any(HttpEntity.class),eq(String.class)))
                .thenReturn(ResponseEntity.ok("{\"messageId\":\"fake-id\"}"),ResponseEntity.ok("{}"));
        mail.processSingleJob(job);
        assertThat(job.getStatus()).isEqualTo(EmailJobStatus.SENT);
        assertThat(job.getTemplateData()).isEqualTo("{}");
        issue(UUID.randomUUID(),"mock2.test@gmail.com",Method.LINK);
        EmailJob failure=queued.get(queued.size()-1);
        mail.processSingleJob(failure);
        assertThat(failure.getStatus()).isEqualTo(EmailJobStatus.FAILED);
        assertThat(failure.getTemplateData()).isEqualTo("{}");
        issue(UUID.randomUUID(),"mock3.test@gmail.com",Method.CODE);
        EmailJob expired=queued.get(queued.size()-1);
        at(10);
        mail.processSingleJob(expired);
        assertThat(expired.getStatus()).isEqualTo(EmailJobStatus.FAILED);
        org.mockito.Mockito.verify(http,times(2)).postForEntity(anyString(),any(HttpEntity.class),eq(String.class));
    }
}
