package com.example.backend.itsm.change.application;

import com.example.backend.platform.itservice.domain.WorkCategory;
import com.example.backend.servicedesk.requestmove.domain.RequestMoved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class MovedChanges {

    private final ChangeRecords records;

    MovedChanges(ChangeRecords records) {
        this.records = records;
    }

    @EventListener
    void moved(RequestMoved event) {
        if (event.before().workCategory() == WorkCategory.CHANGE
                && event.after().workCategory() != WorkCategory.CHANGE) {
            records.delete(event.after().id());
        }
    }
}
