package com.grash.service;

import com.grash.model.Notification;
import com.grash.model.OwnUser;
import com.grash.security.CustomUserDetail;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Covers grashjs/cmms 959b9173: the acting user is not notified about their own change. */
class NotificationServiceTest {
    private final NotificationService notificationService =
            new NotificationService(null, null, null, null);

    private static OwnUser user(long id) {
        OwnUser user = new OwnUser();
        user.setId(id);
        return user;
    }

    private static Notification notificationFor(OwnUser user) {
        Notification notification = new Notification();
        notification.setUser(user);
        return notification;
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void excludeCurrentUser_dropsTheActingUser() {
        OwnUser actor = user(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                CustomUserDetail.builder().user(actor).build(), null, List.of()));
        List<Notification> notifications = List.of(notificationFor(user(1L)), notificationFor(user(2L)));

        List<Notification> result = notificationService.excludeCurrentUser(notifications);

        assertEquals(1, result.size());
        assertEquals(2L, result.get(0).getUser().getId());
    }

    @Test
    void excludeCurrentUser_withoutAuthentication_keepsEveryone() {
        List<Notification> notifications = List.of(notificationFor(user(1L)), notificationFor(user(2L)));

        assertEquals(2, notificationService.excludeCurrentUser(notifications).size());
    }
}
