package com.example.backend.servicedesk.request.application;

import com.example.backend.platform.identity.domain.UserId;
import com.example.backend.platform.itservice.domain.ItService;
import com.example.backend.platform.itservice.domain.ItServiceKey;
import com.example.backend.platform.itservice.domain.RequestType;
import com.example.backend.platform.organization.domain.SharingTarget;
import com.example.backend.platform.team.domain.TeamId;
import com.example.backend.platform.workflow.domain.StatusId;
import com.example.backend.servicedesk.request.domain.ChangePlan;
import com.example.backend.servicedesk.request.domain.Label;
import com.example.backend.servicedesk.request.domain.LabelPrefix;
import com.example.backend.servicedesk.request.domain.Labels;
import com.example.backend.servicedesk.request.domain.Priority;
import com.example.backend.servicedesk.request.domain.QueueFilter;
import com.example.backend.servicedesk.request.domain.RequestContent;
import com.example.backend.servicedesk.request.domain.RequestId;
import com.example.backend.servicedesk.request.domain.RequestKey;
import com.example.backend.servicedesk.request.domain.ServiceRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public interface ServiceRequests {

    ServiceRequest open(
            ItService itService,
            RequestType type,
            RequestContent content,
            UserId reporter,
            @Nullable SharingTarget sharedWith);

    Optional<ServiceRequest> findByKey(RequestKey key);

    Optional<RequestKey> findMovedFrom(RequestKey old);

    ServiceRequest move(RequestId id, ItService to, RequestType type);

    List<ServiceRequest> findByKeys(List<RequestKey> keys);

    List<ServiceRequest> findVisibleToCustomer(UserId customer);

    List<ServiceRequest> findAwaitingApproval(UserId approver);

    List<ServiceRequest> findQueue(QueueFilter filter, UserId viewer);

    boolean changeStatus(RequestId id, StatusId from, StatusId to);

    void assign(RequestId id, @Nullable UserId assignee);

    void assignTeam(RequestId id, @Nullable TeamId team);

    void share(RequestId id, @Nullable SharingTarget target);

    Map<UserId, Integer> openCountsByAssignee(Set<UserId> people);

    void changePriority(RequestId id, Priority priority);

    void replaceLabels(RequestId id, Labels labels);

    List<Label> labelsStartingWith(LabelPrefix prefix, Set<ItServiceKey> hidden, int limit);

    void touch(RequestId id);

    void linkProblem(RequestId incident, @Nullable RequestId problem);

    List<ServiceRequest> findIncidentsOf(RequestId problem);

    void planChange(RequestId change, ChangePlan plan);

    List<ServiceRequest> findChangesPlannedBetween(Instant from, Instant to);

    List<ServiceRequest> findActiveInItServiceBetween(ItServiceKey itService, Instant from, Instant to);
}
