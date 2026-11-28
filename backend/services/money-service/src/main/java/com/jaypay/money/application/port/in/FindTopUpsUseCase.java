package com.jaypay.money.application.port.in;

import com.jaypay.money.domain.TopUp;

import java.util.List;

public interface FindTopUpsUseCase {

    List<TopUp> findTopUps(String membershipId);
}
