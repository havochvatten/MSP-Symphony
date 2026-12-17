package se.havochvatten.symphony.calculation.batch;

import se.havochvatten.symphony.dto.BatchCalculationDto;

/** Delivers the progress of a batch calculation to whoever listens to that batch. */
public interface BatchStatusPublisher {
    void publish(int batchCalculationId, BatchCalculationDto status);
}
