package com.example.backend.itsm.problem.application;

import com.example.backend.platform.itservice.domain.WorkCategory;
import com.example.backend.servicedesk.requestmove.domain.RequestMoved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class MovedProblems {

    private final ProblemRecords records;

    MovedProblems(ProblemRecords records) {
        this.records = records;
    }

    @EventListener
    void moved(RequestMoved event) {
        if (event.before().workCategory() == WorkCategory.PROBLEM
                && event.after().workCategory() != WorkCategory.PROBLEM) {
            records.delete(event.after().id());
        }
    }
}
