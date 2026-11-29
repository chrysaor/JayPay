create table merchant (fee_rate_basis_points integer not null, merchant_id bigint not null, merchant_status varchar(255) not null, primary key (merchant_id), constraint merchant_fee_rate_in_range check (fee_rate_basis_points BETWEEN 0 AND 10000));
insert into merchant (merchant_id, fee_rate_basis_points, merchant_status)
select distinct on (franchise_id) franchise_id, fee_rate_basis_points, 'ACTIVE' from payment order by franchise_id, payment_id desc;
