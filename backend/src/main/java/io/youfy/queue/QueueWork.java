package io.youfy.queue;

import io.youfy.conversion.IndividualConversion;
import io.youfy.metadata.AudioMetadata;
import io.youfy.metadata.Covers;
import io.youfy.storage.Publications;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

@Component
class QueueWork {
    private final IndividualConversion conversion;
    private final Covers covers;
    private final JsonMapper json = JsonMapper.builder().build();

    QueueWork(IndividualConversion conversion, Covers covers) { this.conversion = conversion; this.covers = covers; }
    void verifyDestination(Publications publications, JsonNode configuration) throws java.io.IOException {
        publications.verifyDestination(configuration);
    }

    IndividualConversion.Output perform(QueueRepository.Attempt attempt, BooleanSupplier cancelled, IntConsumer progress) throws Exception {
        var configuration = json.readTree(attempt.configuration());
        var tags = AudioMetadata.parse(configuration.path("metadata")).tags();
        return conversion.convert(attempt.source(), attempt.options(), true, progress, cancelled, tags,
            directory -> covers.copyForTask(attempt.task().id(), directory, configuration.has("coverId")));
    }
}
