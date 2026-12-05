package com.example.backend.integration.notification.domain;

import com.example.backend.platform.identity.domain.Participant;
import com.example.backend.platform.workflow.domain.StatusCategory;
import com.example.backend.servicedesk.request.domain.Activity;
import com.example.backend.servicedesk.request.domain.ActivityChange;
import com.example.backend.servicedesk.request.domain.Actor;
import com.example.backend.servicedesk.request.domain.Attachment;
import com.example.backend.servicedesk.request.domain.ServiceRequest;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

public record RequestNotices(URI baseUrl) {

    private static final String RATING_REQUEST = "対応はいかがでしたか。依頼のページから 5 段階で評価をお願いします。\n";

    public List<Notice> forSubmission(ServiceRequest request, CustomerTemplates templates) {
        return toCustomer(
                request.reporter(), customerMessage(request, templates.of(CustomerEvent.SUBMITTED), Map.of()));
    }

    public List<Notice> forActivity(ServiceRequest request, Activity activity, CustomerTemplates templates) {
        Actor actor = activity.actor();
        return switch (activity.change()) {
            case ActivityChange.Commented comment ->
                Stream.concat(
                                commentNotices(request, actor, comment, templates).stream(),
                                mentionNotices(request, actor, comment).stream())
                        .toList();
            case ActivityChange.StatusChanged change ->
                toCustomers(
                        request,
                        actor,
                        customerMessage(
                                request,
                                templates.of(CustomerEvent.STATUS_CHANGED),
                                Map.of(
                                        "status",
                                        change.to().name(),
                                        "rating",
                                        change.to().category() == StatusCategory.RESOLVED ? RATING_REQUEST : "")));
            case ActivityChange.AssigneeChanged change -> toOtherThan(actor, change.to(), assigned(request));
            case ActivityChange.PriorityChanged ignored -> List.of();
            case ActivityChange.LabelsChanged ignored -> List.of();
            case ActivityChange.ApprovalDecided ignored -> List.of();
            case ActivityChange.ProblemLinked ignored -> List.of();
            case ActivityChange.ChangePlanned ignored -> List.of();
            case ActivityChange.TeamChanged ignored -> List.of();
            case ActivityChange.Moved ignored -> List.of();
        };
    }

    public List<Notice> forApproval(ServiceRequest request, List<Participant> approvers) {
        return approvers.stream()
                .map(approver -> new Notice(
                        approver.id(),
                        subject(request, "承認をお願いします: " + request.content().summary()),
                        """
                        %s さん

                        %s さんの依頼「%s」の承認をお願いします。
                        依頼のページで内容を確かめて、承認するか却下してください。

                        %s
                        """.formatted(
                                        approver.displayName(),
                                        request.reporter().displayName(),
                                        request.content().summary(),
                                        portalLink(request))))
                .toList();
    }

    public Notice forTask(ServiceRequest request, String task, Participant assignee) {
        return new Notice(assignee.id(), subject(request, "タスクの担当者になりました: " + task), """
                %s さん

                依頼「%s」のタスク「%s」の担当者になりました。

                %s
                """.formatted(
                        assignee.displayName(), request.content().summary(), task, queueLink(request)));
    }

    private interface Message {
        Notice to(Participant recipient);
    }

    private static List<Notice> toOtherThan(Actor actor, @Nullable Participant recipient, Message message) {
        return recipient == null || actor.is(recipient) ? List.of() : List.of(message.to(recipient));
    }

    private static List<Participant> customersOf(ServiceRequest request) {
        return Stream.concat(Stream.of(request.reporter()), request.participants().stream())
                .toList();
    }

    private static boolean isCustomer(ServiceRequest request, Actor actor) {
        return customersOf(request).stream().anyMatch(actor::is);
    }

    private static List<Notice> toCustomer(Participant customer, @Nullable Message message) {
        return message == null ? List.of() : List.of(message.to(customer));
    }

