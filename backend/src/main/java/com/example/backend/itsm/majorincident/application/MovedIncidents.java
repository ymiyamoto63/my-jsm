package com.example.backend.itsm.majorincident.application;

import com.example.backend.platform.itservice.domain.WorkCategory;
import com.example.backend.servicedesk.requestmove.domain.RequestMoved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class MovedIncidents {

    private final MajorIncidents incidents;

    MovedIncidents(MajorIncidents incidents) {
        this.incidents = incidents;
    }

    @EventListener
    void moved(RequestMoved event) {
        if (event.after().workCategory() != WorkCategory.INCIDENT) {
            incidents.withdraw(event.after().id());
        }
    }
}
