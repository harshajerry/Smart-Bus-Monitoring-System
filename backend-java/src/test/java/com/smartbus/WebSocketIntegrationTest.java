package com.smartbus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Starts the real server on a random port and checks that WebSocket (STOMP) updates arrive after a REST change. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WebSocketIntegrationTest {
    @LocalServerPort
    int port;
    @Autowired
    TestRestTemplate rest;

    private String token() {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        Map<?, ?> r = rest.postForObject("/api/v1/auth/login", new HttpEntity<>("{\"username\":\"admin\",\"password\":\"admin123\"}", h), Map.class);
        return (String) r.get("access_token");
    }

    private HttpEntity<String> json(String token, String body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setBearerAuth(token);
        return new HttpEntity<>(body, h);
    }

    private StompSession connect(String token) throws Exception {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new MappingJackson2MessageConverter());
        StompHeaders connectHeaders = new StompHeaders();
        if (token != null) connectHeaders.add("Authorization", "Bearer " + token);
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), connectHeaders, new StompSessionHandlerAdapter() { })
                .get(10, TimeUnit.SECONDS);
    }

    private BlockingQueue<Map<?, ?>> subscribe(StompSession session, String topic) {
        BlockingQueue<Map<?, ?>> queue = new LinkedBlockingQueue<>();
        session.subscribe(topic, new StompFrameHandler() {
            @Override public Type getPayloadType(StompHeaders headers) { return Map.class; }
            @Override public void handleFrame(StompHeaders headers, Object payload) { queue.add((Map<?, ?>) payload); }
        });
        return queue;
    }

    @Test
    void passengerCountChangesArriveLiveOnThePublicAndAdminTopics() throws Exception {
        String token = token();
        rest.postForObject("/api/v1/buses", json(token, "{\"bus_id\":\"WS1\",\"bus_number\":\"KA-WS-0001\",\"capacity\":50}"), Map.class);

        StompSession publicSession = connect(null);                 // a passenger: no login
        StompSession adminSession = connect(token);
        BlockingQueue<Map<?, ?>> publicQueue = subscribe(publicSession, "/topic/public/buses");
        BlockingQueue<Map<?, ?>> busQueue = subscribe(adminSession, "/topic/buses");
        BlockingQueue<Map<?, ?>> activityQueue = subscribe(adminSession, "/topic/activity");
        Thread.sleep(500);

        rest.postForObject("/api/v1/buses/WS1/passenger-events", json(token, "{\"event_id\":\"w1\",\"type\":\"ENTRY\",\"track_id\":4,\"confidence\":0.9}"), Map.class);

        Map<?, ?> pub = publicQueue.poll(8, TimeUnit.SECONDS);
        assertNotNull(pub, "no public update arrived");
        assertEquals("KA-WS-0001", pub.get("bus_number"));
        assertEquals(1, pub.get("passengers"));
        assertEquals(49, pub.get("available_seats"));
        assertTrue(!pub.containsKey("camera") && !pub.containsKey("has_device_key"));

        Map<?, ?> admin = busQueue.poll(8, TimeUnit.SECONDS);
        assertNotNull(admin, "no admin update arrived");
        assertEquals("WS1", admin.get("bus_id"));
        Map<?, ?> act = activityQueue.poll(8, TimeUnit.SECONDS);
        assertNotNull(act, "no activity arrived");
        publicSession.disconnect();
        adminSession.disconnect();
    }

    @Test
    void gpsChangesArriveLiveWithTheSimulatedFlag() throws Exception {
        String token = token();
        rest.postForObject("/api/v1/buses", json(token, "{\"bus_id\":\"WS2\",\"bus_number\":\"KA-WS-0002\"}"), Map.class);
        StompSession session = connect(null);
        BlockingQueue<Map<?, ?>> queue = subscribe(session, "/topic/public/buses");
        Thread.sleep(500);
        rest.postForObject("/api/v1/buses/WS2/gps", json(token, "{\"lat\":12.9,\"lon\":77.6,\"accuracy\":9,\"simulated\":true}"), Map.class);
        Map<?, ?> pub = queue.poll(8, TimeUnit.SECONDS);
        assertNotNull(pub, "no GPS update arrived");
        Map<?, ?> loc = (Map<?, ?>) pub.get("location");
        assertEquals(true, loc.get("simulated"));
        session.disconnect();
    }
}
