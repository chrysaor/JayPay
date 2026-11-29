package com.jaypay.money.adapter.out.persistence;

import com.jaypay.money.domain.LedgerAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ledger_line")
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class LedgerLineJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long lineId;

    @Column(nullable = false)
    private String entryKey;

    @Column(nullable = false)
    @Enumerated(EnumType.STRING)
    private LedgerAccount.Type accountType;

    @Column(nullable = false)
    private String accountOwner;

    @Column(nullable = false)
    private long amount;
}
