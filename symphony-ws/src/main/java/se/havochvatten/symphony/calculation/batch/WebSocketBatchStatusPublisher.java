package se.havochvatten.symphony.calculation.batch;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.dto.BatchCalculationDto;

@ApplicationScoped
public class WebSocketBatchStatusPublisher implements BatchStatusPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(WebSocketBatchStatusPublisher.class);
    private static final ObjectMapper mapper = new ObjectMapper();

    @Override
    public void publish(int batchCalculationId, BatchCalculationDto status) {
        try {
            BatchStatusEndpoint.REGISTRY.send(batchCalculationId, mapper.writeValueAsString(status),
                (connection, json) -> connection.sendTextAndAwait(json));
        } catch (JsonProcessingException e) {
            LOG.warn("Could not serialise the status of batch {}", batchCalculationId, e);
        }
    }

    @Override
    public void forget(int batchCalculationId) {
        BatchStatusEndpoint.REGISTRY.forget(batchCalculationId);
    }
}
