package dev.pomobros.contract;

import com.networknt.schema.Error;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * The JSON Schemas of {@code packages/protocol}, read from the test classpath ({@code protocol/schemas}), for tests
 * that check what the server really sends (SPEC §7.1).
 */
public final class ContractSchemas {

    static final String BASE_ID = "https://pomobros.app/protocol/v1/";

    static final SchemaRegistry REGISTRY = SchemaRegistry.withDefaultDialect(
            SpecificationVersion.DRAFT_2020_12,
            builder -> builder.schemaIdResolvers(
                    resolvers -> resolvers.mapPrefix(BASE_ID, "classpath:protocol/schemas/")));

    private ContractSchemas() {}

    /**
     * Validates {@code data} against a schema of the contract.
     *
     * @param schemaPath the schema's path under {@code schemas/}, for example {@code ws/server-message.schema.json}
     * @return the validation errors; empty if the data is valid
     */
    public static List<Error> validate(String schemaPath, JsonNode data) {
        return REGISTRY.getSchema(SchemaLocation.of(BASE_ID + schemaPath)).validate(data);
    }
}
