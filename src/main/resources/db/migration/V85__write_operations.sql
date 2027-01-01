-- A deleted result must not be recreated on replay.
CREATE TABLE write_operations (
    actor_id varchar(255) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    workspace_id varchar(255) NOT NULL REFERENCES workspaces(id) ON DELETE CASCADE,
    kind varchar(12) NOT NULL CHECK (kind IN ('TASK','COMMENT')),
    operation_id uuid NOT NULL,
    payload_hash varchar(64) NOT NULL,
    result_id varchar(255),
    PRIMARY KEY (actor_id,workspace_id,kind,operation_id)
);
CREATE INDEX idx_write_operations_workspace ON write_operations(workspace_id);
