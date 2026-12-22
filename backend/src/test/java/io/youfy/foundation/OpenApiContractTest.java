package io.youfy.foundation;

import com.networknt.schema.InputFormat;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.junit.jupiter.api.Test;
import tools.jackson.dataformat.yaml.YAMLMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class OpenApiContractTest {
    @Test
    void validatesTheOpenApi30Contract() throws Exception {
        Path file = Path.of("..", "specs", "001-convert-organize-audio", "contracts", "openapi.yaml");
        String contract = Files.readString(file);
        var registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_4);
        var schema = registry.getSchema(SchemaLocation.of("classpath:openapi/openapi-3.0-2024-10-18.json"));
        var errors = schema.validate(contract, InputFormat.YAML);
        assertTrue(errors.isEmpty(), errors::toString);
        var document = YAMLMapper.builder().build().readTree(contract);
        assertEquals("3.0.3", document.path("openapi").asString());
        for (var reference : document.findValues("$ref")) {
            String pointer = reference.asString();
            assertTrue(pointer.startsWith("#/"), () -> "Unexpected external reference: " + pointer);
            assertFalse(document.at(pointer.substring(1)).isMissingNode(), () -> "Unresolved reference: " + pointer);
        }
    }
}
