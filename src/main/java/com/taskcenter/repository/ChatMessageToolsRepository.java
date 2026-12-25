package com.taskcenter.repository;
import com.taskcenter.model.ChatHiddenMessage;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
public interface ChatMessageToolsRepository extends JpaRepository<ChatHiddenMessage,String> {
    @Modifying
    @Query(value="insert into chat_hidden_messages(id,user_id,message_id) values(:id,:actor,:msg) on conflict do nothing",nativeQuery=true)
    int hide(@Param("id") String id,@Param("actor") String actor,@Param("msg") String msg);
}
