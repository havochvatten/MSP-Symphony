package se.havochvatten.symphony.calculation.batch;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.dto.BatchCalculationDto;
import se.havochvatten.symphony.entity.BatchCalculation;
import se.havochvatten.symphony.entity.CalculationResult;
import se.havochvatten.symphony.entity.Scenario;
import se.havochvatten.symphony.entity.ScenarioArea;
import se.havochvatten.symphony.scenario.ScenarioCopyOptions;
import se.havochvatten.symphony.scenario.ScenarioSplitOptions;
import se.havochvatten.symphony.service.CalcService;
import se.havochvatten.symphony.service.NewTransaction;
import se.havochvatten.symphony.service.ScenarioService;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Calculates the scenarios (or scenario areas) of one batch, one after the other, and reports the
 * progress after each step. The runner calls this from another bean, so the request context is
 * active for the whole batch.
 */
@ApplicationScoped
public class BatchCalculationProcessor {
    private static final Logger LOG = LoggerFactory.getLogger(BatchCalculationProcessor.class);

    @Inject
    CalcService calcService;

    @Inject
    ScenarioService scenarioService;

    @Inject
    BatchStatusPublisher publisher;

    @Inject
    NewTransaction newTransaction;

    @PersistenceContext(unitName = "symphonyPU")
    EntityManager em;

    /**
     * @param cancelled polled before each entity; once it is true the remaining entities are marked
     *                  as failed and the batch ends
     */
    @ActivateRequestContext
    public void process(int batchCalculationId, BooleanSupplier cancelled) {
        BatchCalculation batchCalculation = em.find(BatchCalculation.class, batchCalculationId);
        BatchCalculationDto status = new BatchCalculationDto(batchCalculation, null);
        ScenarioSplitOptions areasOptions = batchCalculation.getAreasOptions();
        int[] ids = batchCalculation.getEntities();

        for (int ix = 0; ix < ids.length; ++ix) {
            Scenario currentScenario;

            if (batchCalculation.isAreasCalculation()) {
                ScenarioArea area = em.find(ScenarioArea.class, ids[ix]);
                ScenarioCopyOptions copyOptions = new ScenarioCopyOptions(area, areasOptions);
                copyOptions.areaChangesToInclude =
                    areasOptions.applyAreaChanges() ? new int[]{ area.getId() } : new int[0];
                currentScenario = new Scenario(area.getScenario(), copyOptions, List.of(area));
                currentScenario.getAreas().get(0).setId(area.getId());
            } else {
                currentScenario = scenarioService.findById(ids[ix]);
            }

            status.setCurrentEntity(ids[ix]);
            publisher.publish(batchCalculationId, status);

            if (cancelled.getAsBoolean()) {
                int[] allFailed = Arrays.stream(ids)
                    .filter(entityId -> !status.getCalculated().contains(entityId))
                    .toArray();
                status.setFailed(allFailed);
                status.setCancelled(true);
                break;
            }

            try {
                CalculationResult calculationResult =
                    calcService.calculateScenarioImpact(currentScenario, batchCalculation.isAreasCalculation());
                status.getReports()[ix] = calculationResult.getId();
            } catch (Exception e) {
                LOG.warn("Batch {}: calculation of entity {} failed", batchCalculationId, ids[ix], e);
                status.getFailed().add(ids[ix]);
                continue;
            }

            status.getCalculated().add(ids[ix]);
        }

        status.setCurrentEntity(null);
        publisher.publish(batchCalculationId, status);

        batchCalculation.setCalculated(status.getCalculated());
        batchCalculation.setFailed(status.getFailed());
        newTransaction.run(() -> em.merge(batchCalculation));
    }
}
