package com.example.backend.servicedesk.request.web;

import com.example.backend.platform.workflow.domain.StatusCategory;
import com.example.backend.platform.workflow.domain.StatusLabel;
import com.example.backend.servicedesk.request.domain.Activity;
import com.example.backend.servicedesk.request.domain.ActivityChange;
import com.example.backend.servicedesk.request.domain.Actor;
import com.example.backend.servicedesk.request.domain.ApprovalDecision;
import com.example.backend.servicedesk.request.domain.ChangeRisk;
import com.example.backend.servicedesk.request.domain.Labels;
import com.example.backend.servicedesk.request.domain.Priority;
import com.example.backend.servicedesk.request.domain.RequestKey;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

record ActivityResponse(ActorResponse actor, Instant at, Change change) {

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Person.class, name = "PERSON"),
        @JsonSubTypes.Type(value = Rule.class, name = "RULE")
    })
    sealed interface ActorResponse {}

    record Person(UUID id, String displayName) implements ActorResponse {}

    record Rule(String name) implements ActorResponse {}

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = StatusChanged.class, name = "STATUS_CHANGED"),
        @JsonSubTypes.Type(value = AssigneeChanged.class, name = "ASSIGNEE_CHANGED"),
        @JsonSubTypes.Type(value = PriorityChanged.class, name = "PRIORITY_CHANGED"),
        @JsonSubTypes.Type(value = LabelsChanged.class, name = "LABELS_CHANGED"),
        @JsonSubTypes.Type(value = Commented.class, name = "COMMENTED"),
        @JsonSubTypes.Type(value = ApprovalDecided.class, name = "APPROVAL_DECIDED"),
        @JsonSubTypes.Type(value = ProblemLinked.class, name = "PROBLEM_LINKED"),
        @JsonSubTypes.Type(value = ChangePlanned.class, name = "CHANGE_PLANNED"),
        @JsonSubTypes.Type(value = TeamChanged.class, name = "TEAM_CHANGED"),
        @JsonSubTypes.Type(value = Moved.class, name = "MOVED")
    })
    sealed interface Change {}

    record StatusChanged(Label from, Label to) implements Change {}

    record Label(String name, StatusCategory category) {}

    record AssigneeChanged(
            @Nullable ParticipantResponse from, @Nullable ParticipantResponse to) implements Change {}

    record PriorityChanged(Priority from, Priority to) implements Change {}

    record LabelsChanged(List<String> from, List<String> to) implements Change {}

    record Commented(
            UUID id,
            String body,
            boolean internal,
            List<AttachmentResponse> attachments,
            List<ParticipantResponse> mentioned,
            @Nullable Instant editedAt,
            boolean deleted)
            implements Change {}

    record ApprovalDecided(ApprovalDecision decision) implements Change {}

    record ProblemLinked(@Nullable String from, @Nullable String to) implements Change {}

    record ChangePlanned(ChangeRisk risk) implements Change {}

    record TeamChanged(@Nullable String from, @Nullable String to) implements Change {}

    record Moved(String from, String to, String fromItService, String toItService) implements Change {}

    static ActivityResponse of(Activity activity) {
        return new ActivityResponse(actorOf(activity.actor()), activity.at(), changeOf(activity));
    }

    private static ActorResponse actorOf(Actor actor) {
        return switch (actor) {
            case Actor.Person person ->
                new Person(
                        person.participant().id().value(), person.participant().displayName());
            case Actor.Rule(String name) -> new Rule(name);
        };
    }

    private static Change changeOf(Activity activity) {
        return switch (activity.change()) {
            case ActivityChange.StatusChanged(StatusLabel from, StatusLabel to) ->
                new StatusChanged(new Label(from.name(), from.category()), new Label(to.name(), to.category()));
            case ActivityChange.AssigneeChanged assigneeChanged ->
                new AssigneeChanged(
                        ParticipantResponse.ofNullable(assigneeChanged.from()),
                        ParticipantResponse.ofNullable(assigneeChanged.to()));
            case ActivityChange.PriorityChanged(Priority from, Priority to) -> new PriorityChanged(from, to);
            case ActivityChange.LabelsChanged(Labels from, Labels to) -> new LabelsChanged(from.names(), to.names());
            case ActivityChange.Commented comment ->
                new Commented(
                        activity.id().value(),
                        comment.body(),
                        comment.internal(),
                        comment.attachments().stream()
                                .map(AttachmentResponse::of)
                                .toList(),
                        comment.mentioned().stream()
                                .map(ParticipantResponse::of)
                                .toList(),
                        comment.editedAt(),
                        comment.deleted());
            case ActivityChange.ApprovalDecided(ApprovalDecision decision) -> new ApprovalDecided(decision);
            case ActivityChange.ProblemLinked(RequestKey from, RequestKey to) ->
                new ProblemLinked(from == null ? null : from.value(), to == null ? null : to.value());
            case ActivityChange.ChangePlanned(ChangeRisk risk) -> new ChangePlanned(risk);
            case ActivityChange.TeamChanged(String from, String to) -> new TeamChanged(from, to);
            case ActivityChange.Moved(RequestKey from, RequestKey to, String fromItService, String toItService) ->
                new Moved(from.value(), to.value(), fromItService, toItService);
        };
    }
}
