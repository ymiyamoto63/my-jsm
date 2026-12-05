package com.example.backend.servicedesk.request.domain;

import com.example.backend.platform.identity.domain.Participant;
import com.example.backend.platform.workflow.domain.StatusLabel;
import com.example.backend.shared.domain.InvalidInputException;
import com.example.backend.shared.domain.NotFoundException;
import com.example.backend.shared.domain.Text;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;

public sealed interface ActivityChange {

    boolean visibleToCustomer();

    record StatusChanged(StatusLabel from, StatusLabel to) implements ActivityChange {
        @Override
        public boolean visibleToCustomer() {
            return true;
        }
    }

    record AssigneeChanged(
            @Nullable Participant from, @Nullable Participant to) implements ActivityChange {
        @Override
        public boolean visibleToCustomer() {
            return false;
        }
    }

    record Moved(RequestKey from, RequestKey to, String fromItService, String toItService) implements ActivityChange {
        @Override
        public boolean visibleToCustomer() {
            return true;
        }
    }

    record TeamChanged(@Nullable String from, @Nullable String to) implements ActivityChange {
        @Override
        public boolean visibleToCustomer() {
            return false;
        }
    }

    record LabelsChanged(Labels from, Labels to) implements ActivityChange {
        @Override
        public boolean visibleToCustomer() {
            return false;
        }
    }

    record PriorityChanged(Priority from, Priority to) implements ActivityChange {
        @Override
        public boolean visibleToCustomer() {
            return false;
        }
    }

    record Commented(
            String body,
            boolean internal,
            List<Attachment> attachments,
            List<Participant> mentioned,
            @Nullable Instant editedAt,
            boolean deleted)
            implements ActivityChange {

        public static final int MAX_MENTIONS = 20;

        public Commented {
            attachments = List.copyOf(attachments);
            mentioned = mentioned.stream()
                    .sorted(Comparator.comparing(Participant::displayName))
                    .toList();
            if (mentioned.size() > MAX_MENTIONS) {
                throw new InvalidInputException("a comment can mention at most " + MAX_MENTIONS + " people");
            }
            if (attachments.size() > Attachment.MAX_PER_COMMENT) {
                throw new InvalidInputException(
                        "a comment can have at most " + Attachment.MAX_PER_COMMENT + " attachments");
            }
            if (deleted) {
                body = "";
                attachments = List.of();
                mentioned = List.of();
            } else {
                body = attachments.isEmpty()
                        ? Text.required(body, "comment", 10_000)
                        : Text.optional(body, "comment", 10_000);
            }
        }

        public Commented(String body, boolean internal, List<Attachment> attachments, List<Participant> mentioned) {
            this(body, internal, attachments, mentioned, null, false);
        }

        public Commented(String body, boolean internal) {
            this(body, internal, List.of(), List.of());
        }

        public Commented edited(String newBody, Instant at) {
            if (deleted) {
                throw new NotFoundException("the comment was deleted");
            }
            return new Commented(newBody, internal, attachments, mentioned, at, false);
        }

        public Commented removed() {
            return new Commented("", internal, List.of(), List.of(), editedAt, true);
        }

        public Commented(String body, boolean internal, List<Attachment> attachments) {
            this(body, internal, attachments, List.of());
        }

        @Override
        public boolean visibleToCustomer() {
            return !internal;
        }
    }

    record ProblemLinked(
            @Nullable RequestKey from, @Nullable RequestKey to) implements ActivityChange {
        @Override
        public boolean visibleToCustomer() {
            return false;
        }
    }

    record ChangePlanned(ChangeRisk risk) implements ActivityChange {
        @Override
        public boolean visibleToCustomer() {
            return false;
        }
    }

    record ApprovalDecided(ApprovalDecision decision) implements ActivityChange {
        @Override
        public boolean visibleToCustomer() {
            return true;
        }
    }
}
