package com.ccadro.hubshipper.security;

class EndpointPolicyContractTest extends com.ccadro.security.support.ControllerPolicyContract {
    @Override
    protected String baselineResource() {
        return "/service-permission-baseline.json";
    }
}
