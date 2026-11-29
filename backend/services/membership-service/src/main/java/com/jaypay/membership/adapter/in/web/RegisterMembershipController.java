package com.jaypay.membership.adapter.in.web;

import com.jaypay.common.WebAdapter;
import com.jaypay.common.membership.MembershipResponse;
import com.jaypay.membership.application.port.in.RegisterMembershipCommand;
import com.jaypay.membership.application.port.in.RegisterMembershipUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@WebAdapter
@RestController
@RequiredArgsConstructor
public class RegisterMembershipController {

    private final RegisterMembershipUseCase registerMembershipUseCase;

    @PostMapping(path = "/memberships")
    MembershipResponse registerMembership(@RequestBody RegisterMembershipRequest request) {
        RegisterMembershipCommand command = RegisterMembershipCommand.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(request.getPassword())
                .address(request.getAddress())
                .isValid(true)
                .isCorp(request.isCorp())
                .build();

        return MembershipResponseMapper.toResponse(registerMembershipUseCase.registerMembership(command));
    }

}
