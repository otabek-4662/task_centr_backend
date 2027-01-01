package com.taskcenter.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.taskcenter.exception.ConflictException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.model.Workspace;
import com.taskcenter.util.InvitationTokenUtil;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.StreamSupport;

/** A failed mutation rolls its receipt back in the same transaction. */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class WriteOperations {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final EntityManager entityManager;

    public WriteOperations(JdbcTemplate db, ObjectMapper json, EntityManager entityManager) {
        this.db = db;
        this.json = json;
        this.entityManager = entityManager;
    }

    record Claim(String actor, String workspace, String kind, UUID id, String previous) {}

    // Both DTOs are flat. Their only arrays are unordered sets of IDs or names.
    private String fingerprint(String target, Object body) {
        ObjectNode fields = json.valueToTree(body);
        fields.remove("operationId");
        fields.put("_target", target);
        var ordered = new TreeMap<String,Object>();
        fields.fields().forEachRemaining(entry -> {
            var value = entry.getValue();
            if (!value.isNull()) ordered.put(entry.getKey(), value instanceof ArrayNode array
                    ? StreamSupport.stream(array.spliterator(), false).map(v -> v.toString()).sorted().toList()
                    : value);
        });
        return InvitationTokenUtil.hashToken(json.valueToTree(ordered).toString());
    }

    Claim claim(String actor, String workspace, String kind, UUID id, String target, Object request) {
        String hash = fingerprint(target, request);
        int inserted = db.update("""
                INSERT INTO write_operations(actor_id,workspace_id,kind,operation_id,payload_hash)
                VALUES (?,?,?,?,?) ON CONFLICT DO NOTHING
                """,actor,workspace,kind,id,hash);
        if (inserted == 1) return new Claim(actor,workspace,kind,id,null);
        // PostgreSQL waits for the winner. Read its committed result in a new statement.
        return db.queryForObject("""
                SELECT payload_hash,result_id FROM write_operations
                WHERE actor_id=? AND workspace_id=? AND kind=? AND operation_id=?
                """, (rs,row) -> {
            if (!hash.equals(rs.getString(1)) || rs.getString(2) == null)
                throw new ConflictException("OPERATION_CONFLICT", "Bu amal boshqa ma’lumot bilan bajarilgan.");
            return new Claim(actor,workspace,kind,id,rs.getString(2));
        }, actor,workspace,kind,id);
    }

    Workspace lockSequence(String workspaceId) {
        // Serialize the next public ID, keeping concurrent FK key-share locks compatible.
        String lock = db.execute((ConnectionCallback<String>) connection ->
                "PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())
                        ? " FOR NO KEY UPDATE" : " FOR UPDATE");
        db.queryForObject("SELECT id FROM workspaces WHERE id=?" + lock, String.class, workspaceId);
        Workspace workspace = entityManager.find(Workspace.class, workspaceId);
        if (workspace == null) throw new ResourceNotFoundException("Ish maydoni topilmadi");
        entityManager.refresh(workspace);
        return workspace;
    }

    void finish(Claim claim, String result) {
        int count = db.update("""
                UPDATE write_operations SET result_id=?
                WHERE actor_id=? AND workspace_id=? AND kind=? AND operation_id=? AND result_id IS NULL
                """,result,claim.actor(),claim.workspace(),claim.kind(),claim.id());
        if (count != 1 || result == null) throw new IllegalStateException("Missing write operation");
    }
}
