package io.youfy.queue;

import io.youfy.conversion.IndividualConversion;
import org.springframework.stereotype.Component;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

@Component
class QueueWork {
    private final IndividualConversion conversion;

    QueueWork(IndividualConversion conversion) { this.conversion = conversion; }

    void perform(QueueRepository.Attempt attempt, BooleanSupplier cancelled, IntConsumer progress) throws Exception {
        // This phase verifies the temporary MP3. Publication is a later operation.
        try (var artifact = conversion.convert(attempt.source(), attempt.options(), true, progress, cancelled)) {
            if (!java.nio.file.Files.isRegularFile(artifact.file())) throw new java.io.IOException("MISSING_RESULT");
        }
    }
}
