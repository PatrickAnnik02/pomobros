package dev.pomobros.room.infrastructure.ws;

import dev.pomobros.shared.id.RoomId;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The STOMP destinations of the contract (SPEC §4.3, §4.5), all scoped by room. */
final class Destinations {

    static final String APP_PREFIX = "/app";
    static final String TOPIC_PREFIX = "/topic";
    static final String QUEUE_PREFIX = "/queue";
    static final String USER_PREFIX = "/user";

    private static final String ROOM_ID = "([0-9a-fA-F-]{36})";
    private static final Pattern COMMAND = Pattern.compile("^/app/rooms/" + ROOM_ID + "/[a-z]+(\\.[a-z]+)*$");
    private static final Pattern TOPIC = Pattern.compile("^/topic/rooms/" + ROOM_ID + "$");
    private static final Pattern PRIVATE_QUEUE = Pattern.compile("^/user/queue/rooms/" + ROOM_ID + "$");

    private Destinations() {}

    static String topic(RoomId roomId) {
        return TOPIC_PREFIX + "/rooms/" + roomId;
    }

    /** Destination of the private queue, relative to the user prefix (for {@code convertAndSendToUser}). */
    static String privateQueue(RoomId roomId) {
        return QUEUE_PREFIX + "/rooms/" + roomId;
    }

    /** The room of a destination a client may send to. */
    static Optional<String> roomOfSend(String destination) {
        return group(COMMAND, destination);
    }

    /** The room of a destination a client may subscribe to. */
    static Optional<String> roomOfSubscription(String destination) {
        return group(TOPIC, destination).or(() -> group(PRIVATE_QUEUE, destination));
    }

    /** The room of a subscription to the room topic, the one that triggers the snapshot. */
    static Optional<String> roomOfTopic(String destination) {
        return group(TOPIC, destination);
    }

    private static Optional<String> group(Pattern pattern, String destination) {
        if (destination == null) {
            return Optional.empty();
        }
        Matcher matcher = pattern.matcher(destination);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }
}
