package com.example.backend.servicedesk.task.application;

import com.example.backend.platform.identity.domain.UserId;
import com.example.backend.platform.itservice.domain.ItServiceKey;
import com.example.backend.servicedesk.request.domain.RequestId;
import com.example.backend.servicedesk.task.domain.RequestTask;
import com.example.backend.servicedesk.task.domain.TaskDraft;
import com.example.backend.servicedesk.task.domain.TaskEntry;
import com.example.backend.servicedesk.task.domain.TaskId;
import com.example.backend.servicedesk.task.domain.TaskStatus;
import com.example.backend.servicedesk.task.domain.TaskView;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public interface RequestTasks {

    List<RequestTask> findFor(RequestId request);

    List<TaskEntry> findFor(UserId user, TaskView view, Set<ItServiceKey> closed, int limit);

    int countFor(RequestId request);

    boolean hasOpen(RequestId request);

    Optional<RequestTask> find(RequestId request, TaskId id);

    TaskId insert(RequestId request, @Nullable UserId creator, TaskDraft draft);

    void update(TaskId id, TaskDraft draft, TaskStatus status);

    void delete(TaskId id);

    void releaseTeams(RequestId request);
}
