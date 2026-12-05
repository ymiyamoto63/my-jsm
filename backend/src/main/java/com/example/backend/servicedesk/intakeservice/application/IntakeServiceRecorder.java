package com.example.backend.servicedesk.intakeservice.application;

import com.example.backend.configuration.contract.application.Contracts;
import com.example.backend.configuration.servicecatalog.application.CatalogEntries;
import com.example.backend.servicedesk.request.domain.RequestSubmitted;
import com.example.backend.servicedesk.request.domain.ServiceRequest;
import com.example.backend.servicedesk.requestmove.domain.RequestMoved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class IntakeServiceRecorder {

    private final IntakeServices intakes;
    private final CatalogEntries services;
    private final Contracts contracts;

    IntakeServiceRecorder(IntakeServices intakes, CatalogEntries services, Contracts contracts) {
        this.intakes = intakes;
        this.services = services;
        this.contracts = contracts;
    }

    @EventListener
    void record(RequestSubmitted event) {
        record(event.request());
    }

    @EventListener
    void record(RequestMoved event) {
        record(event.after());
    }

    private void record(ServiceRequest request) {
        services.findByKey(request.key().itService())
                .flatMap(service -> contracts.findGoverning(request.reporter().id(), service.id()))
                .ifPresent(contract -> intakes.record(request.id(), contract));
    }
}
