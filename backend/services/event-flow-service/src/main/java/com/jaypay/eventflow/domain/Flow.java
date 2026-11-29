package com.jaypay.eventflow.domain;

import com.jaypay.common.flow.FlowOutcome;
import com.jaypay.common.flow.FlowStep;
import com.jaypay.common.flow.FlowType;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public record Flow(FlowSummary summary, List<RecordedStep> steps) {

    private static final Comparator<RecordedStep> IN_THE_ORDER_OF_THE_FLOW = Comparator.comparing(RecordedStep::step);

    public static Flow of(FlowType flowType, String flowId, List<RecordedStep> recorded) {
        List<RecordedStep> steps = recorded.stream().sorted(IN_THE_ORDER_OF_THE_FLOW).toList();
        FlowStep failedStep = steps.stream().filter(step -> step.outcome() == FlowOutcome.FAILED)
                .map(RecordedStep::step).findFirst().orElse(null);
        boolean completed = steps.stream().anyMatch(step -> step.step().completesFlow() && step.outcome() == FlowOutcome.SUCCEEDED);
        FlowStatus status = failedStep != null ? FlowStatus.FAILED : completed ? FlowStatus.SUCCEEDED : FlowStatus.IN_PROGRESS;
        List<Instant> times = steps.stream().map(RecordedStep::occurredAt).toList();
        return new Flow(new FlowSummary(flowType, flowId, status,
                first(steps, RecordedStep::membershipId),
                first(steps, RecordedStep::amount),
                times.stream().min(Comparator.naturalOrder()).orElseThrow(),
                times.stream().max(Comparator.naturalOrder()).orElseThrow(),
                steps.getLast().step(),
                failedStep,
                steps.size()), steps);
    }

    private static <T> T first(List<RecordedStep> steps, Function<RecordedStep, T> field) {
        return steps.stream().map(field).filter(Objects::nonNull).findFirst().orElse(null);
    }
}
