package dev.pomobros.shared.id;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdsTest {

    private static final String V4 = "8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77";

    @Test
    void parsesCanonicalVersion4Uuids_inAnyCase() {
        assertThat(RoomId.parse(V4).toString()).isEqualTo(V4);
        assertThat(ParticipantId.parse(V4.toUpperCase())).isEqualTo(new ParticipantId(UUID.fromString(V4)));
    }

    @Test
    void randomUuidsAreAccepted() {
        UUID random = UUID.randomUUID();

        assertThat(new RoomId(random).value()).isEqualTo(random);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "1-1-1-1-1",
                "8f0c2b1e5d7a4c1e9b0a2f6d3e1c4a77",
                "8f0c2b1e-5d7a-1c1e-9b0a-2f6d3e1c4a77",
                "8f0c2b1e-5d7a-4c1e-cb0a-2f6d3e1c4a77",
                "not-a-uuid",
                ""
            })
    void rejectsLenientFormsOtherVersionsAndOtherVariants(String text) {
        assertThatThrownBy(() -> RoomId.parse(text)).isInstanceOfSatisfying(DomainException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
            assertThat(e.field()).contains("roomId");
        });
    }

    @Test
    void rejectsMissingValues() {
        assertThatThrownBy(() -> ParticipantId.parse(null))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.field()).contains("participantId"));
    }
}
