package com.jaypay.membership.domain;

import java.util.List;

public record MembershipPage(List<Membership> members, int page, int size, long total) {
}
