# Which behaviours have a test

Line coverage says which code ran. This page says which behaviour of each use case a test checks, and where none does. It was made for [#149](https://github.com/chrysaor/JayPay/issues/149) by reading the `port.in` interfaces of every service, the names of every test and the JaCoCo report per class. A cell names the test class that checks the case, "none" where no test does, and "-" where the case does not apply.

The cases:

- Normal: the request succeeds.
- Refused: each reason the use case refuses a request.
- Repeated: the same request arrives again or twice at once.
- Lost answer: a service it calls did the work and the answer did not arrive.
- Outage: a service it calls answers 5xx or does not answer.

## membership-service

| Use case | Normal | Refused | Repeated | Lost answer | Outage |
| --- | --- | --- | --- | --- | --- |
| Register a member | RegisterMembershipControllerTest, KeycloakAccountAdapterTest | RegisterMembershipControllerTest (no or blank name, email, password or address, malformed email, email taken, password refused), KeycloakAccountAdapterTest | - | - | VaultAdapterTest (Vault at start), RegisterMembershipControllerTest and KeycloakAccountAdapterTest (Keycloak) |
| Modify a member | MembershipResponseTest | ModifyMembershipControllerTest | - | - | - |
| Find a member by id or address | MembershipResponseTest, MembershipPersistenceTest | SignedInCustomerOfMembershipTest (another member), none (unknown id) | - | - | - |
| List the members for staff, by name or member id | MembershipListTest | MembershipListTest (request of the customer site, page size over 100, page below 0) | - | - | - |
| Check a member for a recharge (Axon) | CheckMembershipTest | CheckMembershipTest | - | - | - |
| Name of another member, list of merchants | PublicMembershipTest | PublicMembershipTest (unknown id, member that is not valid) | - | - | - |

## banking-service

| Use case | Normal | Refused | Repeated | Lost answer | Outage |
| --- | --- | --- | --- | --- | --- |
| Register a bank account | RegisterBankAccountControllerTest | RegisterBankAccountControllerTest (member not confirmed), RegisterBankAccountServiceTest (account not valid) | RegisterBankAccountControllerTest (another account) | - | RegisterBankAccountControllerTest, MembershipServiceAdapterTest |
| Register a bank account by event | RegisterBankAccountControllerTest | RegisterBankAccountServiceTest (Axon refuses) | none | - | none |
| Find the registered account | RegisterBankAccountControllerTest, BankingPersistenceTest | RegisterBankAccountControllerTest | - | - | - |
| Bank account information | RegisterBankAccountControllerTest | - | - | - | - |
| Transfer and reverse | BankTransferTest | BankTransferTest | BankTransferTest | BankTransferTest | BankTransferTest (bank does not answer) |

## money-service

| Use case | Normal | Refused | Repeated | Lost answer | Outage |
| --- | --- | --- | --- | --- | --- |
| Open a wallet | WalletInvariantsTest, RechargeSagaTest | MoneyPersistenceTest (second wallet) | WalletInvariantsTest | - | - |
| Increase | IncreaseMoneyTest | IncreaseMoneyTest (member that is not valid) | WalletInvariantsTest | - | WalletInvariantsTest (membership-service) |
| Decrease | WalletInvariantsTest | WalletInvariantsTest | WalletInvariantsTest | - | - |
| Refund | WalletInvariantsTest | WalletInvariantsTest | WalletInvariantsTest | - | - |
| Recharge through the saga | RechargeSagaTest, RechargeSagaFirstStartTest | RechargeSagaTest | RechargeSagaTest | RechargeSagaTest | RechargeSagaTest |
| Balances of members | MoneyPersistenceTest | - | - | - | - |
| Top-ups of a member | TopUpHistoryTest | TopUpHistoryTest (another member) | - | - | - |

## payment-service

| Use case | Normal | Refused | Repeated | Lost answer | Outage |
| --- | --- | --- | --- | --- | --- |
| Request a payment | PaymentInvariantsTest | PaymentInvariantsTest | PaymentInvariantsTest | PaymentInvariantsTest | PaymentInvariantsTest (money-service, membership-service) |
| Resume unconfirmed payments | PaymentInvariantsTest, SchemaUpgradeTest | PaymentInvariantsTest | PaymentInvariantsTest | PaymentInvariantsTest | PaymentInvariantsTest |
| List paid payments and finish a settlement | PaymentInvariantsTest, PaymentPersistenceTest | PaymentPersistenceTest | PaymentPersistenceTest | - | - |
| Settle paid payments | SettlementServiceTest, SettlementTest | SettlementServiceTest, SettlementTest | SettlementTest, SettlementServiceTest | SettlementTest | SettlementTest |
| Payments of a member | PaymentHistoryTest | PaymentHistoryTest (another member) | - | - | - |

## remittance-service

| Use case | Normal | Refused | Repeated | Lost answer | Outage |
| --- | --- | --- | --- | --- | --- |
| Request a remittance | RemittanceInvariantsTest | RemittanceInvariantsTest, RemittancePersistenceTest | RemittanceInvariantsTest | RemittanceInvariantsTest | RemittanceInvariantsTest (money-service, banking-service, membership-service) |
| Resume unfinished remittances | RemittanceInvariantsTest, SchemaUpgradeTest | - | RemittanceInvariantsTest | RemittanceInvariantsTest | RemittanceInvariantsTest |
| Remittances of a member | RemittanceInvariantsTest, RemittanceHistoryTest | RemittanceHistoryTest (another member) | - | - | - |

## money-query-service and money-aggregation-service

| Use case | Normal | Refused | Repeated | Lost answer | Outage |
| --- | --- | --- | --- | --- | --- |
| Add an increase to the region total | MoneySumByAddressServicesTest, RegionTotalTest | RegionTotalTest (rolled back recharge, member that does not exist) | RegionTotalTest, DynamoDBAdapterTest | - | DynamoDBAdapterTest (table), RegionTotalTest and MembershipServiceAdapterTest (membership-service) |
| Read the region total | MoneySumByAddressServicesTest | - | - | - | DynamoDBAdapterTest |
| Sum the balances at an address | GetMoneySumByAggregationServiceTest, GetMoneySumControllerTest | - | - | - | GetMoneySumControllerTest |

## event-flow-service and logging-consumer

| Use case | Normal | Refused | Repeated | Lost answer | Outage |
| --- | --- | --- | --- | --- | --- |
| Record a flow step | EventFlowKafkaTest, FlowTest | EventFlowKafkaTest (not a flow step, another type) | EventFlowKafkaTest | - | - |
| Find flows | EventFlowKafkaTest | EventFlowKafkaTest | - | - | - |
| Forget old flows | EventFlowKafkaTest | - | - | - | - |
| Log every message of the logging topic | LoggingConsumerKafkaTest | - | - | - | - |

## Code no test reaches

From the JaCoCo report of all modules at the time of the audit, 293 classes with code. auth-service, which the audit counted, is gone since the gateway checks the staff token, and `make smoke` checks that table on a running stack.

| Class | Not reached | What it means |
| --- | --- | --- |
| `GetMoneySumByAggregationService`, `GetMoneySumController` | every line | Closed here by GetMoneySumByAggregationServiceTest. The controller is covered by GetMoneySumControllerTest |
| `AuthMembershipService` | 9 of 12 branches | Closed at the time by AuthMembershipControllerTest. The class is gone since customers sign in through Keycloak, decision [0044](decisions/0044-customers-sign-in-through-keycloak.md), and NoSignInOfItsOwnTest checks that its endpoints are |
| `RegisterBankAccountService`, `BankAccountAdapter` | 3 of 6 and 4 of 4 branches | The refusals of a registration are closed by [#225](https://github.com/chrysaor/JayPay/issues/225). The branches of `BankAccountAdapter` are the fake bank's refusal of a transfer, which `BankTransferTest` replaces with its own bank |
| `FlowRetentionScheduler`, `SettlementBatchScheduler` | every line, 5 each | Each only calls its use case on a schedule. The use cases are tested, the schedule is not. `SettlementBatchScheduler` is gone since payment-service settles the payments with `SettlementScheduler`, [#163](https://github.com/chrysaor/JayPay/issues/163), which only calls its use case too |
| `DummyDataGenerator`, `DummyMoneyDataSimulator` in `tools/utility` | every line, 130 | Developer tools that filled a running stack. They are gone since `make seed` fills it through the gateway, [#251](https://github.com/chrysaor/JayPay/issues/251), and `scripts/test_seed.py` tests it |
| `FlowEventListener` | 7 of 22 branches | The checks that a step names its flow, service, outcome and time. The tests send two kinds of malformed step |
| `ChangeMoneyService`, `MoneyRechargeSaga` | 7 of 40 and 5 of 25 branches | Not read branch by branch in this audit |
| `BankingServiceAdapter` in settlement-service and remittance-service | 6 of 16 and 5 of 16 branches | Not read branch by branch in this audit. The one of settlement-service is in payment-service since [#163](https://github.com/chrysaor/JayPay/issues/163) |

## What the audit changed

- membership-service had no test for sign-in, token refresh or the member of a token. The new tests found that a sign-in of a member that does not exist answered 500, which is now 404 `MEMBERSHIP_NOT_FOUND`.
- money-aggregation-service had no test for its one use case. It now has one for the sum over more than 100 members and for an address without members.
- remittance-service had no test for the remittances of a member. It now has one.
- [#225](https://github.com/chrysaor/JayPay/issues/225) found that a member who registered another bank account kept the first one, and fixed it.
- [#223](https://github.com/chrysaor/JayPay/issues/223) found that a payment, a remittance, a bank account registration and the sum of balances read an outage of a service they call as a refusal or failed on it, and decision [0035](decisions/0035-an-outage-of-a-checked-service-answers-503.md) fixed the answer.
- [#228](https://github.com/chrysaor/JayPay/issues/228) found that a top-up handled during an outage of membership-service never reached the region total. money-query-service now asks again for a fixed time, see decision [0036](decisions/0036-region-total-asks-for-the-address-for-a-fixed-time.md).
- Three gaps are filed: [#223](https://github.com/chrysaor/JayPay/issues/223), [#224](https://github.com/chrysaor/JayPay/issues/224) and [#225](https://github.com/chrysaor/JayPay/issues/225).

Mutation testing would show which of the tested lines a test would notice changing. It needs a new build plugin, and the owner decided not to add it for now, see decision [0039](decisions/0039-no-mutation-testing-for-now.md).
