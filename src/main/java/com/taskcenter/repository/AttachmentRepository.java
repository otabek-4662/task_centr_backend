package com.taskcenter.repository;

import com.taskcenter.model.Attachment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AttachmentRepository extends JpaRepository<Attachment, String> {

    @EntityGraph(attributePaths = {"uploader"})
    org.springframework.data.domain.Slice<Attachment> findByTaskIdOrderByCreatedAtDescIdDesc(
            String taskId, org.springframework.data.domain.Pageable page);

    @EntityGraph(attributePaths = {"uploader"})
    Optional<Attachment> findWithUploaderById(String id);
}
