package com.taskcenter.service;

import com.taskcenter.dto.FileUploadResponse;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.model.ChatMessage;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.AbstractDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

class ChatFileClaimBatchTest {
    @Test
    void claimTwentyFilesUsesConstantStatementsAndRollsBackPartialFailure() {
        AtomicInteger statements = new AtomicInteger();
        var raw = new DriverManagerDataSource("jdbc:h2:mem:claims-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        var counted = new AbstractDataSource() {
            @Override public Connection getConnection() throws SQLException { return wrap(raw.getConnection()); }
            @Override public Connection getConnection(String u, String p) throws SQLException { return wrap(raw.getConnection(u, p)); }
            Connection wrap(Connection conn) {
                return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                        (proxy, method, args) -> {
                            if (method.getName().equals("prepareStatement")) statements.incrementAndGet();
                            try { return method.invoke(conn, args); } catch (InvocationTargetException e) { throw e.getCause(); }
                        });
            }
        };
        JdbcTemplate db = new JdbcTemplate(counted);
        db.execute("CREATE TABLE chat_uploads (file_url VARCHAR(300) PRIMARY KEY, thumbnail_url VARCHAR(300), owner_id VARCHAR(50), file_type VARCHAR(100), file_size BIGINT, claimed BOOLEAN DEFAULT FALSE)");
        TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(counted));
        ChatFiles files = new ChatFiles(db, null);
        List<FileUploadResponse> requests = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String url = "/api/files/chat-attachments/file-" + i;
            db.update("INSERT INTO chat_uploads(file_url,owner_id,file_type,file_size) VALUES (?,?,?,?)", url, "alice", "text/plain", 20);
            requests.add(FileUploadResponse.builder().fileUrl(url).fileType("text/html").build());
        }
        statements.set(0);
        var claimed = tx.execute(status -> files.claim("alice", ChatMessage.builder().build(), requests));
        assertThat(claimed).hasSize(20);
        assertThat(claimed).allSatisfy(a -> {
            assertThat(a.getFileType()).isEqualTo("text/plain");
            assertThat(a.getFileSize()).isEqualTo(20L);
        });
        int count = statements.get();
        System.out.println("AUDIT_CHAT_CLAIM_STATEMENTS=" + count);
        assertThat(count).isLessThanOrEqualTo(2);
        db.update("UPDATE chat_uploads SET claimed=false");
        db.update("UPDATE chat_uploads SET owner_id='bob' WHERE file_url=?", requests.get(19).getFileUrl());
        assertThatThrownBy(() -> tx.execute(status -> files.claim("alice", ChatMessage.builder().build(), requests)))
                .isInstanceOf(BadRequestException.class);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM chat_uploads WHERE claimed=true", Integer.class)).isZero();
        assertThatThrownBy(() -> tx.execute(status -> files.claim("alice", ChatMessage.builder().build(), List.of(requests.get(0), requests.get(0)))))
                .isInstanceOf(BadRequestException.class);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM chat_uploads WHERE claimed=true", Integer.class)).isZero();
    }
}
