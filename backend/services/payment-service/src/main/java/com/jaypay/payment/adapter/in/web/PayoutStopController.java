package com.jaypay.payment.adapter.in.web;

import com.jaypay.common.WebAdapter;
import com.jaypay.payment.application.port.in.PayoutStopUseCase;
import com.jaypay.payment.domain.PayoutStop;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Optional;

@WebAdapter
@RestController
@RequiredArgsConstructor
public class PayoutStopController {

    static final String STAFF_HEADER = "X-JayPay-Staff";
    private static final int LONGEST_REASON = 1000;

    private final PayoutStopUseCase payoutStopUseCase;

    @GetMapping(path = "/settlement/payout-stop")
    PayoutStopDetail payoutStop() {
        return PayoutStopDetail.of(payoutStopUseCase.latestPayoutStop());
    }

    @PostMapping(path = "/settlement/payout-stop/lift", consumes = MediaType.APPLICATION_JSON_VALUE)
    PayoutStopDetail lift(@RequestHeader(name = STAFF_HEADER, required = false) String staff, @RequestBody LiftRequest request) {
        if (staff == null || staff.isBlank()) {
            throw new StaffNotNamedException();
        }
        String reason = request.reason() == null ? "" : request.reason().strip();
        if (reason.isEmpty() || reason.length() > LONGEST_REASON) {
            throw new PaymentRequestRejected("LIFT_REASON_REQUIRED", "Send the reason for lifting the stop, 1 to 1000 characters.");
        }
        return PayoutStopDetail.of(Optional.of(payoutStopUseCase.liftPayoutStop(staff.strip(), reason)));
    }

    record LiftRequest(String reason) {
    }

    record PayoutStopDetail(boolean stopped, String reason, Instant stoppedAt, String liftedBy, String liftReason, Instant liftedAt) {

        static PayoutStopDetail of(Optional<PayoutStop> latest) {
            if (latest.isEmpty()) {
                return new PayoutStopDetail(false, null, null, null, null, null);
            }
            PayoutStop stop = latest.get();
            PayoutStop.Lift lift = stop.lift();
            return lift == null
                    ? new PayoutStopDetail(true, stop.reason(), stop.stoppedAt(), null, null, null)
                    : new PayoutStopDetail(false, stop.reason(), stop.stoppedAt(), lift.liftedBy(), lift.reason(), lift.liftedAt());
        }
    }
}
