package com.taskcenter.dto;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.taskcenter.model.UserProfile.Audience;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProfileDto(String id,boolean owner,String name,String fullName,String avatarUrl,
                         String bio,String profession,String city,List<String> links,
                         String statusNickname,Boolean online,Instant lastSeenAt,Boolean focusActive,
                         Status status,Stats stats,Relations relations,Map<String,Audience> visibility) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Summary(String id,String name,String fullName,String avatarUrl){}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Status(String emoji,String text,boolean busy,Instant expiresAt,Audience audience){}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Stats(Long assigned,Long done,Long focusSessions){}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Relations(Boolean contact,Boolean following,Boolean followedBy,String friendship,
                            Long followers,Long followingCount,Long friends){}
    public record Patch(@Size(max=160) String bio,@Size(max=60) String profession,@Size(max=60) String city,
                        @Size(max=4) List<@Size(max=400) String> links,
                        @Size(max=24) Map<String,Audience> visibility){}
    public record StatusRequest(@Size(max=32) String emoji,@Size(max=80) String text,Boolean busy,
                                Instant expiresAt,Audience audience){}
}
