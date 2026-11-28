package com.jaypay.membership.application.port.in;

import lombok.Builder;

@Builder
public record FindMembershipsCommand(String search, int page, int size) {
}
