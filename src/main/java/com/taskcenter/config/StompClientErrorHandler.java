package com.taskcenter.config;

import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

final class StompClientErrorHandler extends StompSubProtocolErrorHandler {

    @Override
    public Message<byte[]> handleClientMessageProcessingError(Message<byte[]> clientMessage, Throwable ex) {
        String receipt = clientMessage == null ? null : StompHeaderAccessor.wrap(clientMessage).getReceipt();
        return errorFrame(receipt);
    }

    @Override
    public Message<byte[]> handleErrorMessageToClient(Message<byte[]> errorMessage) {
        return errorFrame(StompHeaderAccessor.wrap(errorMessage).getReceiptId());
    }

    private Message<byte[]> errorFrame(String receipt) {
        StompHeaderAccessor headers = StompHeaderAccessor.create(StompCommand.ERROR);
        headers.setMessage("STOMP request failed");
        if (receipt != null) {
            headers.setReceiptId(receipt);
        }
        return MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
    }
}
