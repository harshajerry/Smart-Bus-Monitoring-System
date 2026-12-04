package com.smartbus.live;

import com.smartbus.dto.Views.ActivityView;
import com.smartbus.dto.Views.AlertView;
import com.smartbus.dto.Views.BusView;
import com.smartbus.dto.Views.PublicBus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Sends live updates over WebSocket (STOMP) AFTER the database transaction has been committed, so a screen never sees data
 * that was rolled back.   Topics: /topic/buses, /topic/activity, /topic/alerts (login needed)  and  /topic/public/buses (everyone).
 */
@Component
public class StompBroadcaster implements LiveBroadcaster {
    private final SimpMessagingTemplate template;

    public StompBroadcaster(SimpMessagingTemplate template) {
        this.template = template;
    }

    @Override
    public void bus(BusView full, PublicBus pub) {
        afterCommit(() -> {
            template.convertAndSend("/topic/buses", full);
            template.convertAndSend("/topic/public/buses", pub);
        });
    }

    @Override
    public void activity(ActivityView activity) {
        afterCommit(() -> template.convertAndSend("/topic/activity", activity));
    }

    @Override
    public void alert(AlertView alert) {
        afterCommit(() -> template.convertAndSend("/topic/alerts", alert));
    }

    private void afterCommit(Runnable send) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}
