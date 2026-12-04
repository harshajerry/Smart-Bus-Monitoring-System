package com.smartbus.security;

import io.jsonwebtoken.Claims;
import java.util.List;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * WebSocket security:
 *  - anyone may subscribe to /topic/public/** (passenger page)
 *  - every other topic needs a valid JWT sent in the STOMP CONNECT header "Authorization"
 *  - clients may never SEND messages (all data goes in through the REST API)
 */
public class StompAuthInterceptor implements ChannelInterceptor {
    private final JwtService jwt;

    public StompAuthInterceptor(JwtService jwt) {
        this.jwt = jwt;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor acc = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (acc == null || acc.getCommand() == null) return message;
        if (StompCommand.CONNECT.equals(acc.getCommand())) {
            String header = acc.getFirstNativeHeader("Authorization");
            if (header != null && header.startsWith("Bearer ")) {
                try {
                    Claims c = jwt.parse(header.substring(7));
                    String role = "ROLE_" + c.get("role", String.class).toUpperCase();
                    acc.setUser(new UsernamePasswordAuthenticationToken(c.getSubject(), null, List.of(new SimpleGrantedAuthority(role))));
                } catch (Exception ignored) {
                    // invalid token: connect as anonymous (public topics only)
                }
            }
        } else if (StompCommand.SUBSCRIBE.equals(acc.getCommand())) {
            String dest = acc.getDestination();
            boolean isPublic = dest != null && dest.startsWith("/topic/public/");
            if (!isPublic && acc.getUser() == null) throw new MessagingException("Login required for this topic");
        } else if (StompCommand.SEND.equals(acc.getCommand())) {
            throw new MessagingException("Clients cannot send messages; use the REST API");
        }
        return message;
    }
}