    private static List<Notice> toCustomers(ServiceRequest request, Actor actor, @Nullable Message message) {
        if (message == null) {
            return List.of();
        }
        return customersOf(request).stream()
                .flatMap(customer -> toOtherThan(actor, customer, message).stream())
                .toList();
    }

    private static String senderOf(Actor actor) {
        return actor.person().map(person -> person.displayName() + " さん").orElse("サポート");
    }

    private @Nullable Message customerReply(
            ServiceRequest request, CustomerTemplates templates, Actor actor, String body) {
        return customerMessage(
                request, templates.of(CustomerEvent.REPLIED), Map.of("sender", senderOf(actor), "comment", body));
    }

    private @Nullable Message customerMessage(
            ServiceRequest request, NoticeTemplate template, Map<String, String> values) {
        if (!template.enabled()) {
            return null;
        }
        return recipient -> {
            Map<String, String> all = new HashMap<>(values);
            all.put("name", recipient.displayName());
            all.put("key", request.key().value());
            all.put("summary", request.content().summary());
            all.put("link", portalLink(request));
            return new Notice(recipient.id(), subject(request, template.renderSubject(all)), template.renderBody(all));
        };
    }

    private List<Notice> commentNotices(
            ServiceRequest request, Actor actor, ActivityChange.Commented comment, CustomerTemplates templates) {
        if (comment.internal()) {
            return List.of();
        }
        if (isCustomer(request, actor)) {
            return Stream.concat(
                            toOtherThan(
                                    actor, request.assignee(), assigneeReply(request, senderOf(actor), textOf(comment)))
                                    .stream(),
                            toCustomers(request, actor, customerReply(request, templates, actor, textOf(comment)))
                                    .stream())
                    .toList();
        }
        return toCustomers(request, actor, customerReply(request, templates, actor, textOf(comment)));
    }

    private List<Notice> mentionNotices(ServiceRequest request, Actor actor, ActivityChange.Commented comment) {
        String sender = senderOf(actor);
        return comment.mentioned().stream()
                .flatMap(person -> toOtherThan(
                        actor,
                        person,
                        recipient -> new Notice(
                                recipient.id(),
                                subject(
                                        request,
                                        sender + "がメンションしました: "
                                                + request.content().summary()),
                                """
                                %s さん

                                %sが依頼「%s」のコメントであなたをメンションしました。

                                %s

                                %s
                                """.formatted(
                                                recipient.displayName(),
                                                sender,
                                                request.content().summary(),
                                                textOf(comment),
                                                queueLink(request))))
                        .stream())
                .toList();
    }

    private Message assigneeReply(ServiceRequest request, String sender, String body) {
        return recipient -> new Notice(recipient.id(), subject(request, sender + "から返信がありました"), """
                %s さん

                担当している依頼に %sから返信がありました。

                %s

                %s
                """.formatted(
                        recipient.displayName(), sender, body, queueLink(request)));
    }

    private Message assigned(ServiceRequest request) {
        return recipient -> new Notice(
                recipient.id(),
                subject(request, "担当者になりました: " + request.content().summary()),
                """
                %s さん

                依頼「%s」の担当者になりました。

                %s
                """.formatted(recipient.displayName(), request.content().summary(), queueLink(request)));
    }

    private static String subject(ServiceRequest request, String text) {
        return "[" + request.key().value() + "] " + text;
    }

    private String portalLink(ServiceRequest request) {
        return baseUrl.resolve("requests/" + request.key().value()).toString();
    }

    private String queueLink(ServiceRequest request) {
        return baseUrl.resolve("queue/" + request.key().value()).toString();
    }

    private static String textOf(ActivityChange.Commented comment) {
        if (comment.attachments().isEmpty()) {
            return comment.body();
        }
        String files = comment.attachments().stream().map(Attachment::fileName).collect(Collectors.joining("、"));
        return (comment.body() + "\n\n添付ファイル: " + files).strip();
    }
}
