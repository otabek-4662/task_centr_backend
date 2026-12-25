package com.taskcenter.repository;

import com.taskcenter.model.ChatGroupMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.Optional;

public interface ChatGroupMemberRepository extends JpaRepository<ChatGroupMember,String> {
    boolean existsByGroupIdAndUserIdAndState(String groupId,String userId,ChatGroupMember.State state);
    Optional<ChatGroupMember> findByGroupIdAndUserId(String groupId,String userId);
    Page<ChatGroupMember> findByGroupIdAndState(String groupId,ChatGroupMember.State state,Pageable page);
}
