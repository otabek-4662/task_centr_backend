package com.taskcenter.repository;

import com.taskcenter.model.Label;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

public interface LabelRepository extends JpaRepository<Label, String> {
    List<Label> findByWorkspaceId(String workspaceId);
    List<Label> findByWorkspaceIdAndIdIn(String workspaceId, java.util.Collection<String> ids);
    java.util.Optional<Label> findByIdAndWorkspaceId(String id, String workspaceId);

    @Transactional
    void deleteByWorkspaceId(String workspaceId);
}
