package com.example.backend.servicedesk.request.infrastructure;

import com.example.backend.configuration.servicecatalog.domain.ServicePlanId;
import com.example.backend.platform.identity.domain.Participant;
import com.example.backend.platform.identity.domain.UserId;
import com.example.backend.platform.itservice.domain.FieldId;
import com.example.backend.platform.itservice.domain.FieldKind;
import com.example.backend.platform.itservice.domain.ItService;
import com.example.backend.platform.itservice.domain.ItServiceKey;
import com.example.backend.platform.itservice.domain.RequestType;
import com.example.backend.platform.itservice.domain.RequestTypeId;
import com.example.backend.platform.itservice.domain.WorkCategory;
import com.example.backend.platform.organization.domain.Organization;
import com.example.backend.platform.organization.domain.OrganizationId;
import com.example.backend.platform.organization.domain.SharingTarget;
import com.example.backend.platform.team.domain.TeamId;
import com.example.backend.platform.team.domain.TeamRef;
import com.example.backend.platform.workflow.domain.StatusCategory;
import com.example.backend.platform.workflow.domain.StatusId;
import com.example.backend.platform.workflow.domain.WorkflowStatus;
import com.example.backend.servicedesk.request.application.ServiceRequests;
import com.example.backend.servicedesk.request.domain.Answer;
import com.example.backend.servicedesk.request.domain.ChangePlan;
import com.example.backend.servicedesk.request.domain.ChangeRisk;
import com.example.backend.servicedesk.request.domain.DayCount;
import com.example.backend.servicedesk.request.domain.Label;
import com.example.backend.servicedesk.request.domain.LabelPrefix;
import com.example.backend.servicedesk.request.domain.Labels;
import com.example.backend.servicedesk.request.domain.PendingApproval;
import com.example.backend.servicedesk.request.domain.Priority;
import com.example.backend.servicedesk.request.domain.QueueFilter;
import com.example.backend.servicedesk.request.domain.QueueOrder;
import com.example.backend.servicedesk.request.domain.RequestContent;
import com.example.backend.servicedesk.request.domain.RequestId;
import com.example.backend.servicedesk.request.domain.RequestKey;
import com.example.backend.servicedesk.request.domain.ServiceRequest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcServiceRequests implements ServiceRequests {

    private static final String SELECT = """
            SELECT r.id, p.key AS service_key, r.number, r.request_type_id, r.request_type_name, r.work_category,
                   r.summary, r.details, r.answers, r.priority,
                   r.status_id, status.name AS status_name, status.category AS status_category,
                   (SELECT COALESCE(json_agg(json_build_object(
                               'id', next.id, 'name', next.name, 'category', next.category)
                               ORDER BY next.position), '[]')
                    FROM workflow_transitions t
                    JOIN workflow_statuses next ON next.id = t.to_status_id
                    WHERE t.from_status_id = r.status_id) AS next_statuses,
                   r.reporter_id, reporter.display_name AS reporter_name,
                   (SELECT COALESCE(json_agg(json_build_object('id', o.id, 'name', o.name)
                               ORDER BY lower(o.name), o.id), '[]')
                    FROM organization_members m
                    JOIN organizations o ON o.id = m.organization_id
                    WHERE m.user_id = r.reporter_id) AS reporter_organizations,
                   r.assignee_id, assignee.display_name AS assignee_name,
                   r.team_id, team.name AS team_name,
                   r.shared_with, shared.name AS shared_with_name,
                   r.shared_with_company, shared_company.name AS shared_with_company_name,
                   (SELECT COALESCE(json_agg(json_build_object('id', pu.id, 'displayName', pu.display_name)
                               ORDER BY rp.added_at, pu.id), '[]')
                    FROM request_participants rp
                    JOIN users pu ON pu.id = rp.user_id
                    WHERE rp.request_id = r.id) AS participants,
                   (SELECT json_build_object(
                               'approvers', (SELECT json_agg(json_build_object(
                                                     'id', approver.id, 'displayName', approver.display_name)
                                                     ORDER BY approver.display_name, approver.id)
                                             FROM request_approval_approvers ap
                                             JOIN users approver ON approver.id = ap.user_id
                                             WHERE ap.approval_id = a.id),
                               'approvedBy', (SELECT COALESCE(json_agg(json_build_object(
                                                     'id', approver.id, 'displayName', approver.display_name)
                                                     ORDER BY ap.approved_at, approver.id), '[]')
                                              FROM request_approval_approvers ap
                                              JOIN users approver ON approver.id = ap.user_id
                                              WHERE ap.approval_id = a.id AND ap.approved_at IS NOT NULL),
                               'needed', a.approvals_needed,
                               'approved', json_build_object(
                                   'id', approved.id, 'name', approved.name, 'category', approved.category),
                               'declined', json_build_object(
                                   'id', declined.id, 'name', declined.name, 'category', declined.category))
                    FROM request_approvals a
                    JOIN workflow_statuses approved ON approved.id = a.approved_status_id
                    JOIN workflow_statuses declined ON declined.id = a.declined_status_id
                    WHERE a.request_id = r.id AND a.status_id = r.status_id) AS approval,
                   problem_service.key AS problem_service_key, problem.number AS problem_number,
                   r.change_risk, r.planned_start, r.planned_end,
                   (SELECT COALESCE(string_agg(rl.label, ' '), '')
                    FROM request_labels rl WHERE rl.request_id = r.id) AS labels,
                   r.created_at, r.updated_at
            FROM service_requests r
            JOIN services p ON p.id = r.service_id
            JOIN workflow_statuses status ON status.id = r.status_id
            JOIN users reporter ON reporter.id = r.reporter_id
            LEFT JOIN users assignee ON assignee.id = r.assignee_id
            LEFT JOIN teams team ON team.id = r.team_id
            LEFT JOIN organizations shared ON shared.id = r.shared_with
            LEFT JOIN customer_companies shared_company ON shared_company.id = r.shared_with_company
            LEFT JOIN service_requests problem ON problem.id = r.problem_id
            LEFT JOIN services problem_service ON problem_service.id = problem.service_id
            """;

    private static final String NEWEST_FIRST = " ORDER BY r.updated_at DESC, r.id DESC";
    private static final String PRIORITY_RANK = Arrays.stream(Priority.values())
            .map(Enum::name)
            .collect(Collectors.joining("', '", "array_position(ARRAY['", "'], r.priority)"));

    private static final String FIRST_REPORTER_ORGANIZATION = """
            (SELECT min(lower(o.name)) FROM organization_members m
             JOIN organizations o ON o.id = m.organization_id
             WHERE m.user_id = r.reporter_id)""";

    private static final TypeReference<List<AnswerRow>> ANSWER_ROWS = new TypeReference<>() {};

    private static final TypeReference<List<StatusRow>> STATUS_ROWS = new TypeReference<>() {};

    private static final TypeReference<List<ApproverRow>> PARTICIPANT_ROWS = new TypeReference<>() {};

    private static final TypeReference<List<OrganizationRow>> ORGANIZATION_ROWS = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;

    JdbcServiceRequests(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    private record AnswerRow(
            UUID fieldId, String label, @Nullable FieldKind kind, String value) {}

    private record StatusRow(UUID id, String name, StatusCategory category) {}

    private record ApproverRow(UUID id, String displayName) {}

    private record OrganizationRow(UUID id, String name) {}

    private record ApprovalRow(
            List<ApproverRow> approvers,
            List<ApproverRow> approvedBy,
            int needed,
            StatusRow approved,
            StatusRow declined) {}

    @Override
    public ServiceRequest open(
            ItService itService,
            RequestType type,
            RequestContent content,
            UserId reporter,
            @Nullable SharingTarget sharedWith) {
        UUID id = jdbc.sql("""
                        WITH allocated AS (
                            UPDATE services SET request_counter = request_counter + 1
                            WHERE id = :itService
                            RETURNING request_counter
                        )
                        INSERT INTO service_requests
                            (service_id, number, request_type_id, request_type_name, work_category,
                             summary, details, answers, status_id, reporter_id, shared_with,
                             shared_with_company)
                        SELECT :itService, request_counter, :type, :typeName, :category,
                               :summary, :details, CAST(:answers AS jsonb), initial.id, :reporter, :sharedWith,
                               :sharedWithCompany
                        FROM allocated
                        JOIN workflow_statuses initial ON initial.service_id = :itService AND initial.initial
                        RETURNING id
                        """)
                .param("itService", itService.id().value())
                .param("type", type.id().value())
                .param("typeName", type.name())
                .param("category", type.workCategory().name())
                .param("summary", content.summary())
                .param("details", content.details())
                .param(
                        "answers",
                        json.writeValueAsString(content.answers().stream()
                                .map(answer -> new AnswerRow(
                                        answer.fieldId().value(), answer.label(), answer.kind(), answer.value()))
                                .toList()))
                .param("reporter", reporter.value())
                .param("sharedWith", idOf(sharedWith, SharingTarget.Kind.ORGANIZATION), Types.OTHER)
                .param("sharedWithCompany", idOf(sharedWith, SharingTarget.Kind.COMPANY), Types.OTHER)
                .query(UUID.class)
                .single();
        return jdbc.sql(SELECT + "WHERE r.id = :id")
                .param("id", id)
                .query(this::map)
                .single();
    }

    @Override
    public Optional<ServiceRequest> findByKey(RequestKey key) {
        return jdbc.sql(SELECT + "WHERE p.key = :itService AND r.number = :number")
                .param("itService", key.itService().value())
                .param("number", key.number())
                .query(this::map)
                .optional();
    }

    @Override
    public Optional<RequestKey> findMovedFrom(RequestKey old) {
        return jdbc.sql("""
                        SELECT current_service.key, r.number
                        FROM request_key_aliases a
                        JOIN services old_service ON old_service.id = a.service_id
                        JOIN service_requests r ON r.id = a.request_id
                        JOIN services current_service ON current_service.id = r.service_id
                        WHERE old_service.key = :itService AND a.number = :number
                        """)
                .param("itService", old.itService().value())
                .param("number", old.number())
                .query((rs, rowNum) -> new RequestKey(new ItServiceKey(rs.getString("key")), rs.getInt("number")))
                .optional();
    }

    @Override
    public ServiceRequest move(RequestId id, ItService to, RequestType type) {
        jdbc.sql("""
                        INSERT INTO request_key_aliases (service_id, number, request_id)
                        SELECT service_id, number, id FROM service_requests WHERE id = :id
                        """).param("id", id.value()).update();
        String category = type.workCategory().name();
        if (!category.equals("PROBLEM")) {
            jdbc.sql("UPDATE service_requests SET problem_id = NULL WHERE problem_id = :id")
                    .param("id", id.value())
                    .update();
        }
        jdbc.sql("""
                        WITH allocated AS (
                            UPDATE services SET request_counter = request_counter + 1
                            WHERE id = :to
                            RETURNING request_counter
                        )
                        UPDATE service_requests r
                        SET service_id = :to, number = allocated.request_counter,
                            request_type_id = :type, request_type_name = :typeName, work_category = :category,
                            status_id = initial.id, assignee_id = NULL, team_id = NULL,
                            problem_id = CASE WHEN :category = 'INCIDENT' THEN r.problem_id END,
                            change_risk = CASE WHEN :category = 'CHANGE' THEN r.change_risk END,
                            planned_start = CASE WHEN :category = 'CHANGE' THEN r.planned_start END,
                            planned_end = CASE WHEN :category = 'CHANGE' THEN r.planned_end END,
                            contract_id = NULL, plan_id = NULL, updated_at = now()
                        FROM allocated
                        JOIN workflow_statuses initial ON initial.service_id = :to AND initial.initial
                        WHERE r.id = :id
                        """)
                .param("id", id.value())
                .param("to", to.id().value())
                .param("type", type.id().value())
                .param("typeName", type.name())
                .param("category", category)
                .update();
        jdbc.sql("DELETE FROM request_approvals WHERE request_id = :id")
                .param("id", id.value())
                .update();
        return jdbc.sql(SELECT + "WHERE r.id = :id")
                .param("id", id.value())
                .query(this::map)
                .single();
    }

    @Override
    public List<ServiceRequest> findByKeys(List<RequestKey> keys) {
        return jdbc.sql(SELECT + "WHERE p.key || '-' || r.number = ANY(:keys)" + NEWEST_FIRST)
                .param("keys", keys.stream().map(RequestKey::value).toArray(String[]::new))
                .query(this::map)
                .list();
    }

    @Override
    public List<ServiceRequest> findVisibleToCustomer(UserId customer) {
        return jdbc.sql(SELECT + """
                        WHERE r.reporter_id = :customer
                           OR r.id IN (SELECT request_id FROM request_participants WHERE user_id = :customer)
                           OR r.shared_with IN (SELECT organization_id FROM organization_members WHERE user_id = :customer)
                           OR r.shared_with_company IN (
                               SELECT o.company_id FROM organizations o
                               JOIN organization_members m ON m.organization_id = o.id
                               WHERE m.user_id = :customer
                           )
                        """ + NEWEST_FIRST)
                .param("customer", customer.value())
                .query(this::map)
                .list();
    }

    @Override
    public List<ServiceRequest> findAwaitingApproval(UserId approver) {
        return jdbc.sql(SELECT + """
                        WHERE EXISTS (
                            SELECT 1
                            FROM request_approvals a
                            JOIN request_approval_approvers ap ON ap.approval_id = a.id
                            WHERE a.request_id = r.id AND a.status_id = r.status_id AND ap.user_id = :approver
                              AND ap.approved_at IS NULL)
                        """ + NEWEST_FIRST)
                .param("approver", approver.value())
                .query(this::map)
                .list();
    }

    @Override
    public List<ServiceRequest> findQueue(QueueFilter filter, UserId viewer) {
        List<String> terms = filter.text().terms();
        List<String> reporterTerms = filter.reporter().terms();
        String matchesEveryTerm = IntStream.range(0, terms.size())
                .mapToObj(JdbcServiceRequests::matchesTerm)
                .collect(Collectors.joining());
        String reporterMatchesEveryTerm = IntStream.range(0, reporterTerms.size())
                .mapToObj(JdbcServiceRequests::reporterMatchesTerm)
                .collect(Collectors.joining());
        JdbcClient.StatementSpec statement = jdbc.sql(
                        SELECT + """
                        WHERE (cardinality(:itServices) = 0 OR p.key = ANY(:itServices))
                          AND (cardinality(:types) = 0 OR r.request_type_id = ANY(:types))
                          AND (cardinality(:categories) = 0 OR r.work_category = ANY(:categories))
                          AND (cardinality(:statuses) = 0 OR status.category = ANY(:statuses))
                          AND (cardinality(:priorities) = 0 OR r.priority = ANY(:priorities))
                          AND (:anyone
                               OR (:me AND r.assignee_id = :viewer)
                               OR (:unassigned AND r.assignee_id IS NULL)
                               OR r.assignee_id = ANY(:assignees))
                          AND (cardinality(:teams) = 0 OR r.team_id = ANY(:teams))
                          AND (cardinality(:organizations) = 0
                               OR EXISTS (SELECT 1 FROM organization_members om
                                          WHERE om.user_id = r.reporter_id AND om.organization_id = ANY(:organizations)))
                          AND (cardinality(:plans) = 0 OR r.plan_id = ANY(:plans))
                          AND (cardinality(:labels) = 0
                               OR EXISTS (SELECT 1 FROM request_labels l WHERE l.request_id = r.id AND l.label = ANY(:labels)))
                          AND (CAST(:createdWithin AS int) IS NULL
                               OR r.created_at >= now() - make_interval(days => CAST(:createdWithin AS int)))
                          AND (CAST(:notUpdatedFor AS int) IS NULL
                               OR r.updated_at <= now() - make_interval(days => CAST(:notUpdatedFor AS int)))
                        """ + matchesEveryTerm + reporterMatchesEveryTerm + orderBy(filter.order()))
                .param(
                        "itServices",
                        filter.itServices().stream().map(ItServiceKey::value).toArray(String[]::new))
                .param(
                        "types",
                        filter.requestTypes().stream().map(RequestTypeId::value).toArray(UUID[]::new))
                .param(
                        "categories",
                        filter.workCategories().stream().map(WorkCategory::name).toArray(String[]::new))
                .param(
                        "statuses",
                        filter.statuses().stream().map(StatusCategory::name).toArray(String[]::new))
                .param(
                        "priorities",
                        filter.priorities().stream().map(Priority::name).toArray(String[]::new))
                .param("anyone", filter.assignees().isAnyone())
                .param("me", filter.assignees().me())
                .param("unassigned", filter.assignees().unassigned())
                .param(
                        "assignees",
                        filter.assignees().users().stream().map(UserId::value).toArray(UUID[]::new))
                .param("teams", filter.teams().stream().map(TeamId::value).toArray(UUID[]::new))
                .param(
                        "organizations",
                        filter.organizations().stream()
                                .map(OrganizationId::value)
                                .toArray(UUID[]::new))
                .param(
                        "plans",
                        filter.plans().stream().map(ServicePlanId::value).toArray(UUID[]::new))
                .param("labels", filter.labels().stream().map(Label::value).toArray(String[]::new))
                .param("createdWithin", days(filter.createdWithin()), Types.INTEGER)
                .param("notUpdatedFor", days(filter.notUpdatedFor()), Types.INTEGER)
                .param("viewer", viewer.value());
        for (int i = 0; i < terms.size(); i++) {
            statement = statement.param("term" + i, "%" + escapeLike(terms.get(i)) + "%");
        }
        for (int i = 0; i < reporterTerms.size(); i++) {
            statement = statement.param("reporter" + i, "%" + escapeLike(reporterTerms.get(i)) + "%");
        }
        return statement.query(this::map).list();
    }

    private static String matchesTerm(int term) {
        String like = " LIKE :term" + term + " ESCAPE '\\'";
        return """
                 AND (lower(p.key || '-' || r.number)%1$s
                      OR lower(normalize(r.summary, NFKC))%1$s
                      OR lower(normalize(r.details, NFKC))%1$s
                      OR EXISTS (
                          SELECT 1 FROM request_activity c
                          WHERE c.request_id = r.id AND c.kind = 'COMMENTED'
                            AND lower(normalize(c.body, NFKC))%1$s))
                """.formatted(like);
    }

    private static String reporterMatchesTerm(int term) {
        String like = " LIKE :reporter" + term + " ESCAPE '\\'";
        return """
                 AND (lower(normalize(reporter.display_name, NFKC))%1$s
                      OR reporter.email%1$s
                      OR EXISTS (
                          SELECT 1 FROM organization_members m
                          JOIN organizations o ON o.id = m.organization_id
                          WHERE m.user_id = r.reporter_id AND lower(normalize(o.name, NFKC))%1$s))
                """.formatted(like);
    }

    private static @Nullable Integer days(@Nullable DayCount count) {
        return count == null ? null : count.days();
    }

    private static String orderBy(QueueOrder order) {
        return switch (order) {
            case RECENTLY_UPDATED -> NEWEST_FIRST;
            case LEAST_RECENTLY_UPDATED -> " ORDER BY r.updated_at, r.id";
            case NEWEST -> " ORDER BY r.created_at DESC, r.id DESC";
            case OLDEST -> " ORDER BY r.created_at, r.id";
            case PRIORITY -> " ORDER BY " + PRIORITY_RANK + ", r.updated_at DESC, r.id DESC";
            case ORGANIZATION ->
                " ORDER BY " + FIRST_REPORTER_ORGANIZATION + " NULLS LAST, r.updated_at DESC, r.id DESC";
        };
    }

    private static String escapeLike(String term) {
        return term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Override
    public boolean changeStatus(RequestId id, StatusId from, StatusId to) {
        return jdbc.sql(
                                "UPDATE service_requests SET status_id = :to, updated_at = now() WHERE id = :id AND status_id = :from")
                        .param("id", id.value())
                        .param("from", from.value())
                        .param("to", to.value())
                        .update()
                == 1;
    }

    @Override
    public void assign(RequestId id, @Nullable UserId assignee) {
        jdbc.sql("UPDATE service_requests SET assignee_id = :assignee, updated_at = now() WHERE id = :id")
                .param("id", id.value())
                .param("assignee", assignee == null ? null : assignee.value(), Types.OTHER)
                .update();
    }

    @Override
    public void assignTeam(RequestId id, @Nullable TeamId team) {
        jdbc.sql("UPDATE service_requests SET team_id = :team, updated_at = now() WHERE id = :id")
                .param("id", id.value())
                .param("team", team == null ? null : team.value(), Types.OTHER)
                .update();
    }

    @Override
    public void share(RequestId id, @Nullable SharingTarget target) {
        jdbc.sql("""
                        UPDATE service_requests
                        SET shared_with = :organization, shared_with_company = :company, updated_at = now()
                        WHERE id = :id
                        """)
                .param("id", id.value())
                .param("organization", idOf(target, SharingTarget.Kind.ORGANIZATION), Types.OTHER)
                .param("company", idOf(target, SharingTarget.Kind.COMPANY), Types.OTHER)
                .update();
    }

    private static @Nullable UUID idOf(@Nullable SharingTarget target, SharingTarget.Kind kind) {
        return target != null && target.kind() == kind ? target.id() : null;
    }

    @Override
    public Map<UserId, Integer> openCountsByAssignee(Set<UserId> people) {
        return jdbc
                .sql("""
                        SELECT r.assignee_id, count(*) AS open
                        FROM service_requests r JOIN workflow_statuses status ON status.id = r.status_id
                        WHERE r.assignee_id = ANY(:people) AND status.category NOT IN ('RESOLVED', 'CLOSED')
                        GROUP BY r.assignee_id
                        """)
                .param("people", people.stream().map(UserId::value).toArray(UUID[]::new))
                .query((rs, rowNum) ->
                        Map.entry(new UserId(rs.getObject("assignee_id", UUID.class)), rs.getInt("open")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public void replaceLabels(RequestId id, Labels labels) {
        jdbc.sql("DELETE FROM request_labels WHERE request_id = :id")
                .param("id", id.value())
                .update();
        jdbc.sql("INSERT INTO request_labels (request_id, label) SELECT :id, unnest(:labels)")
                .param("id", id.value())
                .param("labels", labels.values().stream().map(Label::value).toArray(String[]::new))
                .update();
        touch(id);
    }

    @Override
    public List<Label> labelsStartingWith(LabelPrefix prefix, Set<ItServiceKey> hidden, int limit) {
        return jdbc.sql("""
                        SELECT l.label FROM request_labels l
                        JOIN service_requests r ON r.id = l.request_id
                        JOIN services p ON p.id = r.service_id
                        WHERE lower(l.label) LIKE :prefix ESCAPE '\\'
                          AND NOT (p.key = ANY(:hidden))
                        GROUP BY l.label ORDER BY count(*) DESC, l.label LIMIT :limit
                        """)
                .param("prefix", escapeLike(prefix.value()) + "%")
                .param("hidden", hidden.stream().map(ItServiceKey::value).toArray(String[]::new))
                .param("limit", limit)
                .query((rs, rowNum) -> new Label(rs.getString("label")))
                .list();
    }

    @Override
    public void changePriority(RequestId id, Priority priority) {
        jdbc.sql("UPDATE service_requests SET priority = :priority, updated_at = now() WHERE id = :id")
                .param("id", id.value())
                .param("priority", priority.name())
                .update();
    }

    @Override
    public void touch(RequestId id) {
        jdbc.sql("UPDATE service_requests SET updated_at = now() WHERE id = :id")
                .param("id", id.value())
                .update();
    }

    @Override
    public void linkProblem(RequestId incident, @Nullable RequestId problem) {
        jdbc.sql("UPDATE service_requests SET problem_id = :problem, updated_at = now() WHERE id = :id")
                .param("id", incident.value())
                .param("problem", problem == null ? null : problem.value(), Types.OTHER)
                .update();
    }

    @Override
    public void planChange(RequestId change, ChangePlan plan) {
        jdbc.sql("""
                        UPDATE service_requests
                        SET change_risk = :risk, planned_start = :start, planned_end = :end, updated_at = now()
                        WHERE id = :id
                        """)
                .param("id", change.value())
                .param("risk", plan.risk().name())
                .param("start", OffsetDateTime.ofInstant(plan.start(), ZoneOffset.UTC))
                .param("end", OffsetDateTime.ofInstant(plan.end(), ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<ServiceRequest> findChangesPlannedBetween(Instant from, Instant to) {
        return jdbc.sql(SELECT + """
                        WHERE r.planned_start < :to AND r.planned_end > :from
                        ORDER BY r.planned_start, r.id
                        """)
                .param("from", OffsetDateTime.ofInstant(from, ZoneOffset.UTC))
                .param("to", OffsetDateTime.ofInstant(to, ZoneOffset.UTC))
                .query(this::map)
                .list();
    }

    @Override
    public List<ServiceRequest> findActiveInItServiceBetween(ItServiceKey itService, Instant from, Instant to) {
        return jdbc.sql(SELECT + """
                        WHERE p.key = :itService AND r.created_at < :to AND r.updated_at >= :from
                        ORDER BY r.created_at, r.id
                        """)
                .param("itService", itService.value())
                .param("from", OffsetDateTime.ofInstant(from, ZoneOffset.UTC))
                .param("to", OffsetDateTime.ofInstant(to, ZoneOffset.UTC))
                .query(this::map)
                .list();
    }

    @Override
    public List<ServiceRequest> findIncidentsOf(RequestId problem) {
        return jdbc.sql(SELECT + "WHERE r.problem_id = :problem" + NEWEST_FIRST)
                .param("problem", problem.value())
                .query(this::map)
                .list();
    }

    private ServiceRequest map(ResultSet rs, int rowNum) throws SQLException {
        UUID assigneeId = rs.getObject("assignee_id", UUID.class);
        UUID teamId = rs.getObject("team_id", UUID.class);
        UUID sharedWith = rs.getObject("shared_with", UUID.class);
        UUID sharedWithCompany = rs.getObject("shared_with_company", UUID.class);
        String approval = rs.getString("approval");
        List<Answer> answers = json.readValue(rs.getString("answers"), ANSWER_ROWS).stream()
                .map(row -> new Answer(
                        new FieldId(row.fieldId()),
                        row.label(),
                        row.kind() == null ? FieldKind.SHORT_TEXT : row.kind(),
                        row.value()))
                .toList();
        UUID requestTypeId = rs.getObject("request_type_id", UUID.class);
        return new ServiceRequest(
                new RequestId(rs.getObject("id", UUID.class)),
                new RequestKey(new ItServiceKey(rs.getString("service_key")), rs.getInt("number")),
                requestTypeId == null ? null : new RequestTypeId(requestTypeId),
                rs.getString("request_type_name"),
                WorkCategory.valueOf(rs.getString("work_category")),
                new RequestContent(rs.getString("summary"), rs.getString("details"), answers),
                new WorkflowStatus(
                        new StatusId(rs.getObject("status_id", UUID.class)),
                        rs.getString("status_name"),
                        StatusCategory.valueOf(rs.getString("status_category"))),
                json.readValue(rs.getString("next_statuses"), STATUS_ROWS).stream()
                        .map(JdbcServiceRequests::status)
                        .toList(),
                Priority.valueOf(rs.getString("priority")),
                new Participant(new UserId(rs.getObject("reporter_id", UUID.class)), rs.getString("reporter_name")),
                json.readValue(rs.getString("reporter_organizations"), ORGANIZATION_ROWS).stream()
                        .map(row -> new Organization(new OrganizationId(row.id()), row.name()))
                        .toList(),
                assigneeId == null ? null : new Participant(new UserId(assigneeId), rs.getString("assignee_name")),
                teamId == null ? null : new TeamRef(new TeamId(teamId), rs.getString("team_name")),
                sharedWith != null
                        ? new SharingTarget(
                                SharingTarget.Kind.ORGANIZATION, sharedWith, rs.getString("shared_with_name"))
                        : sharedWithCompany != null
                                ? new SharingTarget(
                                        SharingTarget.Kind.COMPANY,
                                        sharedWithCompany,
                                        rs.getString("shared_with_company_name"))
                                : null,
                json.readValue(rs.getString("participants"), PARTICIPANT_ROWS).stream()
                        .map(row -> new Participant(new UserId(row.id()), row.displayName()))
                        .toList(),
                approval == null ? null : pendingApproval(json.readValue(approval, ApprovalRow.class)),
                problemKey(rs),
                changePlan(rs),
                Labels.parse(rs.getString("labels")),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    private static @Nullable ChangePlan changePlan(ResultSet rs) throws SQLException {
        String risk = rs.getString("change_risk");
        return risk == null
                ? null
                : new ChangePlan(
                        ChangeRisk.valueOf(risk),
                        rs.getObject("planned_start", OffsetDateTime.class).toInstant(),
                        rs.getObject("planned_end", OffsetDateTime.class).toInstant());
    }

    private static @Nullable RequestKey problemKey(ResultSet rs) throws SQLException {
        String itService = rs.getString("problem_service_key");
        return itService == null ? null : new RequestKey(new ItServiceKey(itService), rs.getInt("problem_number"));
    }

    private static PendingApproval pendingApproval(ApprovalRow row) {
        return new PendingApproval(
                participants(row.approvers()),
                participants(row.approvedBy()),
                row.needed(),
                status(row.approved()),
                status(row.declined()));
    }

    private static List<Participant> participants(List<ApproverRow> rows) {
        return rows.stream()
                .map(approver -> new Participant(new UserId(approver.id()), approver.displayName()))
                .toList();
    }

    private static WorkflowStatus status(StatusRow row) {
        return new WorkflowStatus(new StatusId(row.id()), row.name(), row.category());
    }
}
