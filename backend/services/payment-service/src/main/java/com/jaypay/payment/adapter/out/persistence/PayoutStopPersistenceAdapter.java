package com.jaypay.payment.adapter.out.persistence;

import com.jaypay.common.PersistenceAdapter;
import com.jaypay.payment.application.port.out.PayoutStopPort;
import com.jaypay.payment.domain.PayoutStop;
import lombok.RequiredArgsConstructor;

import java.util.Optional;

@PersistenceAdapter
@RequiredArgsConstructor
public class PayoutStopPersistenceAdapter implements PayoutStopPort {

    private final SpringDataPayoutStopRepository repository;

    @Override
    public Optional<PayoutStop> latest() {
        return repository.findFirstByOrderByStopIdDesc().map(PayoutStopPersistenceAdapter::toDomain);
    }

    @Override
    public void stop(String reason) {
        repository.stop(reason);
    }

    @Override
    public Optional<PayoutStop> lift(String liftedBy, String reason) {
        return repository.lift(liftedBy, reason).map(PayoutStopPersistenceAdapter::toDomain);
    }

    private static PayoutStop toDomain(PayoutStopJpaEntity entity) {
        PayoutStop.Lift lift = entity.getLiftedAt() == null
                ? null
                : new PayoutStop.Lift(entity.getLiftedBy(), entity.getLiftReason(), entity.getLiftedAt());
        return new PayoutStop(entity.getReason(), entity.getStoppedAt(), lift);
    }
}
