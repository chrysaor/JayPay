package com.jaypay.money.application.port.out;

import com.jaypay.money.domain.TopUp;

import java.util.List;

public interface FindTopUpsPort {

    List<TopUp> findTopUps(String membershipId, int limit);
}
