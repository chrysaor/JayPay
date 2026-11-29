package com.jaypay.membership.adapter.out.persistence;

import com.jaypay.common.PersistenceAdapter;
import com.jaypay.membership.application.port.out.FindMembershipPort;
import com.jaypay.membership.application.port.out.ModifyMembershipPort;
import com.jaypay.membership.application.port.out.RegisterMembershipPort;
import com.jaypay.membership.domain.Membership;
import com.jaypay.membership.domain.MembershipPage;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@PersistenceAdapter
@RequiredArgsConstructor
public class MembershipPersistenceAdapter implements RegisterMembershipPort, FindMembershipPort, ModifyMembershipPort {

    private final SpringDataMembershipRepository membershipRepository;

    @Override
    public Membership.MembershipId createMembership(Membership.MembershipName membershipName, Membership.MembershipEmail membershipEmail, Membership.MembershipAddress membershipAddress, Membership.MembershipIsValid membershipIsValid, Membership.MembershipIsCorp membershipIsCorp) {
        MembershipJpaEntity saved = membershipRepository.save(new MembershipJpaEntity(
                membershipName.getMembershipName(),
                membershipEmail.getMembershipEmail(),
                membershipAddress.getMembershipAddress(),
                membershipIsValid.isMembershipIsValid(),
                membershipIsCorp.isMembershipIsCorp(),
                ""
        ));
        return new Membership.MembershipId(saved.getMembershipId().toString());
    }

    @Override
    public void removeMembership(Membership.MembershipId membershipId) {
        membershipRepository.deleteById(Long.parseLong(membershipId.getMembershipId()));
    }

    @Override
    public Optional<Membership> findMembership(Membership.MembershipId membershipId) {
        try {
            return membershipRepository.findById(Long.parseLong(membershipId.getMembershipId())).map(MembershipPersistenceAdapter::toDomain);
        } catch (NumberFormatException notAnId) {
            return Optional.empty();
        }
    }

    @Override
    public boolean isValidMembership(Membership.MembershipId membershipId) {
        return membershipRepository.findById(Long.parseLong(membershipId.getMembershipId())).map(MembershipJpaEntity::isValid).orElse(false);
    }

    @Override
    public List<Membership> findMembershipListByAddress(Membership.MembershipAddress membershipAddress) {
        return membershipRepository.findByAddress(membershipAddress.getMembershipAddress()).stream()
                .map(MembershipPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public List<Membership> findMerchants() {
        return membershipRepository.findMerchants().stream()
                .map(MembershipPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public MembershipPage findMembershipsByName(String name, int page, int size) {
        PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "membershipId"));
        Page<MembershipJpaEntity> found = name.isEmpty()
                ? membershipRepository.findAll(request)
                : membershipRepository.findByNameLike("%" + likeLiteral(name.toLowerCase(Locale.ROOT)) + "%", request);
        return new MembershipPage(found.map(MembershipPersistenceAdapter::toDomain).toList(), page, size, found.getTotalElements());
    }

    private static String likeLiteral(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    @Override
    @Transactional
    public void modifyMembership(Membership.MembershipId membershipId, Membership.MembershipName membershipName, Membership.MembershipEmail membershipEmail, Membership.MembershipAddress membershipAddress, Membership.MembershipIsValid membershipIsValid, Membership.MembershipIsCorp membershipIsCorp, Membership.MembershipRefreshToken membershipRefreshToken) {
        MembershipJpaEntity entity = membershipRepository.getReferenceById(Long.parseLong(membershipId.getMembershipId()));

        entity.setName(membershipName.getMembershipName());
        entity.setEmail(membershipEmail.getMembershipEmail());
        entity.setAddress(membershipAddress.getMembershipAddress());
        entity.setCorp(membershipIsCorp.isMembershipIsCorp());
        entity.setValid(membershipIsValid.isMembershipIsValid());
        entity.setRefreshToken(membershipRefreshToken.getRefreshToken());

        membershipRepository.save(entity);
    }

    private static Membership toDomain(MembershipJpaEntity entity) {
        return Membership.generateMember(
                new Membership.MembershipId(entity.getMembershipId().toString()),
                new Membership.MembershipName(entity.getName()),
                new Membership.MembershipEmail(entity.getEmail()),
                new Membership.MembershipAddress(entity.getAddress()),
                new Membership.MembershipIsValid(entity.isValid()),
                new Membership.MembershipIsCorp(entity.isCorp()),
                new Membership.MembershipRefreshToken(entity.getRefreshToken())
        );
    }
}
