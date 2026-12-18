package com.ccadro.notification.security;

class EndpointPolicyContractTest extends com.ccadro.security.support.ControllerPolicyContract {
    @Override
    protected String baselineResource() {
        return "/service-permission-baseline.json";
    }
}
