package com.taskcenter.config;
import com.taskcenter.model.ChatMessageType;
public record ChatRoomTopic(ChatMessageType kind,String id) {
    public static final String PREFIX="/topic/chat-room/";
    public static ChatRoomTopic parse(String destination) {
        if (destination==null||!destination.startsWith(PREFIX)) return null;
        String[] parts=destination.substring(PREFIX.length()).split("/",-1);
        if (parts.length!=2||!parts[1].matches("[A-Za-z0-9_-]{1,255}")) return null;
        if (!parts[0].equals("GROUP")&&!parts[0].equals("WORKSPACE")) return null;
        return new ChatRoomTopic(ChatMessageType.valueOf(parts[0]),parts[1]);
    }
    public static String destination(ChatMessageType type,String id) { return PREFIX+type.name()+"/"+id; }
}
