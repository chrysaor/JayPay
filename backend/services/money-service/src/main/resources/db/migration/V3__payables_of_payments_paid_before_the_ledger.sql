insert into ledger_entry (entry_key, recorded_at)
select 'opening:payment:' || substr(payout.entry_key, 8), now() from ledger_line payout
where payout.entry_key like 'payout:%' and payout.account_type = 'MERCHANT_PAYABLES'
  and not exists (select 1 from ledger_line paid
                  where paid.entry_key = 'payment-' || substr(payout.entry_key, 8) || '-decrease'
                    and paid.account_type = 'MERCHANT_PAYABLES' and paid.account_owner = payout.account_owner and paid.amount < 0);
insert into ledger_line (entry_key, account_type, account_owner, amount)
select opening.entry_key, 'BANK', '', payout.amount from ledger_entry opening
join ledger_line payout on payout.entry_key = 'payout:' || substr(opening.entry_key, 17) and payout.account_type = 'MERCHANT_PAYABLES'
where opening.entry_key like 'opening:payment:%'
union all
select opening.entry_key, 'MERCHANT_PAYABLES', payout.account_owner, -payout.amount from ledger_entry opening
join ledger_line payout on payout.entry_key = 'payout:' || substr(opening.entry_key, 17) and payout.account_type = 'MERCHANT_PAYABLES'
where opening.entry_key like 'opening:payment:%';
