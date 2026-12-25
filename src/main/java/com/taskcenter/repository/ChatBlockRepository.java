package com.taskcenter.repository;
import com.taskcenter.model.ChatBlock;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.Set;

public interface ChatBlockRepository extends JpaRepository<ChatBlock,String> {
    @Modifying
    @Query(value="insert into chat_blocks(id,blocker_id,blocked_id,created_at) values(:id,:actor,:target,:now) on conflict do nothing",nativeQuery=true)
    int block(@Param("id") String id,@Param("actor") String actor,@Param("target") String target,@Param("now") LocalDateTime now);
    @Modifying
    @Query("delete from ChatBlock b where b.blockerId=:actor and b.blockedId=:target")
    void unblock(@Param("actor") String actor,@Param("target") String target);
    @Query("select b.blockedId from ChatBlock b where b.blockerId=:actor order by b.createdAt desc,b.id")
    Page<String> blockedIds(@Param("actor") String actor,Pageable page);
    @Query("select b.blockedId from ChatBlock b where b.blockerId=:actor and b.blockedId in :seen")
    Set<String> blockedIn(@Param("actor") String actor,@Param("seen") Set<String> seen);
}
