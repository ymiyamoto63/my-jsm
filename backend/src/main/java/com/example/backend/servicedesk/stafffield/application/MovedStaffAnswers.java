package com.example.backend.servicedesk.stafffield.application;

import com.example.backend.servicedesk.requestmove.domain.RequestMoved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class MovedStaffAnswers {

    private final StaffFields fields;

    MovedStaffAnswers(StaffFields fields) {
        this.fields = fields;
    }

    @EventListener
    void moved(RequestMoved event) {
        fields.forget(event.after().id());
    }
}
