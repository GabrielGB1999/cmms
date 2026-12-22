package com.grash.configuration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WebSocketConfigTest {
    private static class Registration extends ChannelRegistration {
        List<ChannelInterceptor> interceptors() {
            return getInterceptors();
        }
    }

    private Message<?> subscribe(String destination, Long userId) {
        Registration registration = new Registration();
        new WebSocketConfig().configureClientInboundChannel(registration);
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setDestination(destination);
        accessor.setSessionAttributes(userId == null ? new HashMap<>() : new HashMap<>(Map.of("userId", userId)));
        accessor.setLeaveMutable(true);
        return registration.interceptors().get(0)
                .preSend(MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders()), null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/notifications/5", "/notifications/5/exports/abc", "/notifications/5/imports/abc"})
    void allowsOwnDestinations(String destination) {
        assertNotNull(subscribe(destination, 5L));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/notifications/6", "/notifications/6/exports/abc", "/notifications/55/exports/abc",
            "/notifications/**", "/notifications/*/exports/abc", "/notifications", "/user/5/exports/abc"})
    void refusesOtherDestinations(String destination) {
        assertThrows(MessagingException.class, () -> subscribe(destination, 5L));
    }

    @Test
    void refusesUnauthenticatedSessions() {
        assertThrows(MessagingException.class, () -> subscribe("/notifications/null/exports/abc", null));
    }
}
