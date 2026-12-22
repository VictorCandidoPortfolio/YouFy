package io.youfy.queue;

import io.youfy.conversion.IndividualConversion;
import io.youfy.storage.Publications;
import tools.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

@Component
class QueueWork {
    private final IndividualConversion conversion;

    QueueWork(IndividualConversion conversion) { this.conversion = conversion; }
    void verifyDestination(Publications publications, JsonNode configuration) throws java.io.IOException {
        publications.verifyDestination(configuration);
    }

    IndividualConversion.Output perform(QueueRepository.Attempt attempt, BooleanSupplier cancelled, IntConsumer progress) throws Exception {
        return conversion.convert(attempt.source(), attempt.options(), true, progress, cancelled);
    }
}
