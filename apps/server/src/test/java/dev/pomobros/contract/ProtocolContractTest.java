package dev.pomobros.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import dev.pomobros.shared.error.ErrorCode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The server side of the contract tests (SPEC §7.1): the golden examples of {@code packages/protocol} are valid against
 * its JSON Schemas with the validator the server uses, and every error code the server can produce is in the schema's
 * catalog. Schemas and examples come from the classpath ({@code protocol/}, see the test resources of the POM).
 *
 * <p>Examples follow the convention of the protocol package: {@code examples/<schema>/<case>.json} is validated against
 * {@code schemas/<schema>.schema.json}, and {@code examples/<catalog>/<key>/<case>.json} against the property
 * {@code <key>} of a catalog schema.
 */
class ProtocolContractTest {

    private static final String BASE_ID = "https://pomobros.app/protocol/v1/";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Path PROTOCOL = classpathDirectory("protocol");
    private static final Path SCHEMAS = PROTOCOL.resolve("schemas");
    private static final Path EXAMPLES = PROTOCOL.resolve("examples");
    private static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(
            SpecificationVersion.DRAFT_2020_12,
            builder -> builder.schemaIdResolvers(
                    resolvers -> resolvers.mapPrefix(BASE_ID, "classpath:protocol/schemas/")));

    record Example(String name, String schemaPath, String catalogKey, JsonNode data) {

        @Override
        public String toString() {
            return name;
        }
    }

    static List<Example> examples() {
        try (Stream<Path> files = Files.walk(EXAMPLES)) {
            return files.filter(path -> path.toString().endsWith(".json"))
                    .sorted()
                    .map(ProtocolContractTest::locate)
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("examples")
    void example_isValidAgainstItsSchema(Example example) {
        String location = BASE_ID
                + example.schemaPath()
                + (example.catalogKey() == null ? "" : "#/properties/" + example.catalogKey());
        Schema schema = REGISTRY.getSchema(SchemaLocation.of(location));

        List<Error> errors = schema.validate(example.data());

        assertThat(errors).as(example.name()).isEmpty();
    }

    @Test
    void schemas_rejectAnInvalidMessage() {
        // Guards against a validator that silently accepts everything (for example, unresolved references).
        Schema serverMessage = REGISTRY.getSchema(SchemaLocation.of(BASE_ID + "ws/server-message.schema.json"));
        JsonNode pong = read(EXAMPLES.resolve("ws/server-message/time-pong.json"));
        JsonNode broken = JSON.readTree(pong.toString().replace("\"pingId\":3", "\"pingId\":\"3\""));

        assertThat(serverMessage.validate(pong)).isEmpty();
        assertThat(serverMessage.validate(broken)).isNotEmpty();
    }

    @Test
    void everyServerErrorCode_isInTheContractCatalog() {
        JsonNode catalog = read(SCHEMAS.resolve("common.schema.json")).at("/$defs/ErrorCode/enum");
        Set<String> contract = new HashSet<>();
        catalog.forEach(code -> contract.add(code.asString()));
        Set<String> server = Arrays.stream(ErrorCode.values()).map(Enum::name).collect(Collectors.toSet());

        assertThat(contract).isNotEmpty().containsAll(server);
    }

    @Test
    void examples_areFound() {
        assertThat(examples()).hasSizeGreaterThan(30);
    }

    private static Example locate(Path file) {
        String relative = EXAMPLES.relativize(file).toString().replace('\\', '/');
        List<String> segments = List.of(relative.split("/"));
        for (int length = segments.size() - 1; length >= 1; length--) {
            String schemaPath = String.join("/", segments.subList(0, length)) + ".schema.json";
            if (!Files.exists(SCHEMAS.resolve(schemaPath))) {
                continue;
            }
            List<String> rest = new ArrayList<>(segments.subList(length, segments.size()));
            if (rest.size() == 1) {
                return new Example(relative, schemaPath, null, read(file));
            }
            if (rest.size() == 2) {
                return new Example(relative, schemaPath, rest.getFirst(), read(file));
            }
        }
        throw new IllegalStateException("no schema for example " + relative);
    }

    private static JsonNode read(Path file) {
        try {
            return JSON.readTree(Files.readString(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path classpathDirectory(String name) {
        URL url = Objects.requireNonNull(
                ProtocolContractTest.class.getClassLoader().getResource(name),
                name + " is not on the test classpath; see the test resources of the POM");
        try {
            return Path.of(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
