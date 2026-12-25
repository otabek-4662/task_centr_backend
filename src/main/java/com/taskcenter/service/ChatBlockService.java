package com.taskcenter.service;
import com.taskcenter.exception.BadRequestException;
import com.taskcenter.exception.ResourceNotFoundException;
import com.taskcenter.repository.*;
import com.taskcenter.model.User;
import com.taskcenter.util.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.*;
import java.util.*;
@Service @RequiredArgsConstructor
public class ChatBlockService {
    private final ChatBlockRepository blocks;
    private final UserRepository users;
    /** Block decisions and pairwise mutations share the same ordered account locks. */
    static Map<String,User> lockUsers(UserRepository users,String a,String b) {
        Map<String,User> result=new HashMap<>();
        for(String id:new TreeSet<>(List.of(a,b)))users.findForSecurityChange(id).ifPresent(u->result.put(id,u));
        return result;
    }
    @Transactional
    public void block(String actor,String target) {
        if (actor.equals(target)) throw new BadRequestException("O‘zingizni bloklay olmaysiz");
        var locked=lockUsers(users,actor,target);
        if (!locked.containsKey(actor)||!locked.containsKey(target)) throw new ResourceNotFoundException("Foydalanuvchi topilmadi");
        blocks.block(UUID.randomUUID().toString(),actor,target,AppTime.nowUtc());
    }
    @Transactional
    public void unblock(String actor,String target) {
        lockUsers(users,actor,target);
        blocks.unblock(actor,target);
    }
    @Transactional(readOnly=true)
    public Page<String> list(String actor,Pageable p) {return blocks.blockedIds(actor,PageRequest.of(p.getPageNumber(),Math.min(p.getPageSize(),100)));}
    @Transactional(readOnly=true)
    public Set<String> blockedIn(String actor,Set<String> seen) {return seen.isEmpty()?Set.of():blocks.blockedIn(actor,seen);}
}
