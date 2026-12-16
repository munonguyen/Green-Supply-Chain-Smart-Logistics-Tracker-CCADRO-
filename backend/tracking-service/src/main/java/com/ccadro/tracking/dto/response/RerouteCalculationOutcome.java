package com.ccadro.tracking.dto.response;

/** Application outcome; the public response still contains the proposal or null. */
public record RerouteCalculationOutcome(String message, RerouteProposalResponse proposal) {}
