package se.havochvatten.symphony.calculation.batch;

import se.havochvatten.symphony.dto.BatchCalculationDto;

/**
 * Delivers the progress of a batch calculation to whoever listens to that batch. The last status of a batch is
 * kept for listeners that connect later, until the batch entry is deleted.
 */
public interface BatchStatusPublisher {
    void publish(int batchCalculationId, BatchCalculationDto status);

    /** The batch entry is deleted: drop what is kept for it. */
    void forget(int batchCalculationId);
}
