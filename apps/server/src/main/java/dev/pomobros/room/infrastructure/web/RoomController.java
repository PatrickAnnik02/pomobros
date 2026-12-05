package dev.pomobros.room.infrastructure.web;

import dev.pomobros.room.application.RoomAccess;
import dev.pomobros.room.application.RoomService;
import dev.pomobros.room.domain.Nickname;
import dev.pomobros.room.domain.RoomCode;
import dev.pomobros.room.infrastructure.config.PomobrosProperties;
import dev.pomobros.room.infrastructure.protocol.ProtocolMapper;
import dev.pomobros.room.infrastructure.protocol.RestDtos;
import dev.pomobros.room.infrastructure.protocol.RestDtos.CreateRoomRequest;
import dev.pomobros.room.infrastructure.protocol.RestDtos.JoinRoomRequest;
import dev.pomobros.room.infrastructure.protocol.RestDtos.ParticipantCredentials;
import dev.pomobros.room.infrastructure.protocol.RestDtos.RoomPreview;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** HTTP API of rooms (SPEC §4.2): create, preview and join. Real time goes over STOMP (ADR 0004). */
@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;
    private final PomobrosProperties properties;

    public RoomController(RoomService roomService, PomobrosProperties properties) {
        this.roomService = roomService;
        this.properties = properties;
    }

    @PostMapping
    public ResponseEntity<RestDtos.RoomAccess> create(@RequestBody CreateRoomRequest request) {
        Nickname nickname = Nickname.of(request.nickname());
        RoomAccess access = roomService.createRoom(nickname, ProtocolMapper.toSettings(request.settings()));
        return created(access);
    }

    @GetMapping("/{code}")
    public RoomPreview preview(@PathVariable String code) {
        return ProtocolMapper.toPreview(roomService.preview(parseCode(code)));
    }

    @PostMapping("/{code}/participants")
    public ResponseEntity<RestDtos.RoomAccess> join(@PathVariable String code, @RequestBody JoinRoomRequest request) {
        RoomCode roomCode = parseCode(code);
        Nickname nickname = Nickname.of(request.nickname());
        return created(roomService.join(roomCode, nickname));
    }

    private ResponseEntity<RestDtos.RoomAccess> created(RoomAccess access) {
        String code = access.code().value();
        RestDtos.RoomAccess body = new RestDtos.RoomAccess(
                access.roomId().toString(),
                code,
                joinUrl(code),
                new ParticipantCredentials(access.participantId().toString(), access.reconnectToken()));
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create("/api/rooms/" + code))
                .body(body);
    }

    private String joinUrl(String code) {
        String base = properties.publicUrl().toString();
        return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + "/r/" + code;
    }

    /** A code that cannot exist is reported as a room that does not exist, as the lobby shows both the same way. */
    private static RoomCode parseCode(String code) {
        try {
            return RoomCode.parse(code);
        } catch (DomainException e) {
            throw new DomainException(ErrorCode.ROOM_NOT_FOUND, "no room can have the code " + code);
        }
    }
}
