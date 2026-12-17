package se.havochvatten.symphony.calculation.batch;

/** Fired once the row of a queued batch calculation is committed. */
public record BatchCalculationQueued(int batchCalculationId) {
}
