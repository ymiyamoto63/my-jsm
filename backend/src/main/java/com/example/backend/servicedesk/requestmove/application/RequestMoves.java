package com.example.backend.servicedesk.requestmove.application;

import com.example.backend.platform.identity.application.Users;
import com.example.backend.platform.identity.domain.Role;
import com.example.backend.platform.identity.domain.User;
import com.example.backend.platform.itservice.application.AgentScope;
import com.example.backend.platform.itservice.application.ItServiceAdministration;
import com.example.backend.platform.itservice.application.ItServiceReach;
import com.example.backend.platform.itservice.application.ItServices;
import com.example.backend.platform.itservice.domain.ItService;
import com.example.backend.platform.itservice.domain.ItServiceKey;
import com.example.backend.platform.itservice.domain.RequestType;
import com.example.backend.platform.itservice.domain.RequestTypeId;
import com.example.backend.servicedesk.request.application.RequestChanges;
import com.example.backend.servicedesk.request.application.RequestHistory;
import com.example.backend.servicedesk.request.application.RequestPortal;
import com.example.backend.servicedesk.request.application.ServiceRequests;
import com.example.backend.servicedesk.request.domain.ActivityChange;
import com.example.backend.servicedesk.request.domain.Actor;
import com.example.backend.servicedesk.request.domain.RequestKey;
import com.example.backend.servicedesk.request.domain.ServiceRequest;
import com.example.backend.servicedesk.requestmove.domain.RequestMoved;
import com.example.backend.shared.application.SignedIn;
import com.example.backend.shared.application.StaffOnly;
import com.example.backend.shared.domain.InvalidInputException;
import com.example.backend.shared.domain.NotFoundException;
import java.util.Comparator;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@StaffOnly
public class RequestMoves {

    public record Destination(ItService itService, List<RequestType> requestTypes) {}

    private final RequestChanges changes;
    private final ServiceRequests requests;
    private final RequestHistory history;
    private final RequestPortal portal;
    private final ItServices itServices;
    private final ItServiceAdministration administration;
    private final ItServiceReach reach;
    private final AgentScope scope;
    private final Users users;
    private final ApplicationEventPublisher events;

    public RequestMoves(
            RequestChanges changes,
            ServiceRequests requests,
            RequestHistory history,
            RequestPortal portal,
            ItServices itServices,
            ItServiceAdministration administration,
            ItServiceReach reach,
            AgentScope scope,
            Users users,
            ApplicationEventPublisher events) {
        this.changes = changes;
        this.requests = requests;
        this.history = history;
        this.portal = portal;
        this.itServices = itServices;
        this.administration = administration;
        this.reach = reach;
        this.scope = scope;
        this.users = users;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<Destination> destinations(RequestKey key) {
        ServiceRequest request = changes.get(key);
        User reporter = reporterOf(request);
        return itServices.findAll().stream()
                .filter(itService -> !itService.key().equals(key.itService()))
                .sorted(Comparator.comparing(itService -> itService.details().name()))
                .map(itService -> new Destination(
                        itService,
                        administration.listRequestTypes(itService.key()).stream()
                                .filter(type -> reach.admitsRequestFrom(reporter, itService, type.id()))
                                .toList()))
                .filter(destination -> !destination.requestTypes().isEmpty())
                .toList();
    }

    @Transactional
    public ServiceRequest move(User actor, RequestKey key, ItServiceKey to, RequestTypeId typeId) {
        ServiceRequest before = changes.get(key);
        if (to.equals(key.itService())) {
            throw new InvalidInputException(key.value() + " is already in " + to.value());
        }
        ItService destination = administration.getItService(to);
        RequestType type = administration.getRequestType(to, typeId);
        if (!reach.admitsRequestFrom(reporterOf(before), destination, type.id())) {
            throw new InvalidInputException("the reporter of " + key.value() + " cannot use " + to.value());
        }
        ServiceRequest moved = requests.move(before.id(), destination, type);
        if (before.sharedWith() != null && !reach.admitsSharing(destination, before.sharedWith())) {
            requests.share(moved.id(), null);
        }
        ServiceRequest after = changes.get(moved.key());
        history.record(
                after,
                Actor.of(actor),
                new ActivityChange.Moved(
                        before.key(),
                        after.key(),
                        administration.getItService(key.itService()).details().name(),
                        destination.details().name()));
        events.publishEvent(new RequestMoved(before, after));
        return after;
    }

    @SignedIn
    @Transactional(readOnly = true)
    public RequestKey currentKeyOf(User viewer, RequestKey given) {
        return requests.findByKey(given)
                .map(ServiceRequest::key)
                .or(() -> requests.findMovedFrom(given))
                .filter(current -> viewer.role() != Role.AGENT || scope.handles(viewer, current.itService()))
                .filter(current -> portal.canSee(viewer, current))
                .orElseThrow(() -> new NotFoundException("no request " + given.value()));
    }

    private User reporterOf(ServiceRequest request) {
        return users.findById(request.reporter().id()).orElseThrow();
    }
}
