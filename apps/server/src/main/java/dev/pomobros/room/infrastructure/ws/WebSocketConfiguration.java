package dev.pomobros.room.infrastructure.ws;

import dev.pomobros.room.application.RoomService;
import dev.pomobros.room.infrastructure.config.PomobrosProperties;
import java.time.InstantSource;
import java.util.List;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.converter.MessageConverter;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import tools.jackson.databind.json.JsonMapper;

/**
 * STOMP over native WebSocket at {@code /ws}, without SockJS (ADR 0002), with the in-memory broker (ADR 0003). See SPEC
 * §4.3: prefixes, heart-beats, ordering, authentication and errors.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSocketMessageBroker
public class WebSocketConfiguration implements WebSocketMessageBrokerConfigurer {

    static final long HEARTBEAT_MS = 10_000;

    private final JsonMapper jsonMapper;
    private final TaskScheduler taskScheduler;
    private final PomobrosProperties properties;
    private final ObjectProvider<RoomService> roomService;
    private final ObjectProvider<PrivateMessages> privateMessages;
    private final BeanFactory beanFactory;

    public WebSocketConfiguration(
            JsonMapper jsonMapper,
            @Qualifier("taskScheduler") TaskScheduler taskScheduler,
            PomobrosProperties properties,
            ObjectProvider<RoomService> roomService,
            ObjectProvider<PrivateMessages> privateMessages,
            BeanFactory beanFactory) {
        this.jsonMapper = jsonMapper;
        this.taskScheduler = taskScheduler;
        this.properties = properties;
        this.roomService = roomService;
        this.privateMessages = privateMessages;
        this.beanFactory = beanFactory;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns(properties.allowedOrigins().toArray(String[]::new));
        registry.setPreserveReceiveOrder(true);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.setApplicationDestinationPrefixes(Destinations.APP_PREFIX);
        registry.setUserDestinationPrefix(Destinations.USER_PREFIX);
        registry.setPreservePublishOrder(true);
        registry.enableSimpleBroker(Destinations.TOPIC_PREFIX, Destinations.QUEUE_PREFIX)
                .setHeartbeatValue(new long[] {HEARTBEAT_MS, HEARTBEAT_MS})
                .setTaskScheduler(taskScheduler);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(
                new StompAuthInterceptor(
                        roomService, () -> beanFactory.getBean("clientOutboundChannel", MessageChannel.class)),
                new SnapshotOnSubscribe(roomService, privateMessages));
    }

    @Override
    public boolean configureMessageConverters(List<MessageConverter> messageConverters) {
        messageConverters.add(new JacksonJsonMessageConverter(jsonMapper));
        return false;
    }

    @Bean
    RecentCommands recentCommands() {
        return new RecentCommands();
    }

    @Bean
    PrivateMessages privateMessages(@Lazy SimpMessageSendingOperations messaging, InstantSource clock) {
        return new PrivateMessages(messaging, clock);
    }

    @Bean
    StompRoomEventPublisher roomEventPublisher(@Lazy SimpMessageSendingOperations messaging, InstantSource clock) {
        return new StompRoomEventPublisher(messaging, clock);
    }
}
