package dev.pomobros.room.infrastructure.ws;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/** Duplicate commands within a session (SPEC §4.4). */
class RecentCommandsTest {

    private final RecentCommands recent = new RecentCommands();

    @Test
    void aCommandId_isNewOncePerSession() {
        assertThat(recent.firstTime("s1", "a")).isTrue();
        assertThat(recent.firstTime("s1", "a")).isFalse();
        assertThat(recent.firstTime("s2", "a")).isTrue();
    }

    @Test
    void onlyTheLast256AreRemembered() {
        for (int i = 0; i <= RecentCommands.PER_SESSION; i++) {
            assertThat(recent.firstTime("s1", "c" + i)).isTrue();
        }

        assertThat(recent.firstTime("s1", "c" + RecentCommands.PER_SESSION)).isFalse();
        assertThat(recent.firstTime("s1", "c0")).isTrue();
    }

    @Test
    void aSessionIsForgotten_whenItEnds() {
        recent.firstTime("s1", "a");
        StompHeaderAccessor headers = StompHeaderAccessor.create(StompCommand.DISCONNECT);
        headers.setSessionId("s1");
        var message = MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());

        recent.forget(new SessionDisconnectEvent(this, message, "s1", CloseStatus.NORMAL));

        assertThat(recent.sessions()).isZero();
        assertThat(recent.firstTime("s1", "a")).isTrue();
    }
}
