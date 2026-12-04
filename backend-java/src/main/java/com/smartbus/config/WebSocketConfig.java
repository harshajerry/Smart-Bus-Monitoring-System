package com.smartbus.config;

import com.smartbus.security.JwtService;
import com.smartbus.security.StompAuthInterceptor;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/** Live updates: connect to ws://host:8000/ws with a STOMP client and subscribe to /topic/... */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private final JwtService jwt;
    private final AppProps props;

    public WebSocketConfig(JwtService jwt, AppProps props) {
        this.jwt = jwt;
        this.props = props;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // pages from CORS_ORIGINS, plus any page opened through a private network address (a phone on the same Wi-Fi: 192.168.x.x, 10.x.x.x, 172.x.x.x).
        // WebSocket clients authenticate with the JWT in the STOMP header, not with cookies, so this does not open the admin topics.
        List<String> origins = new ArrayList<>(props.corsList());
        origins.addAll(List.of("http://192.168.*:*", "http://10.*:*", "http://172.*:*"));
        registry.addEndpoint("/ws").setAllowedOriginPatterns(origins.toArray(new String[0]));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new StompAuthInterceptor(jwt));
    }
}
