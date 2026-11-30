package com.jaypay.membership;

import com.jaypay.schema.SchemaUpgradeContract;

import java.util.List;

class SchemaUpgradeTest extends SchemaUpgradeContract {

    @Override
    protected List<String> enumColumns() {
        return List.of();
    }

    @Override
    protected List<String> checksThatStay() {
        return List.of();
    }
}
