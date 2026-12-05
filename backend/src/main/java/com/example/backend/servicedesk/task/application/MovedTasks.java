package com.example.backend.servicedesk.task.application;

import com.example.backend.servicedesk.requestmove.domain.RequestMoved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class MovedTasks {

    private final RequestTasks tasks;

    MovedTasks(RequestTasks tasks) {
        this.tasks = tasks;
    }

    @EventListener
    void moved(RequestMoved event) {
        tasks.releaseTeams(event.after().id());
    }
}
