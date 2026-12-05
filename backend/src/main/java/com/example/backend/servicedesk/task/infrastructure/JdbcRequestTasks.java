package com.example.backend.servicedesk.task.infrastructure;

import com.example.backend.platform.identity.domain.Participant;
import com.example.backend.platform.identity.domain.UserId;
import com.example.backend.platform.itservice.domain.ItServiceKey;
import com.example.backend.platform.team.domain.TeamId;
import com.example.backend.platform.team.domain.TeamRef;
import com.example.backend.servicedesk.request.domain.RequestId;
import com.example.backend.servicedesk.request.domain.RequestKey;
import com.example.backend.servicedesk.task.application.RequestTasks;
import com.example.backend.servicedesk.task.domain.RequestTask;
import com.example.backend.servicedesk.task.domain.TaskDraft;
import com.example.backend.servicedesk.task.domain.TaskEntry;
import com.example.backend.servicedesk.task.domain.TaskId;
import com.example.backend.servicedesk.task.domain.TaskStatus;
import com.example.backend.servicedesk.task.domain.TaskView;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcRequestTasks implements RequestTasks {

    private static final String COLUMNS = """
            SELECT t.id, t.title, t.status, t.created_at, t.completed_at,
                   t.team_id, team.name AS team_name,
                   t.assignee_id, assignee.display_name AS assignee_name,
                   t.created_by, creator.display_name AS creator_name
            """;
    private static final String PEOPLE_AND_TEAM = """
            LEFT JOIN users creator ON creator.id = t.created_by
            LEFT JOIN users assignee ON assignee.id = t.assignee_id
            LEFT JOIN teams team ON team.id = t.team_id
            """;
    private static final String SELECT = COLUMNS + "FROM request_tasks t\n" + PEOPLE_AND_TEAM;
    private static final String LISTED = COLUMNS + """
            , p.key AS service_key, r.number, r.summary
            FROM request_tasks t
            JOIN service_requests r ON r.id = t.request_id
            JOIN services p ON p.id = r.service_id
            """ + PEOPLE_AND_TEAM;

    private final JdbcClient jdbc;

    JdbcRequestTasks(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<RequestTask> findFor(RequestId request) {
        return jdbc.sql(SELECT + " WHERE t.request_id = :request ORDER BY t.created_at, t.id")
                .param("request", request.value())
                .query(JdbcRequestTasks::map)
                .list();
    }

    @Override
    public List<TaskEntry> findFor(UserId user, TaskView view, Set<ItServiceKey> closed, int limit) {
        String condition = switch (view) {
            case MINE -> "t.assignee_id = :user AND t.status <> 'DONE'";
            case TEAMS ->
                "t.team_id IN (SELECT team_id FROM team_members WHERE user_id = :user) AND t.status <> 'DONE'";
            case DONE ->
                "(t.assignee_id = :user OR t.team_id IN (SELECT team_id FROM team_members WHERE user_id = :user))"
                        + " AND t.status = 'DONE'";
        };
        String order = view == TaskView.DONE ? "t.completed_at DESC, t.id DESC" : "t.created_at, t.id";
        return jdbc.sql(LISTED + " WHERE " + condition + " AND p.key <> ALL(:closed) ORDER BY " + order
                        + " LIMIT :limit")
                .param("user", user.value())
                .param("closed", closed.stream().map(ItServiceKey::value).toArray(String[]::new))
                .param("limit", limit)
                .query((rs, row) -> new TaskEntry(
                        map(rs, row),
                        new RequestKey(new ItServiceKey(rs.getString("service_key")), rs.getInt("number")),
                        rs.getString("summary")))
                .list();
    }

    @Override
    public boolean hasOpen(RequestId request) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM request_tasks WHERE request_id = :request AND status <> 'DONE')")
                .param("request", request.value())
                .query(Boolean.class)
                .single();
    }

    @Override
    public int countFor(RequestId request) {
        return jdbc.sql("SELECT count(*) FROM request_tasks WHERE request_id = :request")
                .param("request", request.value())
                .query(Integer.class)
                .single();
    }

    @Override
    public Optional<RequestTask> find(RequestId request, TaskId id) {
        return jdbc.sql(SELECT + " WHERE t.request_id = :request AND t.id = :id")
                .param("request", request.value())
                .param("id", id.value())
                .query(JdbcRequestTasks::map)
                .optional();
    }

    @Override
    public TaskId insert(RequestId request, @Nullable UserId creator, TaskDraft draft) {
        return new TaskId(jdbc.sql("""
                        INSERT INTO request_tasks (request_id, title, team_id, assignee_id, status, created_by)
                        VALUES (:request, :title, :team, :assignee, 'TODO', :creator)
                        RETURNING id
                        """)
                .param("request", request.value())
                .param("title", draft.title())
                .param("team", teamOf(draft))
                .param("assignee", assigneeOf(draft))
                .param("creator", creator == null ? null : creator.value())
                .query(UUID.class)
                .single());
    }

    @Override
    public void update(TaskId id, TaskDraft draft, TaskStatus status) {
        jdbc.sql("""
                        UPDATE request_tasks
                        SET title = :title, team_id = :team, assignee_id = :assignee, status = :status,
                            completed_at = CASE
                                WHEN :status <> 'DONE' THEN NULL
                                ELSE coalesce(completed_at, now())
                            END
                        WHERE id = :id
                        """)
                .param("id", id.value())
                .param("title", draft.title())
                .param("team", teamOf(draft))
                .param("assignee", assigneeOf(draft))
                .param("status", status.name())
                .update();
    }

    @Override
    public void releaseTeams(RequestId request) {
        jdbc.sql("UPDATE request_tasks SET team_id = NULL WHERE request_id = :request")
                .param("request", request.value())
                .update();
    }

    @Override
    public void delete(TaskId id) {
        jdbc.sql("DELETE FROM request_tasks WHERE id = :id")
                .param("id", id.value())
                .update();
    }

    private static RequestTask map(ResultSet rs, int row) throws SQLException {
        UUID team = rs.getObject("team_id", UUID.class);
        UUID assignee = rs.getObject("assignee_id", UUID.class);
        UUID creator = rs.getObject("created_by", UUID.class);
        OffsetDateTime completedAt = rs.getObject("completed_at", OffsetDateTime.class);
        return new RequestTask(
                new TaskId(rs.getObject("id", UUID.class)),
                rs.getString("title"),
                team == null ? null : new TeamRef(new TeamId(team), rs.getString("team_name")),
                assignee == null ? null : new Participant(new UserId(assignee), rs.getString("assignee_name")),
                TaskStatus.valueOf(rs.getString("status")),
                creator == null ? null : new Participant(new UserId(creator), rs.getString("creator_name")),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                completedAt == null ? null : completedAt.toInstant());
    }

    private static @Nullable UUID teamOf(TaskDraft draft) {
        TeamId team = draft.team();
        return team == null ? null : team.value();
    }

    private static @Nullable UUID assigneeOf(TaskDraft draft) {
        UserId assignee = draft.assignee();
        return assignee == null ? null : assignee.value();
    }
}
